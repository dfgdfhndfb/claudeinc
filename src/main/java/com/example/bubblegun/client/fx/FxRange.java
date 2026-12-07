package com.example.bubblegun.client.fx;

/**
 * A number picked anew for every particle or burst, evenly between {@code min} and {@code max} (equal for a fixed
 * value).
 *
 * @param min the smallest it can be
 * @param max the largest it can be
 */
public record FxRange(float min, float max) {

    /** Always 0. */
    public static final FxRange ZERO = fixed(0.0f);

    /**
     * @throws IllegalArgumentException if a bound is not finite or {@code max < min}
     */
    public FxRange {
        if (!Float.isFinite(min) || !Float.isFinite(max) || max < min) {
            throw new IllegalArgumentException("a range needs finite bounds with min <= max, not " + min + ".." + max);
        }
    }

    /** A range of one value. */
    public static FxRange fixed(float value) {
        return new FxRange(value, value);
    }

    /** The value at {@code fraction} of the way from min to max (0..1, e.g. a random number). */
    public float at(float fraction) {
        return min + (max - min) * Math.max(0.0f, Math.min(1.0f, fraction));
    }
}
