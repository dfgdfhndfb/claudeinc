package com.example.bubblegun.entity;

import java.util.Objects;

/**
 * Tunable behaviour of a bubble projectile.
 *
 * @param maxLifetimeTicks the bubble pops by itself after this many ticks
 * @param gravity          downward acceleration per tick (vanilla snowball: 0.03)
 * @param directDamage     damage dealt to the creature the bubble hits directly
 * @param splash           what happens around the bubble when it pops
 */
public record BubbleProfile(
        int maxLifetimeTicks,
        double gravity,
        float directDamage,
        SplashProfile splash) {

    /** The normal bubble of the single and burst modes. */
    public static final BubbleProfile SMALL = new BubbleProfile(40, 0.01, 1.0f, SplashProfile.SMALL);

    /** The slow big bubble that pops into an area splash. */
    public static final BubbleProfile BIG = new BubbleProfile(50, 0.005, 0.0f, SplashProfile.BIG);

    public BubbleProfile {
        if (maxLifetimeTicks <= 0) {
            throw new IllegalArgumentException("maxLifetimeTicks must be positive, got " + maxLifetimeTicks);
        }
        if (directDamage < 0.0f) {
            throw new IllegalArgumentException("directDamage must not be negative, got " + directDamage);
        }
        Objects.requireNonNull(splash, "splash");
    }
}
