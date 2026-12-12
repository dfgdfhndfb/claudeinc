package com.example.bubblegun.client.ranger.logic;

/**
 * Places the player's arm in first person so its hand holds a point of the weapon: the arm (a game model part,
 * hanging from its shoulder pivot along its +y, its front at -z) is turned to point from the shoulder at the grip,
 * its front kept towards {@code up}, and stretched along its length (within limits) so the hand reaches. If the
 * grip is too far or too close for the stretch allowed, the shoulder slides along the line rather than the hand
 * missing the grip.
 */
public final class ArmReach {

    /** The arm is never drawn shorter or longer than these shares of its own length. */
    public static final float MIN_STRETCH = 0.6f;
    public static final float MAX_STRETCH = 1.6f;
    private static final float PIXEL = 1.0f / 16.0f;

    /**
     * Where an arm is drawn: the part at its own pivot (zero), placed at {@code origin}, turned by
     * {@code rotation} and scaled by {@code width} across and {@code length} along its +y.
     *
     * @param origin   where the shoulder pivot goes
     * @param rotation how the arm is turned
     * @param width    scale across the arm (x and z)
     * @param length   scale along the arm (y)
     */
    public record Arm(Vec3 origin, Rotation rotation, float width, float length) {

        /** Where a point of the arm part's own space (model pixels) ends up. */
        public Vec3 apply(Vec3 pixels) {
            Vec3 scaled = new Vec3(pixels.x() * width * PIXEL, pixels.y() * length * PIXEL,
                    pixels.z() * width * PIXEL);
            return origin.add(rotation.rotate(scaled));
        }
    }

    private ArmReach() {
    }

    /**
     * Places an arm.
     *
     * @param shoulder where the shoulder would be, view space blocks
     * @param grip     the point the hand must hold, view space blocks
     * @param hand     where the hand holds, in the arm part's own space (model pixels from its pivot; the game's
     *                 right arm holds at (-1, 10, -2), its left at (1, 10, -2))
     * @param width    how big the arm is drawn (1 = the game's size)
     * @param up       which way the arm's front should face (it is kept at right angles to the arm)
     */
    public static Arm reach(Vec3 shoulder, Vec3 grip, Vec3 hand, float width, Vec3 up) {
        float size = Float.isFinite(width) && width > 0.0f ? width : 1.0f;
        Vec3 direction = grip.subtract(shoulder).normalize(new Vec3(0.0f, 0.0f, -1.0f));
        float distance = grip.subtract(shoulder).length();

        // The arm's +y along the direction, its front (-z) towards up.
        Vec3 facing = up.subtract(direction.scale(up.dot(direction)));
        facing = facing.normalize(Math.abs(direction.y()) < 0.9f ? Vec3.UP : new Vec3(0.0f, 0.0f, -1.0f));
        Vec3 zAxis = facing.scale(-1.0f);
        Vec3 xAxis = direction.cross(zAxis).normalize(new Vec3(1.0f, 0.0f, 0.0f));
        zAxis = xAxis.cross(direction);
        Rotation aligned = Rotation.ofAxes(xAxis, direction, zAxis);

        // Stretch so the hand (which sits a little off the arm's line) is as far from the shoulder as the grip.
        float across = hand.x() * hand.x() + hand.z() * hand.z();
        float along = Math.abs(hand.y()) > 1.0e-6f ? hand.y() : 1.0f;
        float wanted = distance / (size * PIXEL);
        float stretch = (float) Math.sqrt(Math.max(0.0f, wanted * wanted - across)) / along;
        stretch = Math.max(MIN_STRETCH, Math.min(MAX_STRETCH, Float.isFinite(stretch) ? stretch : 1.0f));
        float length = size * stretch;

        // Turn the arm a little more so the hand itself, not the arm's line, points at the grip.
        Vec3 handOffset = aligned.rotate(new Vec3(hand.x() * size * PIXEL, hand.y() * length * PIXEL,
                hand.z() * size * PIXEL));
        Rotation rotation = shortestArc(handOffset.normalize(direction), direction).then(aligned);
        Vec3 reach = rotation.rotate(new Vec3(hand.x() * size * PIXEL, hand.y() * length * PIXEL,
                hand.z() * size * PIXEL));
        return new Arm(grip.subtract(reach), rotation, size, length);
    }

    /** The smallest rotation turning direction {@code from} onto {@code to} (both of unit length). */
    static Rotation shortestArc(Vec3 from, Vec3 to) {
        float cos = from.dot(to);
        if (cos > 0.999999f) {
            return Rotation.IDENTITY;
        }
        if (cos < -0.999999f) {
            Vec3 axis = from.cross(new Vec3(1.0f, 0.0f, 0.0f));
            if (axis.length() < 1.0e-3f) {
                axis = from.cross(Vec3.UP);
            }
            axis = axis.normalize(Vec3.UP);
            return new Rotation(axis.x(), axis.y(), axis.z(), 0.0f);
        }
        Vec3 axis = from.cross(to);
        return new Rotation(axis.x(), axis.y(), axis.z(), 1.0f + cos).normalized();
    }
}
