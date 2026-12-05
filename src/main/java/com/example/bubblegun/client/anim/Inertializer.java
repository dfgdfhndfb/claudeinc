package com.example.bubblegun.client.anim;

import java.util.Objects;

/**
 * Smooth transitions between animations (inertialization). Every frame the animation code says which state it is
 * in (any key: the playing move, sprinting or not...) and what pose that state wants. While the key stays the same
 * the pose passes through untouched; when it changes, the jump between the last shown pose and the new target is
 * not shown at once but fades out along a quintic curve that also carries over the speed the parts had, so a new
 * move picks up from wherever the old one was, with no pop and no sudden stop. Rotations blend the shorter way
 * round, so a move may end whole turns away from where it began.
 *
 * <p>One instance per animated creature. Times are in ticks and must come from a clock that keeps running
 * (the creature's age plus the frame's tick delta).
 */
public final class Inertializer {

    /** Frames further apart than this (in ticks) do not count for measuring speed. */
    private static final float MAX_SPEED_GAP = 4.0f;
    /** Time running backwards by more than this means a new world or a respawn: start over. */
    private static final float MAX_REWIND = 1.0f;
    /** Not shown for longer than this (in ticks, e.g. out of sight): start over instead of blending from then. */
    private static final float MAX_GAP = 10.0f;
    private static final float EPSILON = 1.0e-5f;

    private final Pose output;
    private final float[] previous;
    private final float[] speed;
    private final float[] startOffset;
    private final float[] startSpeed;
    private Object key;
    private float switchTime;
    private float blendTicks;
    private float previousTime = Float.NaN;

    /** An inertializer for poses of the rig. */
    public Inertializer(Rig rig) {
        this.output = new Pose(rig);
        int slots = output.slots();
        this.previous = new float[slots];
        this.speed = new float[slots];
        this.startOffset = new float[slots];
        this.startSpeed = new float[slots];
    }

    /**
     * The pose to show this frame.
     *
     * @param key        identifies the current animation state; a change starts a transition
     * @param target     the pose the current state wants now
     * @param time       current time in ticks
     * @param blendTicks how long a transition starting now takes
     * @return the smoothed pose; owned by this inertializer and overwritten by the next call
     * @throws IllegalArgumentException if the target belongs to another rig
     */
    public Pose update(Object key, Pose target, float time, float blendTicks) {
        if (target.rig() != output.rig()) {
            throw new IllegalArgumentException("Target pose belongs to another rig");
        }
        boolean fresh = Float.isNaN(previousTime) || time < previousTime - MAX_REWIND
                || time > previousTime + MAX_GAP;
        if (fresh) {
            output.copyFrom(target);
            remember(time, true);
            this.key = key;
            this.blendTicks = 0.0f;
            return output;
        }
        if (!Objects.equals(key, this.key)) {
            this.key = key;
            this.switchTime = time;
            this.blendTicks = Math.max(0.0f, blendTicks);
            boolean recent = time - previousTime <= MAX_SPEED_GAP;
            for (int slot = 0; slot < previous.length; slot++) {
                float offset = previous[slot] - target.slotValue(slot);
                // A turn of a whole number of revolutions looks the same: a spinning move ending several turns
                // on from where its rest pose starts blends by the shorter way, not back through every turn.
                startOffset[slot] = isAngle(slot) ? (float) Math.IEEEremainder(offset, Math.PI * 2.0) : offset;
                startSpeed[slot] = recent ? speed[slot] : 0.0f;
            }
        }
        float elapsed = time - switchTime;
        for (int slot = 0; slot < previous.length; slot++) {
            float offset = decay(startOffset[slot], startSpeed[slot], elapsed, this.blendTicks);
            output.setSlot(slot, target.slotValue(slot) + offset);
        }
        remember(time, false);
        return output;
    }

    /** Whether a pose slot holds a rotation (radians) rather than an offset or a scale. */
    private static boolean isAngle(int slot) {
        int channel = slot % Channel.COUNT;
        return channel == Channel.PITCH.ordinal() || channel == Channel.YAW.ordinal()
                || channel == Channel.ROLL.ordinal();
    }

    /** Forgets the state; the next update shows its target as it is. */
    public void reset() {
        previousTime = Float.NaN;
        key = null;
    }

    /**
     * Stores the shown pose and measures how fast it moves. A second call in the same frame (several render
     * passes) updates the pose but keeps the speed measured between frames.
     */
    private void remember(float time, boolean fresh) {
        float step = fresh ? 0.0f : time - previousTime;
        if (!fresh && step <= EPSILON) {
            for (int slot = 0; slot < previous.length; slot++) {
                previous[slot] = output.slotValue(slot);
            }
            return;
        }
        boolean measured = !fresh && step <= MAX_SPEED_GAP;
        for (int slot = 0; slot < previous.length; slot++) {
            float value = output.slotValue(slot);
            speed[slot] = measured ? (value - previous[slot]) / step : 0.0f;
            previous[slot] = value;
        }
        previousTime = time;
    }

    /**
     * Remaining offset of an inertialized transition: a quintic from {@code offset} (moving at {@code velocity})
     * down to zero at {@code duration} with zero speed and acceleration (Bollo, "Inertialization", GDC 2018).
     * A velocity pointing away from zero is dropped, and the duration is shortened if the start speed would make
     * the curve overshoot.
     */
    static float decay(float offset, float velocity, float elapsed, float duration) {
        if (elapsed >= duration || Math.abs(offset) < EPSILON) {
            return 0.0f;
        }
        float sign = Math.signum(offset);
        float x0 = Math.abs(offset);
        float v0 = Math.min(0.0f, velocity * sign);
        float length = duration;
        if (v0 < 0.0f) {
            length = Math.min(length, -5.0f * x0 / v0);
        }
        if (length <= EPSILON || elapsed >= length) {
            return 0.0f;
        }
        float l2 = length * length;
        float a0 = (-8.0f * v0 * length - 20.0f * x0) / l2;
        float a = -(a0 * l2 + 6.0f * v0 * length + 12.0f * x0) / (2.0f * l2 * l2 * length);
        float b = (3.0f * a0 * l2 + 16.0f * v0 * length + 30.0f * x0) / (2.0f * l2 * l2);
        float c = -(3.0f * a0 * l2 + 12.0f * v0 * length + 20.0f * x0) / (2.0f * l2 * length);
        float t = Math.max(0.0f, elapsed);
        float t2 = t * t;
        float value = a * t2 * t2 * t + b * t2 * t2 + c * t2 * t + 0.5f * a0 * t2 + v0 * t + x0;
        return sign * value;
    }
}
