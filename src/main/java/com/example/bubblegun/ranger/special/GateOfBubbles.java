package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.GateForm;
import com.example.bubblegun.ranger.core.GateFormation;
import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Gate of Bubbles: portals open behind the shooter (or high over the target, for Rain) one after another, each
 * holding its own weapon, and loose them at the target as the mode says ({@link GateFormation}). The weapons are
 * real ranger projectiles of their own looks, damage and bursts, so they hit, pierce and burst like any other.
 */
public final class GateOfBubbles extends ActiveSpecial {

    private static final double RANGE = 64.0;
    private static final int LIFETIME = 60;
    private static final float KNOCKBACK = 0.3f;
    private static final int SPEAR_PIERCE = 2;
    private static final float SPEAR_FALLOFF = 0.15f;
    private static final int AFTER_TICKS = 30;

    private final GateMode mode;
    private final AmmoKind ammo;
    private List<GateFormation.Portal> portals = List.of();
    private Vec3d target = Vec3d.ZERO;

    /** A Gate of Bubbles in a mode, firing the weapon's ammunition. */
    public GateOfBubbles(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                         ProjectileTraits traits, long seed, GateMode mode, AmmoKind ammo) {
        super(owner, SpecialKind.GATE_OF_BUBBLES, attackId, damage, weaponId, traits, seed);
        this.mode = mode;
        this.ammo = ammo;
    }

    @Override
    protected int maxTicks() {
        return portals.isEmpty() ? AFTER_TICKS : GateFormation.lastShot(portals) + AFTER_TICKS + 20;
    }

    @Override
    protected void begin() {
        target = aimPoint(RANGE);
        portals = GateFormation.plan(mode, eye(), owner.getYaw(), owner.getPitch(), point(target), seed);
        send(SpecialStage.BEGIN, owner.getEyePos(), target.subtract(owner.getEyePos()), mode.ordinal(), seed);
    }

    @Override
    protected boolean step() {
        for (int index = 0; index < portals.size(); index++) {
            GateFormation.Portal portal = portals.get(index);
            if (age == portal.openTick()) {
                send(SpecialStage.PORTAL_OPEN, vec(portal.centre()), vec(portal.facing()), index,
                        portal.form().ordinal());
            }
            if (age == portal.fireTick()) {
                fire(portal);
            }
        }
        return age >= GateFormation.lastShot(portals) + AFTER_TICKS;
    }

    private void fire(GateFormation.Portal portal) {
        GateForm form = portal.form();
        ProjectileTraits.Builder kind = ProjectileTraits.builder();
        if (form == GateForm.SPEAR) {
            kind.pierce(SPEAR_PIERCE, SPEAR_FALLOFF);
        }
        if (form.burstRadius() > 0.0f) {
            kind.explosion(form.burstRadius(), 1.0f);
        }
        ProjectileTraits formTraits = kind.build().merge(traits.forChildren());
        Vec3d start = vec(portal.centre());
        Vec3d velocity = vec(portal.facing()).multiply(form.speed());
        RangerProjectileEntity.launch(world, owner, start, velocity, new RangerProjectileEntity.Launch(weaponId,
                ammo, damage * form.damageShare(), (float) form.gravity(), formTraits, form.visual(), 1.0f, LIFETIME,
                KNOCKBACK, 1.0f, SplitBudget.none(), 0), vec(portal.aim()));
    }
}
