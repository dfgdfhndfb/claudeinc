package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * When the parts of an Ocean God cast happen and where its wave is at every moment, worked out the same way on the
 * server and on every client from the numbers of the {@link UltimateStage#CAST} stage. Ticks count from the cast:
 * the caster awakens the ocean ({@link #awakenTicks}), the Ocean Gate forms over the wave's start
 * ({@link #gateTicks}), then the wave rolls from its start S to its end E in {@link #travelTicks}, its front moving
 * linearly. The server stops it early at an obstacle ({@link UltimateStage#OCEAN_BREAK}, which carries the collapse's
 * length in ticks as its index); the crash and the secondary jets are timed from that stage with
 * {@link #crashDelay} and {@link #jetDelay}.
 *
 * @param awakenTicks how long the awakening lasts, ticks (at least 1)
 * @param gateTicks   how long the gate takes to form, ticks (at least 1)
 * @param travelTicks how long the front takes to roll the whole way from S to E, ticks (at least 1)
 * @param width       the wave's width, blocks
 * @param height      the wave's height at its crest, blocks
 */
public record OceanTimeline(int awakenTicks, int gateTicks, int travelTicks, double width, double height) {

    /** The wave starts this share of its length short of the target: S = target − heading × length × 0.6. */
    public static final double START_SHARE = 0.6;
    /** The gate's centre is this share of the wave's height over its start. */
    public static final double GATE_LIFT = 0.9;
    /** The crest crashes down at this share of the collapse. */
    public static final double CRASH_SHARE = 0.55;
    /** The secondary jets keep bursting this long past the end of the collapse at most, ticks. */
    public static final int JET_TAIL = 10;
    /** The area settles this long after the last jet, ticks. */
    public static final int SETTLE_GAP = 6;
    /** Ticks per second. */
    private static final double TICKS_PER_SECOND = 20.0;
    /** The slowest wave the timing accepts, blocks per second (anything slower is treated as this). */
    private static final double MIN_SPEED = 0.1;

    /** A timeline with every value kept sensible. */
    public OceanTimeline {
        awakenTicks = Math.max(1, awakenTicks);
        gateTicks = Math.max(1, gateTicks);
        travelTicks = Math.max(1, travelTicks);
        width = Double.isFinite(width) ? Math.max(1.0, width) : 14.0;
        height = Double.isFinite(height) ? Math.max(1.0, height) : 9.0;
    }

    /**
     * How long a wave rolling {@code length} blocks at {@code blocksPerSecond} takes, ticks (at least 1).
     */
    public static int travelTicks(double length, double blocksPerSecond) {
        double safeLength = Double.isFinite(length) ? Math.max(0.0, length) : 0.0;
        double speed = Double.isFinite(blocksPerSecond) ? Math.max(MIN_SPEED, blocksPerSecond) : MIN_SPEED;
        return Math.max(1, (int) Math.round(safeLength / speed * TICKS_PER_SECOND));
    }

    /**
     * The wave's level heading: the horizontal direction from the caster to the target, at length 1; +X if there
     * is none (the target right under the caster).
     */
    public static Point heading(double dx, double dz) {
        return new Point(dx, 0.0, dz).normalized(new Point(1.0, 0.0, 0.0));
    }

    /**
     * Where the wave starts: {@code length × }{@link #START_SHARE} short of the target along the heading, at the
     * target's height (the server then drops it onto the ground there).
     *
     * @param heading the level heading ({@link #heading}); normalised again here
     */
    public static Point start(Point target, Point heading, double length) {
        Point level = heading(heading.x(), heading.z());
        double safeLength = Double.isFinite(length) ? Math.max(0.0, length) : 0.0;
        return target.subtract(level.scale(safeLength * START_SHARE));
    }

    /** The tick the gate starts to form. */
    public int gateTick() {
        return awakenTicks;
    }

    /** The tick the wave breaks out of the gate and starts to roll. */
    public int surgeTick() {
        return awakenTicks + gateTicks;
    }

    /** The tick the front reaches the end E, if nothing stops it first. */
    public int plannedBreakTick() {
        return surgeTick() + travelTicks;
    }

    /**
     * How far the front has rolled at {@code ticks} since the cast (fractions allowed), as a share of the whole way:
     * 0 before the surge, rising linearly to 1 at {@link #plannedBreakTick()}, 1 after.
     */
    public double frontShare(double ticks) {
        if (!Double.isFinite(ticks)) {
            return 0.0;
        }
        double share = (ticks - surgeTick()) / travelTicks;
        return Math.max(0.0, Math.min(1.0, share));
    }

    /**
     * Where the front is at {@code ticks} since the cast.
     *
     * @param start  S, the wave's start on the ground
     * @param travel E − S, the whole way it rolls (the CAST stage's direction)
     */
    public Point front(Point start, Point travel, double ticks) {
        return start.add(travel.scale(frontShare(ticks)));
    }

    /** The centre of the Ocean Gate over the wave's start S. */
    public Point gateCentre(Point start) {
        return start.add(new Point(0.0, height * GATE_LIFT, 0.0));
    }

    /**
     * How tall the wave stands at {@code ticks} since the cast, as a share of its full height: nothing before the
     * gate, rising smoothly while the gate forms, full from the surge on.
     */
    public double heightShare(double ticks) {
        if (!Double.isFinite(ticks) || ticks <= gateTick()) {
            return 0.0;
        }
        return smooth((ticks - gateTick()) / gateTicks);
    }

    /**
     * When the crest crashes down after the front stops, ticks after {@link UltimateStage#OCEAN_BREAK} (1 to the
     * collapse's length).
     *
     * @param collapseTicks how long the collapse lasts, ticks
     */
    public static int crashDelay(int collapseTicks) {
        int collapse = Math.max(1, collapseTicks);
        return Math.max(1, Math.min(collapse, (int) Math.round(collapse * CRASH_SHARE)));
    }

    /**
     * When secondary jet {@code index} bursts, ticks after {@link UltimateStage#OCEAN_BREAK}: the jets follow the
     * crash one after another, each on a later tick than the one before, over the rest of the collapse and up to
     * {@link #JET_TAIL} ticks past it.
     *
     * @param index         which jet, from 0
     * @param jets          how many there are
     * @param collapseTicks how long the collapse lasts, ticks
     */
    public static int jetDelay(int index, int jets, int collapseTicks) {
        int collapse = Math.max(1, collapseTicks);
        int crash = crashDelay(collapse);
        int count = Math.max(1, jets);
        int span = collapse - crash + JET_TAIL;
        int spacing = Math.max(1, span / count);
        return crash + 1 + Math.max(0, index) * spacing;
    }

    /**
     * When the area settles, ticks after {@link UltimateStage#OCEAN_BREAK}: after the collapse and the last jet.
     */
    public static int settleDelay(int jets, int collapseTicks) {
        int collapse = Math.max(1, collapseTicks);
        int lastJet = jets > 0 ? jetDelay(jets - 1, jets, collapse) : 0;
        return Math.max(collapse, lastJet) + SETTLE_GAP;
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
