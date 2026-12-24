package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.ranger.logic.RangerStyles;
import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.VfxPhase;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.game.ProjectileTrailRenderer;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxSubject;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The BubbleFX side of ranger weapons ({@code fx/ranger/*.json}, from {@code tools/ranger_fx.py}). Every shot plays
 * several layers at the muzzle, aimed along the line of fire: the weapon's own muzzle effect ({@link ShotLooks},
 * its colours, rarity layers and signature; its screen effects full only on a full charge), the blast of a charged
 * shot (larger for bows, crossbows, sniper rifles and Supreme weapons, which also flash the screen), the impulse of
 * energy weapons and a critical flare. Charging builds up
 * round the muzzle in three stages that replace each other as the charge grows; the rest (ejected bubbles, a jam's
 * foam, a mode click, a finished reload, a special's activation, drawing the weapon) is played where it happens.
 *
 * <p>A weapon with a visual profile (docs/ranger/VFX.md) plays its profile's preparation, charge, full charge and
 * release phases at the muzzle instead of the matching layers here (ejection and camera shake stay).
 *
 * <p>The muzzle is where the weapon's {@code muzzle} bone was last drawn (first or third person, recorded with
 * {@link FxAnchors}); before it has been drawn, a point in front of the shooter's eyes stands in.
 */
@Environment(EnvType.CLIENT)
public final class RangerFx {

    /** The muzzle and ejection bones of the weapon models. */
    public static final String MUZZLE = "muzzle";
    public static final String EJECT = "eject";
    /** Stand-in muzzle when the bone was not drawn: this far ahead of the eyes, to the right and down, blocks. */
    private static final double FALLBACK_AHEAD = 0.9;
    private static final double FALLBACK_RIGHT = 0.3;
    private static final double FALLBACK_DOWN = 0.25;
    /** A charged shot or special counts as fully charged from here. */
    private static final float FULL = 0.999f;
    /** How hard a camera shake from a heavy shot is at the shooter. */
    private static final float SHAKE_RADIUS = 6.0f;
    private static final float SHAKE_SECONDS = 0.35f;

    /** The charge stage shown on each charging player (by entity), so it changes only when it must. */
    private static final Map<Entity, Integer> CHARGE_STAGES = new HashMap<>();
    /** How far each charging player has charged, read live by their weapon profile's charge phase. */
    private static final Map<Entity, Float> CHARGE_LEVELS = new HashMap<>();
    @Nullable
    private static ClientWorld world;

    private RangerFx() {
    }

    /** Plays the effects of an event of a weapon held by {@code shooter}. */
    public static void play(Entity shooter, RangerHeld.Weapon weapon, RangerEvent event, float power) {
        int accent = weapon.accent();
        int secondary = weapon.secondary();
        WeaponCategory category = weapon.entry().category();
        Vec3d aim = shooter.getRotationVec(1.0f);
        VfxProfile profile = profile(weapon);
        if (TidebreakerBlast.WEAPON.equals(weapon.id())) {
            TidebreakerDrawFx.get().onEvent(shooter, event, power);
        }
        switch (event) {
            case FIRE, FIRE_CHARGED -> {
                boolean charged = event == RangerEvent.FIRE_CHARGED && power >= FULL;
                VfxProfile shot = charged ? chargedProfile(weapon, profile) : profile;
                boolean released = shot != null && shot.dresses(VfxPhase.RELEASE);
                if (released) {
                    VfxDirector.get().start(shot, VfxPhase.RELEASE, VfxSubject.muzzle(shooter,
                            () -> muzzle(shooter), charged ? 1.0f : power, priority(shooter), null));
                }
                shot(shooter, weapon, charged, accent, secondary, aim, released);
            }
            case SPECIAL -> {
                spawn(ShotLooks.muzzle(weapon.id()), muzzle(shooter), aimed(aim, 1.0f, 1.0f));
                spawn("special", muzzle(shooter), accented(accent, aim, 1.0f));
                spawn("muzzle_charged", muzzle(shooter), accented(secondary, aim, 1.2f));
            }
            case CRITICAL -> {
                // The shooter's weapon flares; the accent of the weapon's rarity plays where the projectile lands.
                spawn("crit", muzzle(shooter), FxParams.DEFAULT.withDirection((float) aim.x, (float) aim.y,
                        (float) aim.z));
                Vec3d landed = RangerShotLooks.recordCrit(shooter);
                if (landed != null) {
                    RangerEntityFx.critAccent(weapon.entry(), landed);
                }
            }
            case CHARGE_FULL -> {
                if (profile != null && profile.dresses(VfxPhase.CHARGE_FULL)) {
                    VfxDirector.get().start(profile, VfxPhase.CHARGE_FULL, VfxSubject.muzzle(shooter,
                            () -> muzzle(shooter), 1.0f, priority(shooter), null));
                } else {
                    spawn("charge_full", muzzle(shooter), accented(accent, aim, 1.0f));
                    if (category == WeaponCategory.BOW) {
                        BubbleFX.attachAura(shooter, id("draw_full"), FxParams.DEFAULT.withTint(accent), MUZZLE);
                    }
                }
            }
            case CHARGE_CANCEL -> {
                spawn("charge_cancel", muzzle(shooter), FxParams.DEFAULT.withTint(accent));
                stopCharge(shooter);
            }
            case DRAW_START -> {
                if (profile != null && profile.dresses(VfxPhase.PREPARE)) {
                    VfxDirector.get().start(profile, VfxPhase.PREPARE, VfxSubject.muzzle(shooter,
                            () -> muzzle(shooter), 0.0f, priority(shooter), null));
                }
            }
            case EMPTY -> spawn("empty", muzzle(shooter), FxParams.DEFAULT);
            case JAM -> spawn("jam", bone(shooter, EJECT), FxParams.DEFAULT);
            case MODE_SWITCH, AMMO_SWITCH -> spawn("mode_switch", bone(shooter, EJECT), accented(accent, aim, 0.8f));
            case RELOAD_END -> spawn("reload_done", bone(shooter, EJECT), accented(accent, aim, 1.0f));
            case EQUIP -> spawn("equip", bone(shooter, "grip_r"), FxParams.DEFAULT.withTint(
                    RangerStyles.opaque(weapon.entry().rarity().color())));
            case RELOAD_START, INSPECT, UNEQUIP -> {
                // These show in the weapon's own animation.
            }
        }
    }

    /** The layers of one shot. */
    private static void shot(Entity shooter, RangerHeld.Weapon weapon, boolean charged, int accent, int secondary,
                             Vec3d aim, boolean released) {
        WeaponCategory category = weapon.entry().category();
        int rank = ShotLooks.rank(weapon.entry().rarity());
        boolean emphasised = charged && ShotLooks.emphasisesCharge(category, rank);
        Vec3d muzzle = muzzle(shooter);
        RangerShotLooks.recordShot(shooter, charged);
        if (!released) {
            // The weapon's own muzzle carries its colours; its screen effects are full only on a full charge.
            spawn(ShotLooks.muzzle(weapon.id()), muzzle, aimed(aim,
                    emphasised ? ShotLooks.CHARGED_MUZZLE_SCALE : 1.0f, ShotLooks.screenStrength(charged)));
            if (charged) {
                spawn("muzzle_charged", muzzle, accented(secondary, aim,
                        emphasised ? ShotLooks.CHARGED_SCALE : 1.0f));
            }
            if (emphasised && ShotLooks.flashesScreen(rank)) {
                spawn(ShotLooks.CHARGED_FLASH, muzzle, accented(accent, aim, 1.0f));
            }
            float pulse = weapon.spec().recoil().energyPulse();
            if (pulse > 0.0f) {
                spawn("muzzle_energy", muzzle, accented(accent, aim, 0.8f + 0.4f * pulse).withStrength(pulse));
            }
        }
        if (category == WeaponCategory.PISTOL || category == WeaponCategory.RIFLE
                || category == WeaponCategory.SNIPER) {
            Vec3d side = new Vec3d(-aim.z, 0.0, aim.x).normalize();
            spawn("eject", bone(shooter, EJECT), FxParams.DEFAULT.withDirection((float) (side.x + aim.x * -0.2),
                    0.5f, (float) (side.z + aim.z * -0.2)));
        }
        float shake = weapon.spec().recoil().shake() * (charged ? weapon.spec().recoil().chargedScale() : 1.0f);
        if (shake > 0.0f && shooter == MinecraftClient.getInstance().player) {
            BubbleFX.shake(shooter.getEyePos(), MathHelper.clamp(shake, 0.0f, 1.0f), SHAKE_RADIUS, SHAKE_SECONDS);
        }
        stopCharge(shooter);
    }

    /**
     * Keeps the charge effect round a charging player's weapon at the stage its charge has reached, or takes it
     * off when it stops charging. Call every client tick for every player holding a ranger weapon.
     */
    public static void updateCharge(Entity shooter, RangerHeld.Weapon weapon, float charge) {
        VfxProfile profile = profile(weapon);
        if (profile != null && profile.dresses(VfxPhase.CHARGE)) {
            chargeFromProfile(shooter, profile, charge);
            return;
        }
        int stage = RangerStyles.chargeStage(charge);
        Integer shown = CHARGE_STAGES.get(shooter);
        if (shown != null && shown == stage) {
            return;
        }
        if (shown != null && shown > 0) {
            BubbleFX.detachAura(shooter, id("charge_" + shown), MUZZLE);
        }
        if (stage > 0) {
            int tint = weapon.accent();
            BubbleFX.attachAura(shooter, id("charge_" + stage), FxParams.DEFAULT.withTint(tint), MUZZLE);
            CHARGE_STAGES.put(shooter, stage);
        } else {
            CHARGE_STAGES.remove(shooter);
            BubbleFX.detachAura(shooter, id("draw_full"), MUZZLE);
        }
    }

    /**
     * The charge phase of a weapon's profile: starts as the charge begins, its cues sized by the charge as it grows,
     * and stops when the charge drops back to nothing.
     */
    private static void chargeFromProfile(Entity shooter, VfxProfile profile, float charge) {
        boolean charging = Float.isFinite(charge) && charge > 0.0f;
        Float shown = CHARGE_LEVELS.get(shooter);
        if (!charging) {
            if (shown != null) {
                CHARGE_LEVELS.remove(shooter);
                VfxDirector.get().stop(shooter, VfxPhase.CHARGE);
            }
            return;
        }
        CHARGE_LEVELS.put(shooter, Math.min(1.0f, charge));
        if (shown == null) {
            VfxDirector.get().start(profile, VfxPhase.CHARGE, VfxSubject.muzzle(shooter, () -> muzzle(shooter),
                    charge, priority(shooter), () -> CHARGE_LEVELS.getOrDefault(shooter, 0.0f)));
        }
    }

    /** Takes a player's charge effects off (a shot, a cancel, the weapon put away). */
    public static void stopCharge(Entity shooter) {
        if (CHARGE_LEVELS.remove(shooter) != null) {
            VfxDirector.get().stop(shooter, VfxPhase.CHARGE);
        }
        VfxDirector.get().stop(shooter, VfxPhase.PREPARE);
        VfxDirector.get().stop(shooter, VfxPhase.CHARGE_FULL);
        Integer shown = CHARGE_STAGES.remove(shooter);
        if (shown != null && shown > 0) {
            BubbleFX.detachAura(shooter, id("charge_" + shown), MUZZLE);
        }
        BubbleFX.detachAura(shooter, id("draw_full"), MUZZLE);
    }

    /** Forgets players who are gone; called every client tick. */
    public static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            CHARGE_STAGES.clear();
            CHARGE_LEVELS.clear();
        }
        CHARGE_LEVELS.keySet().removeIf(entity -> entity.isRemoved() || RangerHeld.held(entity) == null);
        Iterator<Map.Entry<Entity, Integer>> stages = CHARGE_STAGES.entrySet().iterator();
        while (stages.hasNext()) {
            Entity entity = stages.next().getKey();
            if (entity.isRemoved() || RangerHeld.held(entity) == null) {
                stages.remove();
                BubbleFX.detachAura(entity, id("draw_full"), MUZZLE);
            }
        }
    }

    /** Forgets everything (joining a world). */
    public static void clear() {
        CHARGE_STAGES.clear();
        CHARGE_LEVELS.clear();
    }

    /** The weapon's visual profile, or null if it has none (its older effects play). */
    @Nullable
    private static VfxProfile profile(RangerHeld.Weapon weapon) {
        VfxDirector director = VfxDirector.get();
        return director.has(weapon.id()) ? director.profile(weapon.id()) : null;
    }

    /** A weapon's full-charge profile ({@code <weapon>_charged}) if it has one, else its own. */
    @Nullable
    private static VfxProfile chargedProfile(RangerHeld.Weapon weapon, @Nullable VfxProfile own) {
        String id = weapon.id() + RangerProjectileVfx.CHARGED;
        return VfxDirector.get().has(id) ? VfxDirector.get().profile(id) : own;
    }

    /** Whose a shot is, for the effects budget. */
    private static PerformanceManager.Priority priority(Entity shooter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (shooter == client.player) {
            return PerformanceManager.Priority.OWN;
        }
        return ProjectileTrailRenderer.priorityOf(shooter);
    }

    /** Where the shooter's weapon's muzzle is. */
    public static Vec3d muzzle(Entity shooter) {
        return bone(shooter, MUZZLE);
    }

    /** Where a bone of the shooter's weapon was last drawn, or a point in front of the shooter. */
    public static Vec3d bone(Entity shooter, String bone) {
        double[] found = new double[3];
        if (FxAnchors.find(shooter, bone, found)) {
            return new Vec3d(found[0], found[1], found[2]);
        }
        Vec3d look = shooter.getRotationVec(1.0f);
        Vec3d right = new Vec3d(-look.z, 0.0, look.x).normalize();
        return shooter.getEyePos().add(look.multiply(FALLBACK_AHEAD)).add(right.multiply(FALLBACK_RIGHT))
                .add(0.0, -FALLBACK_DOWN, 0.0);
    }

    /** An effect id under {@code fx/ranger/}. */
    public static Identifier id(String name) {
        return BubbleFX.id("ranger/" + name);
    }

    private static void spawn(String name, Vec3d at, FxParams params) {
        BubbleFX.spawn(id(name), at, params);
    }

    /** Untinted (the effect carries the weapon's colours), aimed along the shot. */
    private static FxParams aimed(Vec3d aim, float scale, float strength) {
        return FxParams.DEFAULT.withScale(scale).withStrength(strength)
                .withDirection((float) aim.x, (float) aim.y, (float) aim.z);
    }

    private static FxParams accented(int tint, Vec3d aim, float scale) {
        return FxParams.DEFAULT.withTint(tint).withScale(Math.max(0.05f, scale))
                .withDirection((float) aim.x, (float) aim.y, (float) aim.z);
    }
}
