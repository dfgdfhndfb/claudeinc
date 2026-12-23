package com.example.bubblegun.ultimate.core;

/**
 * How hard a push moves a body by its size and its knockback resistance: a player-sized body takes the whole push,
 * a ravager or an iron golem far less, and full knockback resistance none at all. The mass is worked out from the
 * body's box (width × width × height against a player's), since the game has no masses of its own.
 */
public final class MassKnockback {

    /** A player's box, blocks cubed (0.6 × 0.6 × 1.8): mass 1. */
    public static final double REFERENCE_VOLUME = 0.6 * 0.6 * 1.8;
    /** The heaviest a body counts as. */
    public static final double MAX_MASS = 64.0;

    private MassKnockback() {
    }

    /**
     * A body's mass from its box: its volume against a player's, from 1 (a player or anything smaller) to
     * {@link #MAX_MASS}.
     *
     * @param width  the box's width, blocks
     * @param height the box's height, blocks
     */
    public static double mass(double width, double height) {
        if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0.0 || height <= 0.0) {
            return 1.0;
        }
        double volume = width * width * height;
        return Math.max(1.0, Math.min(MAX_MASS, volume / REFERENCE_VOLUME));
    }

    /**
     * The share of a push a body takes, 0 to 1: less the heavier it is (by the square root of its mass, so a body
     * four times as heavy moves half as far) and less by its knockback resistance (1 resists it all).
     */
    public static double share(double mass, double resistance) {
        double heaviness = Double.isFinite(mass) ? Math.max(1.0, mass) : 1.0;
        double resisted = Double.isFinite(resistance) ? Math.max(0.0, Math.min(1.0, resistance)) : 0.0;
        return (1.0 - resisted) / Math.sqrt(heaviness);
    }

    /**
     * The push a body takes, blocks per tick.
     *
     * @param base       the push on a player-sized body without resistance, blocks per tick
     * @param mass       the body's mass ({@link #mass})
     * @param resistance its knockback resistance, 0 to 1
     */
    public static double push(double base, double mass, double resistance) {
        if (!Double.isFinite(base) || base <= 0.0) {
            return 0.0;
        }
        return base * share(mass, resistance);
    }
}
