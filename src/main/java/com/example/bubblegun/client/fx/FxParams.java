package com.example.bubblegun.client.fx;

/**
 * How one playing of an effect differs from the file: bigger, tinted, stronger.
 *
 * @param scale    multiplies sizes, speeds and radii (above 0)
 * @param tint     multiplies particle and flash colours, 0xAARRGGBB (white leaves them as designed)
 * @param strength multiplies distortion, shake, field-of-view and screen pulses (0 turns them off)
 */
public record FxParams(float scale, int tint, float strength) {

    /** As designed. */
    public static final FxParams DEFAULT = new FxParams(1.0f, 0xFFFFFFFF, 1.0f);

    /**
     * @throws IllegalArgumentException if the scale is not a number above 0 or the strength is negative or not a
     *                                  number
     */
    public FxParams {
        if (!(scale > 0.0f) || !Float.isFinite(scale)) {
            throw new IllegalArgumentException("scale must be above 0, not " + scale);
        }
        if (!(strength >= 0.0f) || !Float.isFinite(strength)) {
            throw new IllegalArgumentException("strength must not be negative, not " + strength);
        }
    }

    /** These parameters with another scale. */
    public FxParams withScale(float newScale) {
        return new FxParams(newScale, tint, strength);
    }

    /** These parameters with another tint (0xAARRGGBB). */
    public FxParams withTint(int newTint) {
        return new FxParams(scale, newTint, strength);
    }

    /** These parameters with another strength. */
    public FxParams withStrength(float newStrength) {
        return new FxParams(scale, tint, newStrength);
    }
}
