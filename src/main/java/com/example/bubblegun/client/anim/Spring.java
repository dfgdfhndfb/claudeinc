package com.example.bubblegun.client.anim;

/**
 * A damped spring for physical secondary motion (a heavy gun lagging behind the view, a jelly hat wobbling):
 * stepped once per tick towards a target, optionally shoved, and read between ticks by interpolating the last
 * two steps so it moves smoothly at any frame rate.
 *
 * <p>Stiffness pulls towards the target (higher is snappier); damping keeps that share of the speed each tick
 * (lower settles faster, close to 1 keeps swinging).
 */
public final class Spring {

    private final float stiffness;
    private final float damping;
    private float value;
    private float previous;
    private float velocity;

    /**
     * A spring at rest at 0.
     *
     * @throws IllegalArgumentException if stiffness is not positive or damping is not in 0..1
     */
    public Spring(float stiffness, float damping) {
        if (!(stiffness > 0.0f) || !(damping >= 0.0f && damping <= 1.0f)) {
            throw new IllegalArgumentException("Bad spring: stiffness " + stiffness + ", damping " + damping);
        }
        this.stiffness = stiffness;
        this.damping = damping;
    }

    /** Moves one tick towards the target, after adding a shove to the speed. */
    public void step(float target, float push) {
        previous = value;
        velocity = (velocity + (target - value) * stiffness + push) * damping;
        value += velocity;
    }

    /**
     * Adds a shove to the speed without moving time on: the next {@link #step} carries it (a recoil kicked between
     * ticks, say). The same as passing it as {@code push} to that step.
     */
    public void shove(float amount) {
        if (Float.isFinite(amount)) {
            velocity += amount;
        }
    }

    /** Keeps the value within {@code -limit..limit} (the speed is kept, so it can still swing back). */
    public void clamp(float limit) {
        value = Math.max(-limit, Math.min(limit, value));
    }

    /** The value between the last two ticks. */
    public float get(float tickDelta) {
        return previous + (value - previous) * tickDelta;
    }

    /** Puts the spring back to rest at 0. */
    public void reset() {
        value = 0.0f;
        previous = 0.0f;
        velocity = 0.0f;
    }
}
