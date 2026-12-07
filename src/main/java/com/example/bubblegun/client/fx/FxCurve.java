package com.example.bubblegun.client.fx;

import java.util.Arrays;

/**
 * A number that changes over a particle's or effect's life, {@code t} running from 0 (born) to 1 (gone): keys at
 * times in 0..1, joined by straight lines or by smooth S-curves. Before the first key it holds the first value, after
 * the last the last; keys at the same time make a jump. Immutable; evaluating allocates nothing.
 */
public final class FxCurve {

    /** Always 1. */
    public static final FxCurve ONE = constant(1.0f);
    /** Always 0. */
    public static final FxCurve ZERO = constant(0.0f);

    private final float[] times;
    private final float[] values;
    private final boolean smooth;

    /**
     * @param times  key times in 0..1, in increasing order (equal times allowed)
     * @param values the values at those times
     * @param smooth whether keys are joined by S-curves rather than straight lines
     * @throws IllegalArgumentException if there are no keys, the arrays differ in length, a time is outside 0..1 or
     *                                  out of order, or a value is not finite
     */
    public FxCurve(float[] times, float[] values, boolean smooth) {
        if (times.length == 0 || times.length != values.length) {
            throw new IllegalArgumentException("a curve needs at least one key, each with a time and a value");
        }
        for (int index = 0; index < times.length; index++) {
            if (!(times[index] >= 0.0f && times[index] <= 1.0f)) {
                throw new IllegalArgumentException("key times must be within 0..1, not " + times[index]);
            }
            if (index > 0 && times[index] < times[index - 1]) {
                throw new IllegalArgumentException("key times must not go backwards");
            }
            if (!Float.isFinite(values[index])) {
                throw new IllegalArgumentException("key values must be finite");
            }
        }
        this.times = times.clone();
        this.values = values.clone();
        this.smooth = smooth;
    }

    /** A curve that is always {@code value}. */
    public static FxCurve constant(float value) {
        return new FxCurve(new float[] {0.0f}, new float[] {value}, false);
    }

    /**
     * The value at {@code t} (0..1; outside is clamped, not a number is taken as 0).
     */
    public float at(float t) {
        float time = Float.isNaN(t) ? 0.0f : Math.max(0.0f, Math.min(1.0f, t));
        int last = times.length - 1;
        if (time < times[0]) {
            return values[0];
        }
        if (time >= times[last]) {
            return values[last];
        }
        return between(time);
    }

    /** The value at a time from the first key up to (not including) the last: the last key at or before it on. */
    private float between(float time) {
        int left = 0;
        int right = times.length - 1;
        while (left < right) {
            int middle = (left + right + 1) >>> 1;
            if (times[middle] <= time) {
                left = middle;
            } else {
                right = middle - 1;
            }
        }
        // times[left] <= time < times[left + 1], so the span is never zero.
        float span = times[left + 1] - times[left];
        float alpha = (time - times[left]) / span;
        if (smooth) {
            alpha = alpha * alpha * (3.0f - 2.0f * alpha);
        }
        return values[left] + (values[left + 1] - values[left]) * alpha;
    }

    /** The largest value it ever takes (for culling: how big a particle can get). */
    public float max() {
        float max = values[0];
        for (float value : values) {
            max = Math.max(max, value);
        }
        return max;
    }

    @Override
    public String toString() {
        return "FxCurve" + Arrays.toString(times) + Arrays.toString(values);
    }
}
