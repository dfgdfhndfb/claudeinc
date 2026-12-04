package com.example.bubblegun.client.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * One value over time, given by keyframes. Between two keyframes the value follows the easing of the later
 * keyframe; {@link Ease#SPLINE} (the default) draws a smooth curve through the neighbouring keyframes as well.
 *
 * <p>The spline is monotone (Steffen's method): it never overshoots between two keyframes, and it comes to rest
 * at every turning point and at both ends, so a hold or a change of direction looks natural and a clip that
 * starts or stops never jerks. Before the first keyframe the track holds the first value, after the last the
 * last value. Times are in ticks (any unit works as long as callers agree).
 */
public final class Track {

    /** One keyframe: the value at a time and how the curve arrives there. */
    public record Keyframe(float time, float value, Ease ease) {
    }

    private final float[] times;
    private final float[] values;
    private final Ease[] eases;
    /** Spline slope at each keyframe, in value per time unit. */
    private final float[] slopes;

    private Track(List<Keyframe> keyframes) {
        int count = keyframes.size();
        times = new float[count];
        values = new float[count];
        eases = new Ease[count];
        for (int i = 0; i < count; i++) {
            Keyframe keyframe = keyframes.get(i);
            times[i] = keyframe.time();
            values[i] = keyframe.value();
            eases[i] = keyframe.ease();
        }
        slopes = new float[count];
        for (int i = 1; i + 1 < count; i++) {
            slopes[i] = steffenSlope(i);
        }
    }

    /** A new builder. */
    public static Builder builder() {
        return new Builder();
    }

    /** A track that always has the same value. */
    public static Track constant(float value) {
        return builder().key(0.0f, value).build();
    }

    /** The value at a time. */
    public float sample(float time) {
        int last = times.length - 1;
        if (last == 0 || time <= times[0]) {
            return values[0];
        }
        if (time >= times[last]) {
            return values[last];
        }
        int segment = segmentAt(time);
        float start = times[segment];
        float span = times[segment + 1] - start;
        float progress = (time - start) / span;
        Ease ease = eases[segment + 1];
        if (ease == Ease.SPLINE) {
            return hermite(segment, progress, span);
        }
        return values[segment] + (values[segment + 1] - values[segment]) * ease.apply(progress);
    }

    /** Time of the last keyframe. */
    public float length() {
        return times[times.length - 1];
    }

    /** Index of the keyframe starting the segment that contains the time (strictly inside the track). */
    private int segmentAt(float time) {
        int low = 0;
        int high = times.length - 1;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (times[middle] <= time) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private float hermite(int segment, float t, float span) {
        float t2 = t * t;
        float t3 = t2 * t;
        float h00 = 2.0f * t3 - 3.0f * t2 + 1.0f;
        float h10 = t3 - 2.0f * t2 + t;
        float h01 = -2.0f * t3 + 3.0f * t2;
        float h11 = t3 - t2;
        return h00 * values[segment] + h10 * span * slopes[segment]
                + h01 * values[segment + 1] + h11 * span * slopes[segment + 1];
    }

    /** Steffen's monotone slope at an inner keyframe: zero at turning points, never overshooting. */
    private float steffenSlope(int i) {
        float before = times[i] - times[i - 1];
        float after = times[i + 1] - times[i];
        float slopeBefore = (values[i] - values[i - 1]) / before;
        float slopeAfter = (values[i + 1] - values[i]) / after;
        if (slopeBefore * slopeAfter <= 0.0f) {
            return 0.0f;
        }
        float weighted = (slopeBefore * after + slopeAfter * before) / (before + after);
        float limit = Math.min(Math.abs(slopeBefore), Math.min(Math.abs(slopeAfter), 0.5f * Math.abs(weighted)));
        return Math.signum(slopeBefore) * 2.0f * limit;
    }

    /** Collects keyframes in time order. */
    public static final class Builder {

        private final List<Keyframe> keyframes = new ArrayList<>();

        private Builder() {
        }

        /** Adds a keyframe reached along the smooth spline. */
        public Builder key(float time, float value) {
            return key(time, value, Ease.SPLINE);
        }

        /**
         * Adds a keyframe.
         *
         * @param ease how the value travels from the previous keyframe to this one
         * @throws IllegalArgumentException if the time is not after the previous keyframe's, or not finite
         */
        public Builder key(float time, float value, Ease ease) {
            if (!Float.isFinite(time) || !Float.isFinite(value)) {
                throw new IllegalArgumentException("Keyframe time and value must be finite");
            }
            if (!keyframes.isEmpty() && time <= keyframes.get(keyframes.size() - 1).time()) {
                throw new IllegalArgumentException("Keyframe times must increase, got " + time);
            }
            keyframes.add(new Keyframe(time, value, ease));
            return this;
        }

        /**
         * The track.
         *
         * @throws IllegalStateException if no keyframe was added
         */
        public Track build() {
            if (keyframes.isEmpty()) {
                throw new IllegalStateException("A track needs at least one keyframe");
            }
            return new Track(keyframes);
        }
    }
}
