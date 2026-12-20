package com.example.bubblegun.ultimate.core;

/**
 * When the parts of an Abyssal Singularity happen and how big it is at every moment, worked out the same way on the
 * server and on every client. Ticks count from the cast: a small dark seed appears ({@link #seedTicks}), swells to
 * its full radius ({@link #growTicks}), pulls ({@link #pullTicks}), collapses to a point ({@link #collapseTicks})
 * and erupts at {@link #eruptionTick()}.
 *
 * @param seedTicks     how long the seed takes to appear, ticks (at least 1)
 * @param growTicks     how long it swells, ticks (at least 1)
 * @param pullTicks     how long it pulls at full size, ticks (at least 1)
 * @param collapseTicks how long it collapses, ticks (at least 1)
 * @param radius        its full radius, blocks
 */
public record SingularityTimeline(int seedTicks, int growTicks, int pullTicks, int collapseTicks, double radius) {

    /** The seed's radius, as a share of the full radius. */
    public static final double SEED_SHARE = 0.12;
    /** What is left right before the eruption, as a share of the full radius. */
    public static final double COLLAPSED_SHARE = 0.04;
    /** How much it wobbles while it pulls, as a share of its radius. */
    public static final double WOBBLE_SHARE = 0.05;

    /** A timeline with every value kept sensible. */
    public SingularityTimeline {
        seedTicks = Math.max(1, seedTicks);
        growTicks = Math.max(1, growTicks);
        pullTicks = Math.max(1, pullTicks);
        collapseTicks = Math.max(1, collapseTicks);
        radius = Double.isFinite(radius) ? Math.max(0.5, radius) : 6.0;
    }

    /** The tick it starts to swell. */
    public int growTick() {
        return seedTicks;
    }

    /** The tick it starts to pull. */
    public int pullTick() {
        return seedTicks + growTicks;
    }

    /** The tick it starts to collapse. */
    public int collapseTick() {
        return pullTick() + pullTicks;
    }

    /** The tick it erupts. */
    public int eruptionTick() {
        return collapseTick() + collapseTicks;
    }

    /**
     * Its radius at {@code ticks} since the cast (fractions allowed); 0 after the eruption.
     */
    public double radiusAt(double ticks) {
        if (ticks < 0.0 || ticks >= eruptionTick()) {
            return 0.0;
        }
        if (ticks < growTick()) {
            return radius * SEED_SHARE * smooth(ticks / seedTicks);
        }
        if (ticks < pullTick()) {
            double share = smooth((ticks - growTick()) / growTicks);
            return radius * (SEED_SHARE + (1.0 - SEED_SHARE) * share);
        }
        if (ticks < collapseTick()) {
            double wobble = Math.sin((ticks - pullTick()) * 0.9) * WOBBLE_SHARE;
            return radius * (1.0 + wobble);
        }
        double share = (ticks - collapseTick()) / collapseTicks;
        // Slow at first, then all at once.
        double shrink = share * share * share;
        return radius * (1.0 - (1.0 - COLLAPSED_SHARE) * shrink);
    }

    /** How strongly it pulls at {@code ticks} since the cast, 0 to 1: rising while it swells, full while it pulls. */
    public double pullAt(double ticks) {
        if (ticks < growTick() || ticks >= eruptionTick()) {
            return 0.0;
        }
        if (ticks < pullTick()) {
            return 0.35 * smooth((ticks - growTick()) / growTicks);
        }
        if (ticks < collapseTick()) {
            return 0.35 + 0.65 * smooth((ticks - pullTick()) / Math.min(10.0, pullTicks));
        }
        return 1.0;
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
