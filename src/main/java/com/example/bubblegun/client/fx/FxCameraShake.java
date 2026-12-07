package com.example.bubblegun.client.fx;

/**
 * Camera shake: kicks from nearby effects add up to a "trauma" level (0..1) that dies away, and the camera wobbles
 * by smooth noise scaled by its square, so a light kick barely nudges and a big one really rattles.
 */
public final class FxCameraShake {

    /** The furthest the camera turns side to side, degrees, at full trauma. */
    public static final float MAX_YAW = 2.5f;
    /** The furthest it tilts up and down, degrees. */
    public static final float MAX_PITCH = 2.0f;
    /** The furthest it rolls, degrees. */
    public static final float MAX_ROLL = 3.0f;
    /** How fast it wobbles, noise cells per second. */
    public static final float FREQUENCY = 18.0f;

    private final FxImpulses kicks = new FxImpulses(0.0f);
    private float clock;
    private float yaw;
    private float pitch;
    private float roll;

    /**
     * Shakes the camera.
     *
     * @param strength how hard at the source (0..1)
     * @param seconds  how long it takes to die away
     * @param distance how far the camera is from the source, blocks
     * @param radius   how far away it is felt at all, blocks
     */
    public void add(float strength, float seconds, float distance, float radius) {
        kicks.add(Math.max(0.0f, Math.min(1.0f, strength)) * FxImpulses.falloff(distance, radius), seconds);
    }

    /** Moves time on and works out this frame's wobble. A step that is not a number or not above 0 does nothing. */
    public void step(float seconds) {
        if (!(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        kicks.step(seconds);
        clock = (clock + seconds) % 4096.0f;
        float shake = trauma() * trauma();
        float time = clock * FREQUENCY;
        yaw = MAX_YAW * shake * FxNoise.sample(time, 11);
        pitch = MAX_PITCH * shake * FxNoise.sample(time, 12);
        roll = MAX_ROLL * shake * FxNoise.sample(time, 13);
    }

    /** How shaken the camera is now, 0..1. */
    public float trauma() {
        return Math.min(1.0f, Math.max(0.0f, kicks.value()));
    }

    /** This frame's added yaw, degrees. */
    public float yaw() {
        return yaw;
    }

    /** This frame's added pitch, degrees. */
    public float pitch() {
        return pitch;
    }

    /** This frame's added roll, degrees. */
    public float roll() {
        return roll;
    }

    /** Stops all shaking at once (a new world, a respawn). */
    public void clear() {
        kicks.clear();
        yaw = 0.0f;
        pitch = 0.0f;
        roll = 0.0f;
    }
}
