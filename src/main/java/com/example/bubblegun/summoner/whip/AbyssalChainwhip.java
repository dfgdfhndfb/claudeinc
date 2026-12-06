package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMove;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Abyssal Chainwhip: a heavy chain of dark silver links with violet veins and a big barbed head. Its cracks are
 * slower and harder; a small creature it hits is dragged in towards the player, a big one is branded with a
 * double Abyssal Mark (the minions' blows on it grow heavier).
 *
 * <p><b>Abyssal Execution</b> (ability): four chains tear out of the ground round the creature the player has
 * marked (the one aimed at first, else the nearest marked one), each striking it and holding it; the last one
 * executes: it strikes twice as hard at a creature below a third of its health.
 */
public final class AbyssalChainwhip extends WhipBehavior {

    public static final double LENGTH = 5.5;
    private static final int COLOR = 0xA060E8;
    private static final int SILVER = 0xC8CCD8;
    private static final double SPECIAL_REACH = 16.0;
    /** A creature this light (in health) and small is dragged in; this heavy or tall is branded. */
    private static final float SMALL_HEALTH = 30.0f;
    private static final double SMALL_SIZE = 1.2;
    private static final float BIG_HEALTH = 40.0f;
    private static final double BIG_HEIGHT = 1.9;
    private static final double PULL = 0.9;
    /** The chains rise from this far round their creature. */
    private static final double CHAIN_SPREAD = 2.6;
    private static final double LINK = 0.4;
    private static final float EXECUTE_HEALTH = 1.0f / 3.0f;
    private static final int HOLD_TICKS = 30;

    public AbyssalChainwhip() {
        super(LENGTH, MarkType.ABYSSAL, COLOR, SILVER);
    }

    @Override
    protected void onLash(WarriorCombat.Context hit, WarriorMove move, LivingEntity target) {
        boolean big = target.getMaxHealth() >= BIG_HEALTH || target.getHeight() >= BIG_HEIGHT;
        MinionMarks.apply(hit.world(), hit.player(), target, MarkType.ABYSSAL, big ? 2 : 1);
        Vec3d at = middle(target);
        if (big) {
            CombatWaves.pulse(hit.world(), at, hit.facing(), target.getWidth() + 0.6, COLOR, SILVER, 0.7f);
        } else if (target.getMaxHealth() <= SMALL_HEALTH && target.getWidth() * target.getHeight() <= SMALL_SIZE) {
            Vec3d toward = hit.player().getPos().subtract(target.getPos()).multiply(1.0, 0.0, 1.0);
            if (toward.lengthSquared() > 1.0e-4) {
                Vec3d pull = toward.normalize().multiply(PULL);
                target.setVelocity(pull.x, 0.3, pull.z);
                target.velocityModified = true;
                WarriorFx.line(hit.world(), WarriorFx.chest(hit.player()), at, WarriorFx.dust(COLOR, 0.6f), 10);
            }
        }
        hit.world().spawnParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, hit.particles(10), 0.3, 0.4, 0.3,
                0.05);
    }

    @Override
    protected void special(WarriorCombat.Context hit, int strike, boolean last) {
        if (strike == 0) {
            LivingEntity target = victim(hit);
            if (target == null) {
                CombatWaves.ground(hit.world(), landing(hit, null, 4.0), 2.0, COLOR, SILVER, 0.6f);
                return;
            }
            hit.focus(target);
        }
        LivingEntity target = hit.focus();
        if (target == null) {
            return;
        }
        double angle = strike * Math.PI * 0.5 + Math.PI * 0.25;
        Vec3d rim = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle)).multiply(CHAIN_SPREAD);
        Vec3d from = ground(hit.world(), target.getPos().add(rim).add(0.0, 1.0, 0.0));
        Vec3d at = middle(target);
        CombatWaves.chain(hit.world(), from, at, LINK, SILVER, COLOR, last ? 1.2f : 0.9f);
        CombatWaves.ground(hit.world(), from, 1.2, COLOR, SILVER, 0.6f);
        float multiplier = last ? 1.8f : 0.8f;
        if (last && target.getHealth() < target.getMaxHealth() * EXECUTE_HEALTH) {
            multiplier *= 2.0f;
        }
        if (hit.hit(target, multiplier, 0.0, from)) {
            MinionMarks.apply(hit.world(), hit.player(), target, MarkType.ABYSSAL, 1);
        }
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, HOLD_TICKS, 3), hit.player());
        hit.world().spawnParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, hit.particles(16), 0.4, 0.5, 0.4,
                0.1);
        if (last) {
            CombatWaves.burst(hit.world(), at, 1.8, COLOR, SILVER, 1.0f);
            CombatWaves.ground(hit.world(), target.getPos(), 3.5, COLOR, SILVER, 1.0f);
            hit.shake(0.6f);
        } else {
            hit.shake(0.2f);
        }
    }

    /**
     * Whom the chains go for: the creature aimed at, if it wears the player's Abyssal Mark, else the nearest one
     * wearing it within reach, else whatever is aimed at.
     */
    @Nullable
    private LivingEntity victim(WarriorCombat.Context hit) {
        LivingEntity aimed = aimed(hit, SPECIAL_REACH);
        if (aimed != null && MinionMarks.get(aimed, MarkType.ABYSSAL, hit.player()) != null) {
            return aimed;
        }
        for (LivingEntity near : hit.around(hit.player().getPos(), SPECIAL_REACH)) {
            if (MinionMarks.get(near, MarkType.ABYSSAL, hit.player()) != null) {
                return near;
            }
        }
        return aimed;
    }
}
