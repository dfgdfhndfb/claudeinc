package com.example.bubblegun.client.ranger.logic;

/**
 * A rotation as a unit quaternion, for the first person maths. Angles are radians and follow the game's
 * {@code RotationAxis.POSITIVE_*} conventions: a positive angle turns counter-clockwise looking down the axis
 * towards the origin. Immutable.
 *
 * @param x quaternion x
 * @param y quaternion y
 * @param z quaternion z
 * @param w quaternion w
 */
public record Rotation(float x, float y, float z, float w) {

    /** No rotation. */
    public static final Rotation IDENTITY = new Rotation(0.0f, 0.0f, 0.0f, 1.0f);

    /** A turn of {@code angle} radians about the x axis. */
    public static Rotation aboutX(float angle) {
        float half = angle * 0.5f;
        return new Rotation((float) Math.sin(half), 0.0f, 0.0f, (float) Math.cos(half));
    }

    /** A turn of {@code angle} radians about the y axis. */
    public static Rotation aboutY(float angle) {
        float half = angle * 0.5f;
        return new Rotation(0.0f, (float) Math.sin(half), 0.0f, (float) Math.cos(half));
    }

    /** A turn of {@code angle} radians about the z axis. */
    public static Rotation aboutZ(float angle) {
        float half = angle * 0.5f;
        return new Rotation(0.0f, 0.0f, (float) Math.sin(half), (float) Math.cos(half));
    }

    /**
     * Yaw about y, then pitch about x, then roll about z, applied in that order to the matrices (so a point is
     * rolled first, then pitched, then turned): the order the game's renderers use for a held item.
     */
    public static Rotation yawPitchRoll(float yaw, float pitch, float roll) {
        return aboutY(yaw).then(aboutX(pitch)).then(aboutZ(roll));
    }

    /**
     * The rotation taking the frame whose axes are {@code xAxis}, {@code yAxis}, {@code zAxis} (unit length, at right
     * angles, right-handed) from the standard axes: it turns (1, 0, 0) onto {@code xAxis} and so on.
     */
    public static Rotation ofAxes(Vec3 xAxis, Vec3 yAxis, Vec3 zAxis) {
        float m00 = xAxis.x();
        float m10 = xAxis.y();
        float m20 = xAxis.z();
        float m01 = yAxis.x();
        float m11 = yAxis.y();
        float m21 = yAxis.z();
        float m02 = zAxis.x();
        float m12 = zAxis.y();
        float m22 = zAxis.z();
        float trace = m00 + m11 + m22;
        if (trace > 0.0f) {
            float s = (float) Math.sqrt(trace + 1.0f) * 2.0f;
            return new Rotation((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25f * s).normalized();
        }
        if (m00 > m11 && m00 > m22) {
            float s = (float) Math.sqrt(1.0f + m00 - m11 - m22) * 2.0f;
            return new Rotation(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s).normalized();
        }
        if (m11 > m22) {
            float s = (float) Math.sqrt(1.0f + m11 - m00 - m22) * 2.0f;
            return new Rotation((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s).normalized();
        }
        float s = (float) Math.sqrt(1.0f + m22 - m00 - m11) * 2.0f;
        return new Rotation((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s).normalized();
    }

    /**
     * This rotation followed, in matrix order, by {@code next}: the same as multiplying the matrices by this and then
     * by {@code next} (so a point is turned by {@code next} first).
     */
    public Rotation then(Rotation next) {
        return new Rotation(
                w * next.x + x * next.w + y * next.z - z * next.y,
                w * next.y - x * next.z + y * next.w + z * next.x,
                w * next.z + x * next.y - y * next.x + z * next.w,
                w * next.w - x * next.x - y * next.y - z * next.z);
    }

    /** A point turned by this rotation. */
    public Vec3 rotate(Vec3 point) {
        // v' = v + 2w (q × v) + 2 q × (q × v), with q the vector part.
        Vec3 axis = new Vec3(x, y, z);
        Vec3 twice = axis.cross(point).scale(2.0f);
        return point.add(twice.scale(w)).add(axis.cross(twice));
    }

    /** The rotation {@code amount} of the way from this to {@code other} along the shorter arc. */
    public Rotation slerp(Rotation other, float amount) {
        float cos = x * other.x + y * other.y + z * other.z + w * other.w;
        float sign = cos < 0.0f ? -1.0f : 1.0f;
        cos *= sign;
        float from;
        float to;
        if (cos > 0.9995f) {
            from = 1.0f - amount;
            to = amount * sign;
        } else {
            float angle = (float) Math.acos(cos);
            float sin = (float) Math.sin(angle);
            from = (float) Math.sin((1.0f - amount) * angle) / sin;
            to = (float) Math.sin(amount * angle) / sin * sign;
        }
        return new Rotation(x * from + other.x * to, y * from + other.y * to, z * from + other.z * to,
                w * from + other.w * to).normalized();
    }

    /** This rotation at unit length (the identity if it has none). */
    public Rotation normalized() {
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (!(length > 1.0e-6f) || !Float.isFinite(length)) {
            return IDENTITY;
        }
        return new Rotation(x / length, y / length, z / length, w / length);
    }
}
