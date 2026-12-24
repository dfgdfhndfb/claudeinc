package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * The geometry of the Ocean God's wave in its own frame: how far ahead of its start S a point is ({@code along}, by
 * the heading) and how far to the side ({@code lateral}, positive to the right of the heading). The crest sweeps a
 * band {@link #FRONT_DEPTH} deep behind the front; the foam wake foams behind it for a while; the middle of the
 * front decides whether a wall stops it; jets burst round the crash. Pure, so the server's sweep can be tested and
 * clients can follow the front with the same numbers.
 */
public final class OceanWave {

    /** How deep the crest is behind the front: what it sweeps over, blocks. */
    public static final double FRONT_DEPTH = 3.0;
    /** A wall this many blocks high, standing from the wave's floor, stops it. */
    public static final int WALL_HEIGHT = 3;
    /** The middle of the front is this share of its width, centred. */
    public static final double MIDDLE_SHARE = 1.0 / 3.0;
    /** Samples across the middle of the front are this far apart at most, blocks. */
    public static final double MIDDLE_STEP = 1.0;
    /** The foam wake reaches this high over the wave's floor, blocks. */
    public static final double WAKE_HEIGHT = 2.5;
    /** Jets burst between these shares of the crash's radius from its centre. */
    public static final double JET_NEAR = 0.45;
    public static final double JET_FAR = 0.95;
    /** How far a jet may stray from its even slot round the ring, as a share of the slot. */
    public static final double JET_JITTER = 0.35;

    private static final double TAU = Math.PI * 2.0;

    private OceanWave() {
    }

    /**
     * A point in the wave's frame.
     *
     * @param along   ahead of the start along the heading, blocks
     * @param lateral to the right of the heading, blocks
     */
    public record Local(double along, double lateral) {
    }

    /**
     * Where a point lies in the wave's frame.
     *
     * @param dx      the point's x minus the start's
     * @param dz      the point's z minus the start's
     * @param heading the wave's level heading at length 1
     */
    public static Local local(double dx, double dz, Point heading) {
        double along = dx * heading.x() + dz * heading.z();
        double lateral = -dx * heading.z() + dz * heading.x();
        return new Local(along, lateral);
    }

    /**
     * The point at {@code along}, {@code lateral} in the wave's frame, relative to its start.
     */
    public static Point world(double along, double lateral, Point heading) {
        return new Point(heading.x() * along - heading.z() * lateral, 0.0,
                heading.z() * along + heading.x() * lateral);
    }

    /**
     * Whether a body is under the crest: within {@link #FRONT_DEPTH} behind the front and within the wave's width.
     *
     * @param front     how far the front has rolled, blocks
     * @param halfWidth half the wave's width, blocks
     * @param reach     the body's own half width, so one touching the crest counts, blocks
     */
    public static boolean underCrest(Local point, double front, double halfWidth, double reach) {
        double slack = Math.max(0.0, reach);
        return point.along() <= front + slack && point.along() >= front - FRONT_DEPTH - slack
                && Math.abs(point.lateral()) <= halfWidth + slack;
    }

    /**
     * Whether a body stands in the foam wake: behind the crest, no farther back than where the front was
     * {@code pressure} ticks ago, and within the wave's width.
     *
     * @param front     how far the front has rolled now, blocks
     * @param frontThen how far it had rolled {@code pressure} ticks ago, blocks
     * @param halfWidth half the wave's width, blocks
     */
    public static boolean inWake(Local point, double front, double frontThen, double halfWidth) {
        double from = Math.max(0.0, frontThen);
        double to = front - FRONT_DEPTH;
        return to > from && point.along() >= from && point.along() <= to
                && Math.abs(point.lateral()) <= halfWidth;
    }

    /**
     * How far the front has rolled at {@code ticks} since the cast: along the timeline, or stuck where it stopped.
     *
     * @param length       how far it rolls if nothing stops it, blocks
     * @param stopTick     the tick it stopped at, or a negative number if it has not
     * @param stopDistance how far it had rolled when it stopped, blocks
     */
    public static double frontDistance(OceanTimeline timeline, double length, double ticks, int stopTick,
                                       double stopDistance) {
        if (stopTick >= 0 && ticks >= stopTick) {
            return Math.max(0.0, stopDistance);
        }
        double safeLength = Double.isFinite(length) ? Math.max(0.0, length) : 0.0;
        double rolled = safeLength * timeline.frontShare(ticks);
        return stopTick >= 0 ? Math.min(rolled, Math.max(0.0, stopDistance)) : rolled;
    }

    /**
     * Where to look for a wall across the middle of the front: lateral offsets, centred, at most
     * {@link #MIDDLE_STEP} apart, at least one (the very middle).
     *
     * @param width the wave's width, blocks
     */
    public static double[] middleOffsets(double width) {
        double span = Double.isFinite(width) ? Math.max(0.0, width) * MIDDLE_SHARE : 0.0;
        int count = Math.max(1, (int) Math.floor(span / MIDDLE_STEP) + 1);
        double[] offsets = new double[count];
        if (count == 1) {
            return offsets;
        }
        double step = span / (count - 1);
        for (int index = 0; index < count; index++) {
            offsets[index] = -span * 0.5 + step * index;
        }
        return offsets;
    }

    /**
     * Whether a wall stops the wave: at least half of the middle's samples are walled off.
     *
     * @param walled  how many samples found a wall of {@link #WALL_HEIGHT} or more
     * @param sampled how many samples were taken
     */
    public static boolean stopped(int walled, int sampled) {
        return sampled > 0 && walled * 2 >= sampled;
    }

    /**
     * Where the secondary jets burst round the crash, relative to its centre (level): evenly round a ring, each
     * knocked a little off its slot and in or out, the same for the same seed.
     *
     * @param jets   how many
     * @param radius the crash's radius, blocks
     */
    public static Point[] jetOffsets(long seed, int jets, double radius) {
        int count = Math.max(0, jets);
        Point[] offsets = new Point[count];
        double reach = Double.isFinite(radius) ? Math.max(0.0, radius) : 0.0;
        double turn = unit(seed, 0, 0, 11) * TAU;
        for (int index = 0; index < count; index++) {
            double slot = TAU / count;
            double angle = turn + slot * index + (unit(seed, index, 0, 12) - 0.5) * slot * JET_JITTER * 2.0;
            double distance = reach * (JET_NEAR + (JET_FAR - JET_NEAR) * unit(seed, index, 0, 13));
            offsets[index] = new Point(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
        }
        return offsets;
    }

    /**
     * A number from 0 (inclusive) to 1 (exclusive) for a cell and a purpose, the same every time: which cells of
     * the swept ground foam over, which turn soapy, where the wake leaves its pools.
     */
    public static double unit(long seed, int x, int z, int salt) {
        long h = seed ^ 0x9E3779B97F4A7C15L * (salt + 1L);
        h ^= x * 0x632BE59BD9B4E019L;
        h = mix(h);
        h ^= z * 0xC2B2AE3D27D4EB4FL;
        h = mix(h);
        return (h >>> 11) * 0x1.0p-53;
    }

    private static long mix(long value) {
        long z = value;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
