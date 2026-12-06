package com.example.bubblegun.client.geo;

import java.util.Arrays;

/** The current values of the {@link GeoParameter}s for one creature or item; all 0 until set. */
public final class AnimationParameters {

    private final float[] values = new float[GeoParameter.values().length];

    /** Sets a value; a value that is not finite is taken as 0. */
    public AnimationParameters set(GeoParameter parameter, float value) {
        values[parameter.ordinal()] = Float.isFinite(value) ? value : 0.0f;
        return this;
    }

    /** A value. */
    public float get(GeoParameter parameter) {
        return values[parameter.ordinal()];
    }

    /** All back to 0. */
    public void clear() {
        Arrays.fill(values, 0.0f);
    }
}
