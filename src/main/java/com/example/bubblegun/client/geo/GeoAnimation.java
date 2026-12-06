package com.example.bubblegun.client.geo;

import java.util.List;

/**
 * One animation: its name, length, what happens at its end, its default weight and what it does to each bone.
 * Immutable and shared.
 *
 * @param name        the animation's name in the file ({@code animation.bubble_hat.idle})
 * @param length      its length, seconds (0 for a still pose)
 * @param loop        what happens at its end
 * @param blendWeight how strongly it applies when nothing else is said (the file's {@code blend_weight}, 1 if
 *                    absent)
 * @param bones       what it does to each bone
 */
public record GeoAnimation(String name, float length, LoopMode loop, float blendWeight, List<BoneAnimation> bones) {

    /**
     * @throws IllegalArgumentException if the length or weight is negative or not finite
     */
    public GeoAnimation {
        if (!Float.isFinite(length) || length < 0.0f || !Float.isFinite(blendWeight) || blendWeight < 0.0f) {
            throw new IllegalArgumentException("an animation's length and weight must be finite and not negative");
        }
        bones = List.copyOf(bones);
    }

    /**
     * Where in the animation it is after playing {@code elapsed} seconds: wrapped round for a loop, held at the end
     * otherwise.
     */
    public float localTime(float elapsed) {
        float time = Float.isFinite(elapsed) ? Math.max(0.0f, elapsed) : 0.0f;
        if (length <= 0.0f) {
            return 0.0f;
        }
        return loop == LoopMode.LOOP ? time % length : Math.min(time, length);
    }

    /** Whether a once-only animation has played to its end after {@code elapsed} seconds. */
    public boolean finished(float elapsed) {
        return loop == LoopMode.ONCE && elapsed >= length;
    }
}
