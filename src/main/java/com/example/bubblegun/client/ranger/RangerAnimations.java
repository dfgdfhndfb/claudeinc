package com.example.bubblegun.client.ranger;

import com.example.bubblegun.ranger.core.RangerEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * What every player's ranger weapon did lately on this client, for the poses, the weapon models' animations and the
 * HUD: the local player's from prediction ({@link RangerInput}), everyone else's from the server's events. Kept in
 * tracks per player so one does not cut another short: the last <i>shot</i>, its <i>critical</i> flare, the running
 * <i>action</i> (reload, inspection, mode switch, special, equip, jam, empty click) and the <i>charge</i> (a draw or
 * charge being held). Times are the entity's age in ticks.
 *
 * <p>Tracks are dropped when their player is gone, changes weapon, or after a while; all of them when the world
 * changes.
 */
@Environment(EnvType.CLIENT)
public final class RangerAnimations {

    /** How long a shot's track lasts, ticks (recoil and the weapon's fire animation are over by then). */
    public static final int SHOT_TICKS = 20;
    /** How long an inspection lasts, ticks. */
    public static final int INSPECT_TICKS = 70;
    private static final int MODE_TICKS = 10;
    private static final int SPECIAL_TICKS = 24;
    private static final int JAM_TICKS = 24;
    private static final int EMPTY_TICKS = 8;
    private static final int MIN_EQUIP_TICKS = 8;
    /** A charge whose end was never heard is given up after this long, ticks. */
    private static final int MAX_CHARGE_TICKS = 1200;
    /** Tracks of players not heard from or seen for this long are dropped, ticks. */
    private static final int FORGET_TICKS = 600;

    /**
     * One thing being played.
     *
     * @param event   what
     * @param age     the entity's age when it started, ticks
     * @param power   its power (draw or charge 0..1 of a shot)
     * @param variant its variant (barrel, new mode index...)
     * @param length  how long it lasts, ticks
     */
    public record Played(RangerEvent event, float age, float power, int variant, float length) {

        /** Ticks since it started. */
        public float elapsed(Entity entity, float tickDelta) {
            return entity.age + tickDelta - age;
        }

        /** How far through it is, 0..1. */
        public float progress(Entity entity, float tickDelta) {
            return Math.max(0.0f, Math.min(1.0f, elapsed(entity, tickDelta) / Math.max(1.0f, length)));
        }
    }

    /** The tracks of one player. */
    private static final class Tracks {
        @Nullable
        private RangerHeld.Weapon weapon;
        @Nullable
        private Played shot;
        @Nullable
        private Played action;
        @Nullable
        private Played charge;
        @Nullable
        private Played critical;
        private long heard;
    }

    private static final Map<Integer, Tracks> TRACKS = new HashMap<>();
    @Nullable
    private static ClientWorld world;
    private static long clock;

    private RangerAnimations() {
    }

    /**
     * Records something a player's weapon did.
     *
     * @param length how long an action lasts, ticks (a reload's length; others use their own); ignored for shots
     */
    public static void record(Entity entity, RangerHeld.Weapon weapon, RangerEvent event, float power, int variant,
                              int length) {
        Tracks tracks = TRACKS.computeIfAbsent(entity.getId(), ignored -> new Tracks());
        if (tracks.weapon != weapon) {
            tracks.weapon = weapon;
            tracks.shot = null;
            tracks.action = null;
            tracks.charge = null;
            tracks.critical = null;
        }
        tracks.heard = clock;
        float age = entity.age;
        switch (event) {
            case FIRE, FIRE_CHARGED -> {
                tracks.shot = new Played(event, age, power, variant, SHOT_TICKS);
                tracks.charge = null;
                if (tracks.action != null && tracks.action.event() == RangerEvent.INSPECT) {
                    tracks.action = null;
                }
            }
            case CRITICAL -> tracks.critical = new Played(event, age, power, variant, SHOT_TICKS);
            case DRAW_START -> tracks.charge = new Played(event, age, power, variant, MAX_CHARGE_TICKS);
            case CHARGE_FULL -> {
                if (tracks.charge != null) {
                    tracks.charge = new Played(RangerEvent.CHARGE_FULL, tracks.charge.age(), 1.0f, variant,
                            MAX_CHARGE_TICKS);
                }
            }
            case CHARGE_CANCEL -> tracks.charge = null;
            case RELOAD_START -> {
                tracks.charge = null;
                tracks.action = new Played(event, age, power, variant, Math.max(1, length));
            }
            case RELOAD_END -> {
                if (tracks.action != null && tracks.action.event() == RangerEvent.RELOAD_START) {
                    tracks.action = null;
                }
            }
            case INSPECT -> tracks.action = new Played(event, age, power, variant, INSPECT_TICKS);
            case MODE_SWITCH, AMMO_SWITCH -> tracks.action = new Played(event, age, power, variant, MODE_TICKS);
            case SPECIAL -> tracks.action = new Played(event, age, power, variant, SPECIAL_TICKS);
            case JAM -> tracks.action = new Played(event, age, power, variant, JAM_TICKS);
            case EMPTY -> tracks.action = new Played(event, age, power, variant, EMPTY_TICKS);
            case EQUIP -> tracks.action = new Played(event, age, power, variant,
                    Math.max(MIN_EQUIP_TICKS, weapon.spec().equipTicks()));
            case UNEQUIP -> {
                tracks.action = null;
                tracks.charge = null;
            }
        }
    }

    /** The player's last shot while its track lasts, or null. */
    @Nullable
    public static Played shot(Entity entity, float tickDelta) {
        Tracks tracks = current(entity);
        return tracks == null ? null : live(tracks.shot, entity, tickDelta);
    }

    /** The player's last critical shot while its flare lasts, or null. */
    @Nullable
    public static Played critical(Entity entity, float tickDelta) {
        Tracks tracks = current(entity);
        return tracks == null ? null : live(tracks.critical, entity, tickDelta);
    }

    /** The player's running action, or null. */
    @Nullable
    public static Played action(Entity entity, float tickDelta) {
        Tracks tracks = current(entity);
        return tracks == null ? null : live(tracks.action, entity, tickDelta);
    }

    /** The running action if it is {@code event}, or null. */
    @Nullable
    public static Played action(Entity entity, RangerEvent event, float tickDelta) {
        Played played = action(entity, tickDelta);
        return played != null && played.event() == event ? played : null;
    }

    /** The draw or charge the player is holding, or null. */
    @Nullable
    public static Played charge(Entity entity, float tickDelta) {
        Tracks tracks = current(entity);
        return tracks == null ? null : live(tracks.charge, entity, tickDelta);
    }

    /**
     * How far a player has drawn or charged, 0..1 (0 when not charging): the local player's from prediction,
     * everyone else's from the time since their draw started.
     */
    public static float chargeProgress(Entity entity, float tickDelta) {
        if (entity == MinecraftClient.getInstance().player) {
            return RangerInput.charge(tickDelta);
        }
        Tracks tracks = current(entity);
        Played charge = tracks == null ? null : live(tracks.charge, entity, tickDelta);
        if (charge == null || tracks.weapon == null) {
            return 0.0f;
        }
        if (charge.event() == RangerEvent.CHARGE_FULL) {
            return 1.0f;
        }
        return Math.min(1.0f, charge.elapsed(entity, tickDelta) / Math.max(1, tracks.weapon.spec().chargeTicks()));
    }

    /** Forgets old tracks; called every client tick. */
    public static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            TRACKS.clear();
        }
        if (world == null) {
            return;
        }
        clock++;
        Iterator<Map.Entry<Integer, Tracks>> entries = TRACKS.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<Integer, Tracks> entry = entries.next();
            Entity entity = world.getEntityById(entry.getKey());
            Tracks tracks = entry.getValue();
            if (entity == null || entity.isRemoved() || clock - tracks.heard > FORGET_TICKS
                    || RangerHeld.held(entity) != tracks.weapon) {
                entries.remove();
            }
        }
    }

    /** Forgets everything (joining a world). */
    public static void clear() {
        TRACKS.clear();
    }

    /** The entity's tracks if they belong to the weapon it holds now. */
    @Nullable
    private static Tracks current(Entity entity) {
        Tracks tracks = TRACKS.get(entity.getId());
        if (tracks == null || tracks.weapon == null || RangerHeld.held(entity) != tracks.weapon) {
            return null;
        }
        return tracks;
    }

    @Nullable
    private static Played live(@Nullable Played played, Entity entity, float tickDelta) {
        if (played == null) {
            return null;
        }
        float elapsed = played.elapsed(entity, tickDelta);
        return elapsed >= 0.0f && elapsed <= played.length() ? played : null;
    }
}
