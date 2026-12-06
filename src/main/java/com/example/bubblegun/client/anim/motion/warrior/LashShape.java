package com.example.bubblegun.client.anim.motion.warrior;

/**
 * The shape of a whip's lash, worked out from where its handle has pointed lately: every piece of the lash points
 * where the handle pointed a moment ago, the further out the longer ago. A lash swung hard therefore trails behind
 * the handle, rolls out in a loop when the handle stops and straightens with its tip last, which is the crack; a
 * slow lash droops under its weight and sways, and it never sinks into the floor.
 *
 * <p>Pure arithmetic on plain arrays (no game classes), so the same shape is drawn in the game and in the
 * animation previews. Points are in any frame whose y axis points up (the world, relative to some origin).
 */
public final class LashShape {

    /** How the delay grows towards the tip: below 1 the inner lash lags proportionally more. */
    private static final double LAG_CURVE = 0.85;
    /** How fast the idle sway runs, radians per tick, and how far its wave travels along the lash. */
    private static final double SWAY_RATE = 0.13;
    private static final double SWAY_WAVE = 2.4;
    /** Shorter than this a direction counts as no direction. */
    private static final double EPSILON = 1.0e-9;

    /** Where the handle was a while ago. */
    @FunctionalInterface
    public interface Handle {

        /**
         * Fills {@code root} with where the lash left the handle {@code ticksAgo} ago and {@code direction} with
         * the way the handle pointed then (any length but zero).
         */
        void at(double ticksAgo, double[] root, double[] direction);
    }

    /**
     * How the lash hangs now.
     *
     * @param length   how long the lash is fully out, blocks
     * @param share    0..1: how much of it is out (the rest is wound up in the hand)
     * @param segments how many pieces it is drawn with (at least 1)
     * @param lag      how long ago the handle pointed the way the tip points now, ticks (0 or more)
     * @param droop    how much the lash sags (0 none; 1 its tip hangs at 45 degrees from a level handle)
     * @param sway     how far the idle sway swings the lash sideways (0 none)
     * @param time     the clock of the sway, ticks
     * @param floor    the lowest the lash may go (the ground under it), or negative infinity for none
     */
    public record Params(double length, double share, int segments, double lag, double droop, double sway,
                         double time, double floor) {

        /**
         * @throws IllegalArgumentException if the lash has no pieces or a negative length or delay
         */
        public Params {
            if (segments < 1) {
                throw new IllegalArgumentException("a lash needs a piece, got " + segments);
            }
            if (length < 0.0 || lag < 0.0 || !Double.isFinite(length) || !Double.isFinite(lag)) {
                throw new IllegalArgumentException("bad lash length " + length + " or lag " + lag);
            }
        }
    }

    private LashShape() {
    }

    /**
     * The points of the lash from the handle (index 0) to the tip (index {@code segments}), each {x, y, z}.
     */
    public static double[][] points(Handle handle, Params params) {
        int segments = params.segments();
        double[][] points = new double[segments + 1][3];
        double[] root = new double[3];
        double[] direction = new double[3];
        handle.at(0.0, root, direction);
        points[0][0] = root[0];
        points[0][1] = Math.max(root[1], params.floor());
        points[0][2] = root[2];
        double piece = params.length() * clamp(params.share()) / segments;
        double[] ignoredRoot = new double[3];
        double[] previous = normalized(direction, new double[] {0.0, -1.0, 0.0});
        for (int index = 1; index <= segments; index++) {
            double along = index / (double) segments;
            handle.at(params.lag() * Math.pow(along, LAG_CURVE), ignoredRoot, direction);
            double[] pointing = normalized(direction, previous);
            // The handle's way, pulled down towards the tip by the lash's weight.
            pointing[1] -= params.droop() * along;
            double[] side = sideways(pointing);
            double swing = params.sway() * along * Math.sin(params.time() * SWAY_RATE + along * SWAY_WAVE);
            pointing[0] += side[0] * swing;
            pointing[2] += side[2] * swing;
            pointing = normalized(pointing, previous);
            double[] from = points[index - 1];
            double[] to = points[index];
            to[0] = from[0] + pointing[0] * piece;
            to[1] = Math.max(params.floor(), from[1] + pointing[1] * piece);
            to[2] = from[2] + pointing[2] * piece;
            previous = pointing;
        }
        return points;
    }

    /** The level unit vector at right angles to a direction (x if the direction is straight up or down). */
    private static double[] sideways(double[] direction) {
        double x = -direction[2];
        double z = direction[0];
        double length = Math.sqrt(x * x + z * z);
        return length < EPSILON ? new double[] {1.0, 0.0, 0.0} : new double[] {x / length, 0.0, z / length};
    }

    /** A unit copy of {@code vector}, or a copy of {@code fallback} if it has no length. */
    private static double[] normalized(double[] vector, double[] fallback) {
        double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (length < EPSILON || !Double.isFinite(length)) {
            return fallback.clone();
        }
        return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
