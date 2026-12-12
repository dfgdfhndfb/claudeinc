package com.example.bubblegun.client.fx;

/**
 * How one playing of an effect differs from the file: bigger, tinted, stronger, denser, aimed.
 *
 * @param scale      multiplies sizes, speeds and radii (above 0)
 * @param tint       multiplies particle and flash colours, 0xAARRGGBB (white leaves them as designed)
 * @param strength   multiplies distortion, shake, field-of-view and screen pulses (0 turns them off)
 * @param density    multiplies how many particles are emitted (0 none, 1 as designed)
 * @param directionX x of a direction the effect is aimed along (where a blow came from, for a shield's ripple);
 *                   all three 0 for none
 * @param directionY y of that direction
 * @param directionZ z of that direction
 */
public record FxParams(float scale, int tint, float strength, float density, float directionX, float directionY,
                       float directionZ) {

    /** As designed. */
    public static final FxParams DEFAULT = new FxParams(1.0f, 0xFFFFFFFF, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f);

    /**
     * @throws IllegalArgumentException if the scale is not a number above 0, the strength or density is negative or
     *                                  not a number, or the direction is not made of numbers
     */
    public FxParams {
        if (!(scale > 0.0f) || !Float.isFinite(scale)) {
            throw new IllegalArgumentException("scale must be above 0, not " + scale);
        }
        if (!(strength >= 0.0f) || !Float.isFinite(strength)) {
            throw new IllegalArgumentException("strength must not be negative, not " + strength);
        }
        if (!(density >= 0.0f) || !Float.isFinite(density)) {
            throw new IllegalArgumentException("density must not be negative, not " + density);
        }
        if (!Float.isFinite(directionX) || !Float.isFinite(directionY) || !Float.isFinite(directionZ)) {
            throw new IllegalArgumentException("the direction must be numbers");
        }
    }

    /** These parameters with another scale. */
    public FxParams withScale(float newScale) {
        return new FxParams(newScale, tint, strength, density, directionX, directionY, directionZ);
    }

    /** These parameters with another tint (0xAARRGGBB). */
    public FxParams withTint(int newTint) {
        return new FxParams(scale, newTint, strength, density, directionX, directionY, directionZ);
    }

    /** These parameters with another strength. */
    public FxParams withStrength(float newStrength) {
        return new FxParams(scale, tint, newStrength, density, directionX, directionY, directionZ);
    }

    /** These parameters with another density. */
    public FxParams withDensity(float newDensity) {
        return new FxParams(scale, tint, strength, newDensity, directionX, directionY, directionZ);
    }

    /**
     * These parameters aimed along a direction (it need not be of unit length; it is normalised, and a zero
     * vector means no direction).
     */
    public FxParams withDirection(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (!(length > 1.0e-6f) || !Float.isFinite(length)) {
            return new FxParams(scale, tint, strength, density, 0.0f, 0.0f, 0.0f);
        }
        return new FxParams(scale, tint, strength, density, x / length, y / length, z / length);
    }

    /** Whether a direction is set. */
    public boolean hasDirection() {
        return directionX != 0.0f || directionY != 0.0f || directionZ != 0.0f;
    }
}
