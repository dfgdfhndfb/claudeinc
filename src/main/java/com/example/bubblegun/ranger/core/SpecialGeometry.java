package com.example.bubblegun.ranger.core;

/**
 * Small vector maths for special attacks, kept free of the game so the formations can be tested: points, the
 * shooter's view frame (the game's yaw and pitch in degrees), and steady pseudo-random numbers from a seed, so the
 * server and every client place the same things in the same places.
 */
public final class SpecialGeometry {

    private SpecialGeometry() {
    }

    /** A point or a direction. */
    public record Point(double x, double y, double z) {
        /** The origin. */
        public static final Point ZERO = new Point(0.0, 0.0, 0.0);

        /** This plus another. */
        public Point add(Point other) {
            return new Point(x + other.x, y + other.y, z + other.z);
        }

        /** This minus another. */
        public Point subtract(Point other) {
            return new Point(x - other.x, y - other.y, z - other.z);
        }

        /** This times a number. */
        public Point scale(double factor) {
            return new Point(x * factor, y * factor, z * factor);
        }

        /** Its length. */
        public double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }

        /** This at length 1, or {@code fallback} if it has no length or is not finite. */
        public Point normalized(Point fallback) {
            double length = length();
            return length > 1.0e-9 && Double.isFinite(length) ? scale(1.0 / length) : fallback;
        }

        /** The distance to another point. */
        public double distanceTo(Point other) {
            return subtract(other).length();
        }

        /** Whether every coordinate is finite. */
        public boolean finite() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
        }
    }

    /**
     * The shooter's view: where they look, their right and their up.
     *
     * @param forward where they look
     * @param right   to their right, level
     * @param up      up from their view
     */
    public record Frame(Point forward, Point right, Point up) {

        /** The frame of a view turned {@code yaw} and tipped {@code pitch} degrees (the game's convention). */
        public static Frame of(float yaw, float pitch) {
            double yawRadians = Math.toRadians(Float.isFinite(yaw) ? yaw : 0.0f);
            double pitchRadians = Math.toRadians(Float.isFinite(pitch) ? Math.max(-89.9f, Math.min(89.9f, pitch))
                    : 0.0f);
            Point forward = new Point(-Math.sin(yawRadians) * Math.cos(pitchRadians), -Math.sin(pitchRadians),
                    Math.cos(yawRadians) * Math.cos(pitchRadians));
            Point right = new Point(-Math.cos(yawRadians), 0.0, -Math.sin(yawRadians));
            Point up = new Point(right.y() * forward.z() - right.z() * forward.y(),
                    right.z() * forward.x() - right.x() * forward.z(),
                    right.x() * forward.y() - right.y() * forward.x());
            return new Frame(forward, right, up.normalized(new Point(0.0, 1.0, 0.0)));
        }

        /** A point {@code ahead} along the view, {@code across} to the right and {@code above} up from it. */
        public Point at(Point origin, double ahead, double across, double above) {
            return origin.add(forward.scale(ahead)).add(right.scale(across)).add(up.scale(above));
        }
    }

    /** A steady number in 0..1 from a seed and an index (the same everywhere for the same pair). */
    public static double noise(long seed, int index) {
        long mixed = seed * 0x9E3779B97F4A7C15L + index * 0xC2B2AE3D27D4EB4FL;
        mixed ^= mixed >>> 33;
        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;
        mixed *= 0xC4CEB9FE1A85EC53L;
        mixed ^= mixed >>> 33;
        return (mixed >>> 11) * 0x1.0p-53;
    }

    /** A point in a flat disc of {@code radius} round {@code centre}, steady for the seed and index. */
    public static Point inDisc(Point centre, double radius, long seed, int index) {
        double angle = noise(seed, index * 2) * Math.PI * 2.0;
        double distance = Math.sqrt(noise(seed, index * 2 + 1)) * radius;
        return centre.add(new Point(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance));
    }
}
