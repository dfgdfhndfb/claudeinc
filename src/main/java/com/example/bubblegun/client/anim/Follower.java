package com.example.bubblegun.client.anim;

/**
 * A value that follows a target smoothly, like something with weight on a soft spring that never overshoots
 * (a critically damped "smooth damp"). It is updated every frame with the current time, so it is equally smooth
 * at any frame rate; use it where a value would otherwise jump (a cape lifting when its wearer starts running).
 */
public final class Follower {

    /** Frames further apart than this (in ticks, e.g. out of sight) snap to the target instead. */
    private static final float MAX_GAP = 10.0f;

    private final float smoothTicks;
    private float value;
    private float velocity;
    private float lastTime = Float.NaN;

    /**
     * A follower.
     *
     * @param smoothTicks roughly how long it takes to catch up, in ticks; must be positive
     * @throws IllegalArgumentException if the time is not positive
     */
    public Follower(float smoothTicks) {
        if (!(smoothTicks > 0.0f)) {
            throw new IllegalArgumentException("Smoothing time must be positive, got " + smoothTicks);
        }
        this.smoothTicks = smoothTicks;
    }

    /**
     * Moves towards the target and returns the new value.
     *
     * @param time current time in ticks (the owner's age plus the frame's tick delta)
     */
    public float update(float target, float time) {
        float step = time - lastTime;
        if (Float.isNaN(lastTime) || step < 0.0f || step > MAX_GAP) {
            value = target;
            velocity = 0.0f;
            lastTime = time;
            return value;
        }
        if (step == 0.0f) {
            return value;
        }
        float omega = 2.0f / smoothTicks;
        float x = omega * step;
        float decay = 1.0f / (1.0f + x + 0.48f * x * x + 0.235f * x * x * x);
        float change = value - target;
        float temp = (velocity + omega * change) * step;
        velocity = (velocity - omega * temp) * decay;
        value = target + (change + temp) * decay;
        lastTime = time;
        return value;
    }
}
