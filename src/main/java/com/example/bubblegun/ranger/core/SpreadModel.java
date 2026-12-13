package com.example.bubblegun.ranger.core;

import java.util.random.RandomGenerator;

/**
 * Where inside its cone a shot goes. The cone's radius is the weapon's spread, tightened by aiming and accuracy and
 * widened by sustained fire (bloom), moving and being in the air. Deterministic for a given random generator, so
 * the client can predict the server's shots when it seeds both alike.
 */
public final class SpreadModel {

    /** Spread multiplier while walking or running. */
    public static final float MOVING_FACTOR = 1.35f;
    /** Spread multiplier while in the air. */
    public static final float AIRBORNE_FACTOR = 1.8f;
    /** No shot ever strays further than this, degrees. */
    public static final float MAX_SPREAD = 30.0f;

    private SpreadModel() {
    }

    /**
     * The radius of the cone a shot lands in, degrees.
     *
     * @param spec     the weapon
     * @param aiming   whether the player aims down the sights or scope
     * @param moving   whether the player moves
     * @param airborne whether the player is off the ground
     * @param bloom    spread added by sustained fire, degrees (see {@link FireController#bloom()})
     * @param accuracy the player's accuracy attribute (divides the spread)
     */
    public static float coneRadius(RangerWeaponSpec spec, boolean aiming, boolean moving, boolean airborne,
                                   float bloom, float accuracy) {
        float base = spec.spread() * (aiming ? spec.aimSpreadFactor() : 1.0f);
        float safeBloom = Float.isFinite(bloom) ? Math.max(0.0f, Math.min(spec.bloomMax(), bloom)) : 0.0f;
        float radius = (base + safeBloom) * (moving ? MOVING_FACTOR : 1.0f) * (airborne ? AIRBORNE_FACTOR : 1.0f);
        float safeAccuracy = Float.isFinite(accuracy) && accuracy > 0.0f ? accuracy : 1.0f;
        return Math.min(MAX_SPREAD, radius / Math.max(0.1f, safeAccuracy));
    }

    /**
     * A random direction inside a cone of {@code radius} degrees, spread evenly over its area.
     *
     * @return {yaw offset, pitch offset}, degrees
     */
    public static float[] sample(float radius, RandomGenerator random) {
        if (!Float.isFinite(radius) || radius <= 0.0f) {
            return new float[] {0.0f, 0.0f};
        }
        double distance = Math.sqrt(random.nextDouble()) * Math.min(radius, MAX_SPREAD);
        double angle = random.nextDouble() * Math.PI * 2.0;
        return new float[] {(float) (Math.cos(angle) * distance), (float) (Math.sin(angle) * distance)};
    }

    /**
     * The yaw offset of projectile {@code index} of {@code count} spread evenly across a fan {@code width} degrees
     * wide, centred on the aim; 0 for a single projectile.
     */
    public static float fanOffset(int index, int count, float width) {
        if (count <= 1 || !Float.isFinite(width)) {
            return 0.0f;
        }
        int clamped = Math.max(0, Math.min(count - 1, index));
        return -width / 2.0f + width * clamped / (count - 1);
    }
}
