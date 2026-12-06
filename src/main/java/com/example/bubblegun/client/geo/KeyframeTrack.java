package com.example.bubblegun.client.geo;

import java.util.Comparator;
import java.util.List;

/**
 * The keyframes of one channel of one bone, in time order, and the value they give at any moment. Sampling finds
 * the keyframes either side by binary search and allocates nothing.
 *
 * <p>Before the first keyframe the value is its {@code pre}; after the last, its {@code post}; a single keyframe
 * is a constant (its {@code pre} before it, its {@code post} from it on). Between two keyframes the left one's
 * interpolation decides, except that either being Catmull-Rom makes the stretch a curve (as Blockbench plays it).
 * Keyframes at the same time are a jump: the later one's {@code post} holds from that moment.
 */
public final class KeyframeTrack {

    private final Keyframe[] keyframes;

    /**
     * @param keyframes at least one keyframe, in any order
     * @throws IllegalArgumentException if there are none
     */
    public KeyframeTrack(List<Keyframe> keyframes) {
        if (keyframes.isEmpty()) {
            throw new IllegalArgumentException("a track needs at least one keyframe");
        }
        this.keyframes = keyframes.stream().sorted(Comparator.comparingDouble(Keyframe::time))
                .toArray(Keyframe[]::new);
    }

    /** When the last keyframe is, seconds. */
    public float lastTime() {
        return keyframes[keyframes.length - 1].time();
    }

    /** How many keyframes there are. */
    public int size() {
        return keyframes.length;
    }

    /**
     * Writes the value at {@code time} (seconds) into {@code out}'s first three places.
     *
     * @param time a time in seconds; a time that is not a number is taken as 0
     */
    public void sample(float time, float[] out) {
        float at = Float.isNaN(time) ? 0.0f : time;
        Keyframe first = keyframes[0];
        if (at < first.time()) {
            copy(first, true, out);
            return;
        }
        int left = lastAtOrBefore(at);
        if (left == keyframes.length - 1) {
            copy(keyframes[left], false, out);
            return;
        }
        Keyframe from = keyframes[left];
        Keyframe to = keyframes[left + 1];
        // lastAtOrBefore guarantees to.time() > at >= from.time(), so the span is never zero.
        float span = to.time() - from.time();
        float alpha = (at - from.time()) / span;
        if (from.interpolation() == Interpolation.STEP) {
            copy(from, false, out);
        } else if (from.interpolation() == Interpolation.CATMULLROM || to.interpolation() == Interpolation.CATMULLROM) {
            Keyframe before = keyframes[Math.max(0, left - 1)];
            Keyframe after = keyframes[Math.min(keyframes.length - 1, left + 2)];
            for (int axis = 0; axis < 3; axis++) {
                out[axis] = catmullRom(left == 0 ? from.post(axis) : before.post(axis), from.post(axis),
                        to.pre(axis), left + 2 >= keyframes.length ? to.pre(axis) : after.pre(axis), alpha);
            }
        } else {
            for (int axis = 0; axis < 3; axis++) {
                out[axis] = from.post(axis) + (to.pre(axis) - from.post(axis)) * alpha;
            }
        }
    }

    /** The index of the last keyframe at or before {@code time} (the first is known to be at or before it). */
    private int lastAtOrBefore(float time) {
        int low = 0;
        int high = keyframes.length - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (keyframes[middle].time() <= time) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    /** The uniform Catmull-Rom curve from {@code p1} to {@code p2} at {@code t} (0..1). */
    static float catmullRom(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5f * (2.0f * p1 + (p2 - p0) * t + (2.0f * p0 - 5.0f * p1 + 4.0f * p2 - p3) * t2
                + (3.0f * p1 - p0 - 3.0f * p2 + p3) * t3);
    }

    /** Writes a keyframe's value arriving at it ({@code pre}) or leaving it into {@code out}. */
    private static void copy(Keyframe keyframe, boolean pre, float[] out) {
        for (int axis = 0; axis < 3; axis++) {
            out[axis] = pre ? keyframe.pre(axis) : keyframe.post(axis);
        }
    }
}
