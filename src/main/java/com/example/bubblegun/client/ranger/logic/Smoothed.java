package com.example.bubblegun.client.ranger.logic;

/**
 * A 0..1 amount that moves towards a target at a set pace, one step per tick, and is read between ticks: how far a
 * weapon is raised to the eye, carried for sprinting, how far a scope's vignette has closed. Read eased
 * (smoothstep), so it starts and stops softly.
 */
public final class Smoothed {

    private float value;
    private float previous;

    /**
     * Moves one tick towards {@code target} (clamped to 0..1).
     *
     * @param ticks how many ticks the whole way from 0 to 1 takes (at least 1)
     */
    public void step(float target, int ticks) {
        float goal = Float.isFinite(target) ? Math.max(0.0f, Math.min(1.0f, target)) : 0.0f;
        float pace = 1.0f / Math.max(1, ticks);
        previous = value;
        if (value < goal) {
            value = Math.min(goal, value + pace);
        } else {
            value = Math.max(goal, value - pace);
        }
    }

    /** The amount between the last two ticks, linear. */
    public float linear(float tickDelta) {
        float delta = Float.isFinite(tickDelta) ? Math.max(0.0f, Math.min(1.0f, tickDelta)) : 1.0f;
        return previous + (value - previous) * delta;
    }

    /** The amount between the last two ticks, eased. */
    public float eased(float tickDelta) {
        float amount = linear(tickDelta);
        return amount * amount * (3.0f - 2.0f * amount);
    }

    /** The amount at the last tick. */
    public float current() {
        return value;
    }

    /** Straight to {@code amount} (clamped to 0..1), with no movement between ticks. */
    public void set(float amount) {
        value = Float.isFinite(amount) ? Math.max(0.0f, Math.min(1.0f, amount)) : 0.0f;
        previous = value;
    }
}
