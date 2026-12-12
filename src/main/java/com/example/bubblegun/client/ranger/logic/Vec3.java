package com.example.bubblegun.client.ranger.logic;

/**
 * A point or direction in 3D for the first person maths (view space: x right, y up, the camera looking along -z;
 * units are blocks unless said otherwise). Immutable; free of the game's classes so the maths can be unit tested.
 *
 * @param x x
 * @param y y
 * @param z z
 */
public record Vec3(float x, float y, float z) {

    /** The origin. */
    public static final Vec3 ZERO = new Vec3(0.0f, 0.0f, 0.0f);
    /** Straight up. */
    public static final Vec3 UP = new Vec3(0.0f, 1.0f, 0.0f);

    /** This plus another. */
    public Vec3 add(Vec3 other) {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    /** This minus another. */
    public Vec3 subtract(Vec3 other) {
        return new Vec3(x - other.x, y - other.y, z - other.z);
    }

    /** This times a number. */
    public Vec3 scale(float factor) {
        return new Vec3(x * factor, y * factor, z * factor);
    }

    /** The dot product. */
    public float dot(Vec3 other) {
        return x * other.x + y * other.y + z * other.z;
    }

    /** The cross product, this × other. */
    public Vec3 cross(Vec3 other) {
        return new Vec3(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x);
    }

    /** The length. */
    public float length() {
        return (float) Math.sqrt(dot(this));
    }

    /**
     * This direction at unit length, or {@code fallback} if this is too short to have a direction (or not made of
     * numbers).
     */
    public Vec3 normalize(Vec3 fallback) {
        float length = length();
        if (!(length > 1.0e-6f) || !Float.isFinite(length)) {
            return fallback;
        }
        return scale(1.0f / length);
    }

    /** The point {@code amount} of the way from this to {@code other} (0 here, 1 there). */
    public Vec3 lerp(Vec3 other, float amount) {
        return new Vec3(x + (other.x - x) * amount, y + (other.y - y) * amount, z + (other.z - z) * amount);
    }
}
