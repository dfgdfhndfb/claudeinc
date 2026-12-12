package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Track;

/**
 * How a weapon is turned over while it is inspected, over the inspection's progress 0..1: brought in towards the
 * middle of the view, turned to show its left side, rolled over to show its right side and the top, then eased
 * back to where it was. The weapon's own {@code inspect} animation works its mechanism meanwhile.
 */
public final class InspectMotion {

    /**
     * The inspection's turn at one moment.
     *
     * @param yaw   turn towards the camera, radians
     * @param pitch tip, radians
     * @param roll  roll over, radians
     * @param reach how far it is brought in, 0..1
     */
    public record Angles(float yaw, float pitch, float roll, float reach) {
    }

    private static final float DEGREES = (float) (Math.PI / 180.0);

    private static final Track YAW = Track.builder().key(0.0f, 0.0f).key(0.18f, 38.0f, Ease.SINE_IN_OUT)
            .key(0.45f, 42.0f).key(0.62f, -18.0f, Ease.SINE_IN_OUT).key(0.82f, -22.0f).key(1.0f, 0.0f,
                    Ease.SINE_IN_OUT).build();
    private static final Track PITCH = Track.builder().key(0.0f, 0.0f).key(0.18f, 8.0f, Ease.SINE_IN_OUT)
            .key(0.5f, 4.0f).key(0.7f, 22.0f, Ease.SINE_IN_OUT).key(0.85f, 18.0f).key(1.0f, 0.0f,
                    Ease.SINE_IN_OUT).build();
    private static final Track ROLL = Track.builder().key(0.0f, 0.0f).key(0.18f, -24.0f, Ease.SINE_IN_OUT)
            .key(0.45f, -28.0f).key(0.62f, 34.0f, Ease.CUBIC_IN_OUT).key(0.82f, 30.0f).key(1.0f, 0.0f,
                    Ease.SINE_IN_OUT).build();
    private static final Track REACH = Track.builder().key(0.0f, 0.0f).key(0.2f, 1.0f, Ease.SINE_OUT)
            .key(0.8f, 1.0f).key(1.0f, 0.0f, Ease.SINE_IN_OUT).build();

    private InspectMotion() {
    }

    /** The turn at {@code progress} (clamped to 0..1; not a number is the start). */
    public static Angles at(float progress) {
        float time = Float.isFinite(progress) ? Math.max(0.0f, Math.min(1.0f, progress)) : 0.0f;
        return new Angles(YAW.sample(time) * DEGREES, PITCH.sample(time) * DEGREES, ROLL.sample(time) * DEGREES,
                REACH.sample(time));
    }
}
