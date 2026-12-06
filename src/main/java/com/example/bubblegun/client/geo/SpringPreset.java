package com.example.bubblegun.client.geo;

/**
 * How a {@link SpringBone} behaves. Units: angles in radians, speeds in blocks per second, time in seconds.
 *
 * @param stiffness      how hard it is pulled back to rest (1/s²): higher wobbles faster
 * @param damping        how quickly the wobble dies (1/s): low keeps it wobbling
 * @param drag           how far it leans back per block/s of speed, radians (a steady lean while moving)
 * @param inertia        how hard a change of speed throws it, rad/s² per block/s²
 * @param turn           how far turning throws it sideways, rad/s² per rad/s of turn
 * @param maxAngle       the most it ever leans, radians
 * @param stretchInertia how hard a change of vertical speed squashes or stretches it, per block/s²
 * @param maxStretch     the most it ever squashes or stretches (0.3 = 30%)
 */
public record SpringPreset(float stiffness, float damping, float drag, float inertia, float turn, float maxAngle,
                           float stretchInertia, float maxStretch) {

    /** A soap bubble: soft and springy, it leans and wobbles a good few times and stretches a little. */
    public static final SpringPreset BUBBLE = new SpringPreset(110.0f, 5.5f, 0.04f, 0.47f, 2.5f, 0.6f, 0.19f, 0.3f);
    /** Liquid in a tank: heavy and slow, it sloshes far and takes long to settle; it hardly stretches. */
    public static final SpringPreset LIQUID = new SpringPreset(30.0f, 1.6f, 0.05f, 0.34f, 1.0f, 0.5f, 0.05f, 0.08f);
    /** A small inclusion: a quick, small shiver that dies at once. */
    public static final SpringPreset INCLUSION = new SpringPreset(600.0f, 24.0f, 0.0f, 0.18f, 2.0f, 0.06f, 0.1f,
            0.05f);

    /**
     * @throws IllegalArgumentException if a value is negative or not finite, or the stiffness is 0
     */
    public SpringPreset {
        float[] values = {stiffness, damping, drag, inertia, turn, maxAngle, stretchInertia, maxStretch};
        for (float value : values) {
            if (!Float.isFinite(value) || value < 0.0f) {
                throw new IllegalArgumentException("spring settings must be finite and not negative");
            }
        }
        if (stiffness == 0.0f) {
            throw new IllegalArgumentException("a spring needs some stiffness");
        }
    }
}
