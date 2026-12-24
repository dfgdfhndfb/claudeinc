package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * The Tidal Breaker's rules that do not need the game: which variant a move takes by the Ocean Pressure, how big
 * its waves are, the World Tidebreaker's timeline and where its secondary blasts go. Shared by the server and the
 * clients (they work out the same sizes and times from a stage's numbers) and unit-tested.
 */
public final class TideRules {

    /** A landing wave needs a fall of at least this many blocks and this much pressure. */
    public static final double LANDING_MIN_FALL = 3.0;
    public static final int LANDING_MIN_PRESSURE = 1;
    /** Light swings splash wider from this much pressure. */
    public static final int LIGHT_ENHANCED = 2;
    /** The heavy overhead's wave grows and hurts from this much pressure. */
    public static final int HEAVY_ENHANCED = 3;
    /** A critical blow's pulse goes deeper from this much pressure. */
    public static final int CRIT_ENHANCED = 4;
    /** A full charge with this much pressure releases Ocean Breaker. */
    public static final int BREAKER_MIN_PRESSURE = 3;
    /** Ocean Breaker's wave: length of variant 1, and how much each variant adds, blocks; width, blocks. */
    public static final double BREAKER_LENGTH = 12.0;
    public static final double BREAKER_LENGTH_STEP = 2.0;
    public static final double BREAKER_WIDTH = 3.0;
    /** Ocean Breaker's wave takes this long to roll its length, ticks. */
    public static final int BREAKER_TICKS = 14;
    /** Tidal Impact's ring wave: radius without pressure, and how much each stack adds, blocks. */
    public static final double TIDAL_RADIUS = 6.0;
    public static final double TIDAL_RADIUS_STEP = 0.5;
    /** Tidal Impact's jets: how many, and the first comes this long after the slam, then one every step, ticks. */
    public static final int TIDAL_JETS = 5;
    public static final int TIDAL_JET_DELAY = 3;
    public static final int TIDAL_JET_STEP = 2;
    /** World Tidebreaker: the hammer raised this long before the slam, ticks; the arena's radius, blocks. */
    public static final int WORLD_RAISE_TICKS = 40;
    public static final double WORLD_RADIUS = 11.0;
    /** World Tidebreaker's recovery after the slam, ticks (the player cannot make another move until then). */
    public static final int WORLD_RECOVERY_TICKS = 16;
    /** Water columns round the arena and when they burst after the slam (first, then one every step), ticks. */
    public static final int WORLD_COLUMNS = 6;
    public static final int WORLD_COLUMN_DELAY = 3;
    public static final int WORLD_COLUMN_STEP = 2;
    /** The chain of secondary blasts: how many, from and to which distance, when (first, step), ticks. */
    public static final int WORLD_BLASTS = 6;
    public static final double WORLD_BLAST_NEAR = 3.0;
    public static final double WORLD_BLAST_FAR = 9.5;
    public static final int WORLD_BLAST_DELAY = 6;
    public static final int WORLD_BLAST_STEP = 3;
    /** World Tidebreaker's own cooldown, ticks (90 s); Expert mastery shortens it like other specials. */
    public static final int WORLD_COOLDOWN_TICKS = 1800;
    /** Ocean God cast with pressure: extra wave layers, at most. */
    public static final int MAX_OCEAN_LAYERS = 2;
    /** Control effects on bosses last this share as long and are never stronger than level I. */
    public static final double BOSS_CONTROL_SHARE = 0.5;

    private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    private TideRules() {
    }

    /** Whether landing after a fall makes a landing wave. */
    public static boolean landingWave(double fallDistance, int pressure) {
        return fallDistance >= LANDING_MIN_FALL && pressure >= LANDING_MIN_PRESSURE;
    }

    /**
     * The charge's band for the whirlpool round the head: 0 below a fifth, 1 forming, 2 strong, 3 full (the pulsing
     * shell). The server tells clients when it changes.
     */
    public static int chargeBand(float charge) {
        if (!(charge >= 0.2f)) {
            return 0;
        }
        if (charge < 0.6f) {
            return 1;
        }
        return charge < 1.0f ? 2 : 3;
    }

    /** Ocean Breaker's trail variant by the pressure spent on it: 0 (no breaker) below the threshold, then 1..3. */
    public static int breakerVariant(int pressure) {
        if (pressure < BREAKER_MIN_PRESSURE) {
            return 0;
        }
        return Math.min(3, pressure - BREAKER_MIN_PRESSURE + 1);
    }

    /** Whether a charged release is Ocean Breaker: a full charge with enough pressure. */
    public static boolean oceanBreaker(float charge, int pressure) {
        return charge >= 1.0f && breakerVariant(pressure) > 0;
    }

    /** How far Ocean Breaker's wave of a variant rolls, blocks. */
    public static double breakerLength(int variant) {
        return BREAKER_LENGTH + BREAKER_LENGTH_STEP * (Math.max(1, Math.min(3, variant)) - 1);
    }

    /** Tidal Impact's ring wave radius with this much pressure (it is not spent), blocks. */
    public static double tidalRadius(int pressure) {
        return TIDAL_RADIUS + TIDAL_RADIUS_STEP * Math.max(0, Math.min(OceanPressure.MAX_STACKS, pressure));
    }

    /** When Tidal Impact's jet {@code index} bursts, ticks after the slam. */
    public static int tidalJetDelay(int index) {
        return TIDAL_JET_DELAY + Math.max(0, index) * TIDAL_JET_STEP;
    }

    /** When World Tidebreaker's water column {@code index} bursts, ticks after the slam. */
    public static int worldColumnDelay(int index) {
        return WORLD_COLUMN_DELAY + Math.max(0, index) * WORLD_COLUMN_STEP;
    }

    /** When World Tidebreaker's secondary blast {@code index} goes off, ticks after the slam. */
    public static int worldBlastDelay(int index) {
        return WORLD_BLAST_DELAY + Math.max(0, index) * WORLD_BLAST_STEP;
    }

    /** How long World Tidebreaker runs from the raise to its last blast, ticks. */
    public static int worldLength() {
        return WORLD_RAISE_TICKS + Math.max(worldBlastDelay(WORLD_BLASTS - 1), worldColumnDelay(WORLD_COLUMNS - 1));
    }

    /**
     * Where World Tidebreaker's secondary blast {@code index} of {@code count} goes off, relative to the centre
     * (level): along a spiral running outwards from {@link #WORLD_BLAST_NEAR} to {@link #WORLD_BLAST_FAR}, turned
     * by the seed, so the chain is seen to race out round the arena.
     */
    public static Point worldBlast(long seed, int index, int count) {
        int total = Math.max(1, count);
        int slot = Math.max(0, Math.min(total - 1, index));
        double share = total == 1 ? 0.0 : slot / (double) (total - 1);
        double distance = WORLD_BLAST_NEAR + (WORLD_BLAST_FAR - WORLD_BLAST_NEAR) * share;
        double turn = ((seed >>> 16) & 0xFFFF) / 65536.0 * Math.PI * 2.0;
        double angle = turn + GOLDEN_ANGLE * slot;
        return new Point(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
    }

    /** World Tidebreaker's cooldown at a mastery level (Expert and above: 20 % shorter), ticks. */
    public static int worldCooldown(int masteryLevel, float expertShare) {
        return masteryLevel >= 2 ? Math.round(WORLD_COOLDOWN_TICKS * expertShare) : WORLD_COOLDOWN_TICKS;
    }

    /** Extra wave layers an Ocean God cast gets from the caster's pressure: 0, 1 (1–3 stacks) or 2 (4–5). */
    public static int oceanLayers(int pressure) {
        if (pressure <= 0) {
            return 0;
        }
        return pressure >= 4 ? MAX_OCEAN_LAYERS : 1;
    }

    /** How long a control effect (slowness, stun) holds a creature, ticks: shorter on a boss. */
    public static int controlTicks(int ticks, boolean boss) {
        int safe = Math.max(0, ticks);
        return boss ? (int) Math.round(safe * BOSS_CONTROL_SHARE) : safe;
    }

    /** How strong a control effect is on a creature (amplifier): never above level I on a boss. */
    public static int controlLevel(int amplifier, boolean boss) {
        int safe = Math.max(0, amplifier);
        return boss ? 0 : safe;
    }
}
