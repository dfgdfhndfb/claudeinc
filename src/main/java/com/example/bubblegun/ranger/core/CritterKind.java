package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * The little bubble creatures ranger shots turn into. They are light entities with simple steering, not mobs; every
 * player may have at most {@link RangerLimits#MAX_CRITTERS} at once.
 *
 * <p>Damage numbers are shares of the damage of the shot that made the critter.
 */
public enum CritterKind {
    /** Flies after the nearest enemy and stings it a few times. */
    BEE(80, Movement.FLY, 0.55, 0.30f, 10, 3, 0.0f),
    /** A foam dog: bounds after an enemy and bursts into a soap cloud next to it. */
    HOUND(120, Movement.HOP, 0.45, 0.90f, 0, 1, 2.0f),
    /** Drifts to an enemy, clings to it and stings with small shocks for three seconds. */
    JELLYFISH(100, Movement.FLY, 0.35, 0.20f, 10, 6, 0.0f),
    /** Crawls along the ground and bites what it passes. */
    WORM(80, Movement.CRAWL, 0.30, 0.30f, 10, 8, 0.0f),
    /** Leaps at the nearest enemy and bites once, hard. */
    MIMIC(60, Movement.HOP, 0.60, 1.00f, 0, 1, 0.0f),
    /** A homing hydra head that bites once. */
    HYDRA_HEAD(60, Movement.FLY, 0.80, 0.45f, 0, 1, 0.0f),
    /** The Bubble Beast Launcher's creature: chases an enemy for six seconds and bursts into foam. */
    BUBBLE_BEAST(120, Movement.HOP, 0.50, 1.00f, 0, 1, 2.5f),
    /** A small energy copy of the weapon: hovers and fires three bubbles at the nearest enemy. */
    ARSENAL_GUN(50, Movement.HOVER, 0.20, 0.20f, 8, 3, 0.0f);

    /** How a critter gets around. */
    public enum Movement {
        /** Flies straight at its target, ignoring gravity. */
        FLY,
        /** Hovers where it was made, turning to face its target. */
        HOVER,
        /** Falls, and leaps towards its target from the ground. */
        HOP,
        /** Falls and crawls along the ground. */
        CRAWL
    }

    private static final CritterKind[] VALUES = values();

    private final int lifetimeTicks;
    private final Movement movement;
    private final double speed;
    private final float attackShare;
    private final int attackIntervalTicks;
    private final int attacks;
    private final float burstRadius;

    CritterKind(int lifetimeTicks, Movement movement, double speed, float attackShare, int attackIntervalTicks,
                int attacks, float burstRadius) {
        this.lifetimeTicks = lifetimeTicks;
        this.movement = movement;
        this.speed = speed;
        this.attackShare = attackShare;
        this.attackIntervalTicks = attackIntervalTicks;
        this.attacks = attacks;
        this.burstRadius = burstRadius;
    }

    /** The critter with this index, or {@code null} for an unknown index. */
    public static CritterKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /** How long it lives at most, in ticks. */
    public int lifetimeTicks() {
        return lifetimeTicks;
    }

    /** How it moves. */
    public Movement movement() {
        return movement;
    }

    /** Its top speed, blocks per tick. */
    public double speed() {
        return speed;
    }

    /** Damage of one attack (a sting, a bite, its burst), as a share of the damage of the shot that made it. */
    public float attackShare() {
        return attackShare;
    }

    /** Ticks between two attacks; 0 for critters that attack once. */
    public int attackIntervalTicks() {
        return attackIntervalTicks;
    }

    /** How many times it attacks before it pops. */
    public int attacks() {
        return attacks;
    }

    /** Radius of the burst it ends with, in blocks; 0 if it just pops. */
    public float burstRadius() {
        return burstRadius;
    }

    /** The critter's id ({@code bee}, {@code hydra_head}...), for models, sounds and translation keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
