package com.example.bubblegun.client.geo;

/**
 * A damped spring hung on a bone: the procedural jelly on top of the animations. It leans the bone forward and
 * sideways (pitch and roll) and squashes or stretches it, driven by how what it hangs on moves and turns, and
 * wobbles back to rest.
 *
 * <p>It steps at a fixed rate: once per game tick, split into small sub-steps so a stiff spring stays stable, and
 * the frame shows the state between the last two ticks ({@link #pitch(float)} and the rest take the tick's
 * fraction), so it looks the same at any frame rate and stands still while the game is paused (nothing calls
 * {@link #step}). It cannot blow up: a step that is not a number or not positive does nothing, a long step is cut
 * short, inputs that are not numbers count as 0, and it never leans or stretches further than its preset allows.
 */
public final class SpringBone {

    /** The longest step taken at once, seconds: a lag spike or a long pause is not fed in whole. */
    public static final float MAX_STEP = 0.25f;
    /** The longest sub-step, seconds. */
    private static final float SUB_STEP = 1.0f / 240.0f;
    private static final int MAX_SUB_STEPS = 64;

    private final SpringPreset preset;
    private final Axis pitch = new Axis();
    private final Axis roll = new Axis();
    private final Axis stretch = new Axis();
    private float lastForward;
    private float lastSide;
    private float lastVertical;
    private boolean started;

    /** One spring axis: its value and speed now, and its value at the last step for drawing between steps. */
    private static final class Axis {
        private float value;
        private float velocity;
        private float previous;

        private void reset() {
            value = 0.0f;
            velocity = 0.0f;
            previous = 0.0f;
        }

        private float at(float partial) {
            return previous + (value - previous) * GeoPose.clamp01(partial);
        }
    }

    public SpringBone(SpringPreset preset) {
        this.preset = preset;
    }

    /** The preset it follows. */
    public SpringPreset preset() {
        return preset;
    }

    /** Back to rest, as if newly made (on a teleport or a respawn, say). */
    public void reset() {
        pitch.reset();
        roll.reset();
        stretch.reset();
        started = false;
    }

    /**
     * Moves the spring on by one step.
     *
     * @param seconds  the step's length (a tick: 0.05)
     * @param forward  how fast what it hangs on moves forward, blocks per second
     * @param side     how fast it moves to the right, blocks per second
     * @param vertical how fast it moves up, blocks per second
     * @param yawRate  how fast it turns, radians per second (clockwise seen from above is positive)
     */
    public void step(float seconds, float forward, float side, float vertical, float yawRate) {
        pitch.previous = pitch.value;
        roll.previous = roll.value;
        stretch.previous = stretch.value;
        if (!(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        float dt = Math.min(seconds, MAX_STEP);
        float f = finite(forward);
        float s = finite(side);
        float v = finite(vertical);
        float turn = finite(yawRate);
        if (!started) {
            started = true;
            lastForward = f;
            lastSide = s;
            lastVertical = v;
        }
        float forwardAcceleration = (f - lastForward) / dt;
        float sideAcceleration = (s - lastSide) / dt;
        float verticalAcceleration = (v - lastVertical) / dt;
        lastForward = f;
        lastSide = s;
        lastVertical = v;
        // In the game's model space (y down, facing -z): a negative pitch tips the top back (+z), a positive roll
        // tips it to the left (+x). It lags behind the way it moves and speeds up, swings out of a turn and
        // squashes as it is thrown up.
        integrate(pitch, -f * preset.drag(), -forwardAcceleration * preset.inertia(), preset.maxAngle(), dt);
        integrate(roll, s * preset.drag(), sideAcceleration * preset.inertia() + turn * preset.turn(),
                preset.maxAngle(), dt);
        integrate(stretch, 0.0f, -verticalAcceleration * preset.stretchInertia(), preset.maxStretch(), dt);
    }

    /** Forward lean between the last two steps ({@code partial} 0..1), radians. */
    public float pitch(float partial) {
        return pitch.at(partial);
    }

    /** Sideways lean between the last two steps, radians. */
    public float roll(float partial) {
        return roll.at(partial);
    }

    /** Squash (positive: flatter and wider) or stretch (negative) between the last two steps. */
    public float stretch(float partial) {
        return stretch.at(partial);
    }

    /**
     * Adds the spring to a bone of a pose: the lean as a rotation, the squash as a scale that keeps the volume
     * roughly the same.
     */
    public void applyTo(GeoPose pose, int bone, float partial) {
        float squash = stretch(partial);
        float spread = 1.0f + 0.5f * squash;
        pose.rotate(bone, pitch(partial), 0.0f, roll(partial));
        pose.scale(bone, spread, 1.0f - squash, spread);
    }

    /**
     * Steps one axis towards {@code target} under an extra {@code push} (semi-implicit Euler in sub-steps), then
     * keeps it within {@code limit}, stopping it at the limit rather than bouncing.
     */
    private void integrate(Axis axis, float target, float push, float limit, float dt) {
        int steps = Math.min(MAX_SUB_STEPS, Math.max(1, (int) Math.ceil(dt / SUB_STEP)));
        float h = dt / steps;
        float clampedTarget = Math.max(-limit, Math.min(limit, target));
        for (int index = 0; index < steps; index++) {
            float acceleration = preset.stiffness() * (clampedTarget - axis.value) - preset.damping() * axis.velocity
                    + push;
            axis.velocity += acceleration * h;
            axis.value += axis.velocity * h;
            if (axis.value > limit || axis.value < -limit) {
                axis.value = Math.max(-limit, Math.min(limit, axis.value));
                axis.velocity = 0.0f;
            }
        }
        if (!Float.isFinite(axis.value) || !Float.isFinite(axis.velocity)) {
            axis.reset();
        }
    }

    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0.0f;
    }
}
