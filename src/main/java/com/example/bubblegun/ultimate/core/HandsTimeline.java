package com.example.bubblegun.ultimate.core;

/**
 * When the parts of a Hands of the Abyss cast happen, worked out the same way on the server and on every client from
 * the numbers of the {@link UltimateStage#CAST} stage. Ticks count from the cast: dark circles open under the chosen
 * foes ({@link #markTicks}), the hands rise and grasp ({@link #graspTicks}; the hands are entities, drawn from their
 * own state), then the final clutch ({@link #clutchTicks}): the hands gather round the centre, rise with open
 * fingers ({@link #clutchRaiseTick()}), close together ({@link #clutchCloseTick()}) and crush
 * ({@link #crushTick()}), then sink ({@link #sinkEndTick()}).
 *
 * <p>The circles come in one {@code UltimatePlanPayload} on {@link #CHANNEL_MARKS} per batch (the cast's first
 * targets, then each batch of foes grabbed later): records of {@link #MARK_FIELDS} floats.
 *
 * @param markTicks   how long the circles show before the first hands rise, ticks (at least 1)
 * @param graspTicks  how long the hands grasp, ticks (at least 1)
 * @param clutchTicks how long the final clutch takes, from gathering to the crush, ticks (at least 3)
 * @param radius      the area's radius, blocks
 * @param hands       how many hands the cast planned (grasping and caging)
 */
public record HandsTimeline(int markTicks, int graspTicks, int clutchTicks, double radius, int hands) {

    /**
     * The plan channel of the dark circles. Each record: x, y, z (the ground the hand rises from), the circle's
     * radius, the hand's role ({@code HandRole} id) and the cast tick it rises at.
     */
    public static final int CHANNEL_MARKS = 1;
    /** Floats per record on {@link #CHANNEL_MARKS}. */
    public static final int MARK_FIELDS = 6;
    /** How long the hands take to sink back at the end, ticks (the {@code sink} animation). */
    public static final int SINK_TICKS = 20;
    /** The longest the hands close together before the crush, ticks (the {@code clutch_close} animation). */
    public static final int CLOSE_TICKS = 8;
    /** The longest the hands rise with open fingers, ticks (the {@code clutch_raise} animation). */
    public static final int RAISE_TICKS = 16;
    /** The first hands rise this many ticks apart. */
    public static final int RISE_STAGGER = 2;
    /** The last of the first hands rises at most this long after the first. */
    public static final int MAX_STAGGER = 12;
    /** How high the hands rise during the clutch, blocks. */
    public static final double CLUTCH_LIFT = 2.5;
    /** Room each hand takes round the gathering ring, blocks of its circumference. */
    public static final double GATHER_SPACING = 2.4;
    /** The gathering ring is never smaller than this, blocks. */
    public static final double GATHER_MIN = 3.0;
    /** Room each hand takes round the ring once they have closed together, blocks of its circumference. */
    public static final double CLOSE_SPACING = 1.1;
    /** The closed ring is never smaller than this, blocks. */
    public static final double CLOSE_MIN = 1.2;

    private static final double TAU = Math.PI * 2.0;
    /** The shortest clutch: a tick each to gather, raise and close. */
    private static final int MIN_CLUTCH = 3;

    /** A timeline with every value kept sensible. */
    public HandsTimeline {
        markTicks = Math.max(1, markTicks);
        graspTicks = Math.max(1, graspTicks);
        clutchTicks = Math.max(MIN_CLUTCH, clutchTicks);
        radius = Double.isFinite(radius) ? Math.max(1.0, radius) : 12.0;
        hands = Math.max(0, hands);
    }

    /** The tick the first hands rise. */
    public int graspTick() {
        return markTicks;
    }

    /** The tick hand {@code index} of the first wave rises: a little after the one before, never all at once. */
    public int riseTick(int index) {
        return graspTick() + Math.min(MAX_STAGGER, Math.max(0, index) * RISE_STAGGER);
    }

    /** The tick the hands let go and gather for the final clutch. */
    public int clutchTick() {
        return markTicks + graspTicks;
    }

    /** How long the hands close together, ticks. */
    public int closeTicks() {
        return Math.max(1, Math.min(CLOSE_TICKS, clutchTicks / 4));
    }

    /** How long the hands rise with open fingers, ticks. */
    public int raiseTicks() {
        return Math.max(1, Math.min(RAISE_TICKS, (clutchTicks - closeTicks()) / 2));
    }

    /** The tick the gathered hands start to rise with open fingers. */
    public int clutchRaiseTick() {
        return clutchCloseTick() - raiseTicks();
    }

    /** The tick the hands start to close together. */
    public int clutchCloseTick() {
        return crushTick() - closeTicks();
    }

    /** The tick the hands meet: the shock wave of water. */
    public int crushTick() {
        return clutchTick() + clutchTicks;
    }

    /** The tick the last hand has sunk back. */
    public int sinkEndTick() {
        return crushTick() + SINK_TICKS;
    }

    /**
     * The radius of the clutch's ring of {@code count} hands at {@code ticks} since the cast: the gathering ring
     * until they close, shrinking smoothly to the closed ring at the crush.
     */
    public double ringRadiusAt(double ticks, int count) {
        double gather = gatherRadius(count);
        double closed = closedRadius(count);
        if (!Double.isFinite(ticks) || ticks <= clutchCloseTick()) {
            return gather;
        }
        double share = smooth((ticks - clutchCloseTick()) / closeTicks());
        return gather + (closed - gather) * share;
    }

    /** How high over the ground the clutch's hands are at {@code ticks} since the cast, blocks. */
    public double clutchLiftAt(double ticks) {
        if (!Double.isFinite(ticks) || ticks <= clutchRaiseTick()) {
            return 0.0;
        }
        if (ticks >= crushTick()) {
            return 0.0;
        }
        return CLUTCH_LIFT * smooth((ticks - clutchRaiseTick()) / raiseTicks());
    }

    /** The radius the hands gather on round the centre: room for all of them, at least {@link #GATHER_MIN}. */
    public static double gatherRadius(int count) {
        return Math.max(GATHER_MIN, Math.max(0, count) * GATHER_SPACING / TAU);
    }

    /** The radius the hands close to at the crush, at least {@link #CLOSE_MIN}. */
    public static double closedRadius(int count) {
        return Math.max(CLOSE_MIN, Math.max(0, count) * CLOSE_SPACING / TAU);
    }

    /**
     * The angle of hand {@code index} of {@code count} round a ring (the clutch's or the cage's), radians: evenly
     * spaced, turned by a phase picked from the seed so no two casts look alike.
     */
    public static double ringAngle(int index, int count, long seed) {
        double phase = ((seed >>> 8) & 0xFFFF) / 65536.0 * TAU;
        return phase + TAU * Math.max(0, index) / Math.max(1, count);
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
