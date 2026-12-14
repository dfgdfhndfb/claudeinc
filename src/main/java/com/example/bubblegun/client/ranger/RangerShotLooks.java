package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.ranger.logic.ProjectileModels;
import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.ranger.RangerLooks;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.RangerSpecs;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Chooses how each ranger shot looks, by the weapon that fired it ({@link RangerProjectileEntity#weaponId()}) and how
 * it was fired: the model (the weapon's own {@code ranger/projectile/shot/<weapon>} once the model designer's file is
 * there, else the stand-in of its shape), its tint, size, pulse, spin and bloom ({@link ShotLooks}), and whether it
 * is a full charge.
 *
 * <p>A projectile does not carry whether it was charged; the client learns it from the shot event its shooter's
 * weapon played just before ({@link #recordShot}) and keeps the answer with the projectile for its flight. A critical
 * hit's event and a projectile's landing are matched up the same way, a few ticks apart at most, so the critical
 * accent plays where the projectile landed. Everything is held weakly, forgotten after its window and dropped with
 * the world.
 */
@Environment(EnvType.CLIENT)
public final class RangerShotLooks {

    /** A projectile counts as fired by its shooter's last shot event if it arrives within this many ticks of it. */
    private static final int SHOT_WINDOW_TICKS = 10;
    /** A critical hit's event waits this many ticks for the projectile that scored it to land. */
    private static final int CRIT_WINDOW_TICKS = 4;

    /**
     * How a projectile is drawn.
     *
     * @param model     the model's name under {@code ranger/projectile/}
     * @param animation its looping animation, or null if it has none
     * @param stretch   extra length along the flight (a rail bubble's streak), 1 for none
     * @param ownScale  the model's size against the projectile's scale before the rarity's
     * @param motion    size, pulse, spin and bloom by rarity and charge
     * @param tint      the model's ARGB tint
     * @param own       whether it is the weapon's own shot model (with the {@code tail} and {@code core} anchors)
     */
    public record Look(String model, @Nullable GeoAnimation animation, float stretch, float ownScale,
                       ShotLooks.Motion motion, int tint, boolean own) {
    }

    /** Where and when a shooter's projectile last landed. */
    private record Impact(Vec3d at, long tick) {
    }

    /** A shot event of a shooter's weapon: when, and whether it was a full charge. */
    private record Shot(long tick, boolean full) {
    }

    /** The roster by weapon id (projectiles are drawn every frame; the roster's own lookup walks the list). */
    private static final Map<String, RangerRoster.Entry> WEAPONS = RangerRoster.ALL.stream()
            .collect(Collectors.toUnmodifiableMap(RangerRoster.Entry::id, Function.identity()));
    private static final Map<Entity, Shot> LAST_SHOTS = new WeakHashMap<>();
    private static final Map<Entity, Long> CRITS = new WeakHashMap<>();
    private static final Map<Entity, Impact> IMPACTS = new WeakHashMap<>();
    private static final Map<RangerProjectileEntity, Boolean> FULL_CHARGES = new WeakHashMap<>();
    @Nullable
    private static ClientWorld world;
    private static long clock;

    private RangerShotLooks() {
    }

    /** Notes a shot a shooter's weapon just played (from prediction for the local player, from events for others). */
    public static void recordShot(Entity shooter, boolean full) {
        LAST_SHOTS.put(shooter, new Shot(clock, full));
    }

    /**
     * Notes that a shooter's projectile just scored a critical hit, and returns where it landed if that was seen a
     * moment ago (the event and the projectile's removal can arrive in either order); otherwise the hit waits for
     * the landing ({@link #recordImpact}).
     */
    @Nullable
    public static Vec3d recordCrit(Entity shooter) {
        Impact impact = IMPACTS.remove(shooter);
        if (impact != null && clock - impact.tick() <= CRIT_WINDOW_TICKS) {
            return impact.at();
        }
        CRITS.put(shooter, clock);
        return null;
    }

    /**
     * Notes where a shooter's projectile landed, and returns whether a critical hit of theirs was waiting for it
     * (true at most once per hit).
     */
    public static boolean recordImpact(@Nullable Entity shooter, Vec3d at) {
        if (shooter == null) {
            return false;
        }
        Long crit = CRITS.remove(shooter);
        if (crit != null && clock - crit <= CRIT_WINDOW_TICKS) {
            return true;
        }
        IMPACTS.put(shooter, new Impact(at, clock));
        return false;
    }

    /**
     * Decides, as a projectile's effects start, whether it is a full charge: its shape is the weapon's full-charge
     * shape, or its shooter's last shot (just now) was a full charge.
     */
    public static boolean settleCharge(RangerProjectileEntity projectile) {
        boolean full = false;
        RangerWeaponSpec spec = spec(projectile.weaponId());
        if (spec != null) {
            if (spec.fullChargeVisual() != spec.visual() && projectile.visual() == spec.fullChargeVisual()) {
                full = true;
            } else if (spec.charges()) {
                Shot shot = LAST_SHOTS.get(projectile.getOwner());
                full = shot != null && shot.full() && clock - shot.tick() <= SHOT_WINDOW_TICKS;
            }
        }
        FULL_CHARGES.put(projectile, full);
        return full;
    }

    /** Whether a projectile was found to be a full charge ({@link #settleCharge}); false before it was decided. */
    public static boolean fullCharge(RangerProjectileEntity projectile) {
        return FULL_CHARGES.getOrDefault(projectile, Boolean.FALSE);
    }

    /** How a projectile is drawn now. */
    public static Look look(RangerProjectileEntity projectile) {
        String weaponId = projectile.weaponId();
        RangerRoster.Entry entry = weapon(weaponId);
        RangerWeaponSpec spec = spec(weaponId);
        int rank = entry == null ? 0 : ShotLooks.rank(entry.rarity());
        boolean charged = fullCharge(projectile)
                && (entry == null || ShotLooks.emphasisesCharge(entry.category(), rank));
        boolean ownShape = spec != null
                && (projectile.visual() == spec.visual() || projectile.visual() == spec.fullChargeVisual());
        if (entry != null && ownShape && GeoResources.loaded(RangerEntityModels.model(ShotLooks.model(weaponId)))) {
            return new Look(ShotLooks.model(weaponId), GeoResources.animation(ShotLooks.flyAnimation(weaponId)),
                    1.0f, 1.0f, ShotLooks.motion(rank, charged, true), 0xFFFFFFFF, true);
        }
        ProjectileModels.Look standIn = ProjectileModels.projectile(projectile.visual());
        ShotLooks.Motion motion = ShotLooks.motion(rank, charged, false);
        int tint = ShotLooks.tint(colour(projectile.element(), weaponId), entry == null ? 0.0f : motion.tintShare());
        return new Look(standIn.model(), RangerEntityModels.animation(standIn.model(), ProjectileModels.FLY),
                standIn.stretch(), standIn.scale(), motion, tint, false);
    }

    /** The colour a weapon's shots are tinted with: their element's, or the weapon's accent for plain soap. */
    public static int colour(Element element, String weaponId) {
        if (element != Element.NONE) {
            return element.color() & 0xFFFFFF;
        }
        WeaponVisuals.Look look = RangerLooks.of(weaponId);
        return (look == null ? Element.NONE.color() : look.accent()) & 0xFFFFFF;
    }

    /** Moves the clock on and forgets what is stale; called every client tick. */
    public static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            clear();
        }
        clock++;
        LAST_SHOTS.values().removeIf(shot -> clock - shot.tick() > SHOT_WINDOW_TICKS);
        CRITS.values().removeIf(at -> clock - at > CRIT_WINDOW_TICKS);
        IMPACTS.values().removeIf(impact -> clock - impact.tick() > CRIT_WINDOW_TICKS);
        FULL_CHARGES.keySet().removeIf(Entity::isRemoved);
    }

    /** Forgets everything (joining or leaving a world). */
    public static void clear() {
        LAST_SHOTS.clear();
        CRITS.clear();
        IMPACTS.clear();
        FULL_CHARGES.clear();
    }

    /** The roster entry of a weapon id, or null if the id is not a ranger weapon's. */
    @Nullable
    public static RangerRoster.Entry weapon(String weaponId) {
        return WEAPONS.get(weaponId);
    }

    @Nullable
    private static RangerWeaponSpec spec(String weaponId) {
        return weaponId.isEmpty() ? null : RangerSpecs.find(weaponId).orElse(null);
    }
}
