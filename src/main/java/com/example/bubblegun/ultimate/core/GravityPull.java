package com.example.bubblegun.ultimate.core;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;

/**
 * How a singularity drags things towards itself: harder the nearer they are, with a swirl around it so they spiral
 * in rather than fall straight, heavy bodies less than light ones, and nothing ever flung faster than
 * {@link #MAX_SPEED}. Inside its core things are held, slowed rather than sped up, so they gather round it instead
 * of shooting through. Pure, so the server's pull can be tested.
 */
public final class GravityPull {

    /** The fastest anything is pulled, blocks per tick. */
    public static final double MAX_SPEED = 1.1;
    /** How much of the pull turns into swirl round the singularity's vertical axis. */
    public static final double SWIRL = 0.45;
    /** Inside the core, this share of a body's speed is kept each tick (the rest is soaked up). */
    public static final double CORE_DAMPING = 0.55;

    private GravityPull() {
    }

    /**
     * A body's new velocity after one tick of the pull.
     *
     * @param toCentre from the body to the singularity
     * @param velocity the body's velocity, blocks per tick
     * @param strength the pull at full strength right at the edge of the core, blocks per tick per tick
     * @param radius   how far the pull reaches, blocks
     * @param core     the radius within which bodies are held, blocks
     * @param mass     how heavy the body is (1 for a player-sized body; bigger is pulled less)
     * @return the new velocity (the old one if the body is out of reach)
     */
    public static Point velocity(Point toCentre, Point velocity, double strength, double radius, double core,
                                 double mass) {
        double distance = toCentre.length();
        if (!(distance < radius) || !(strength > 0.0) || !velocity.finite() || !toCentre.finite()) {
            return velocity;
        }
        double heaviness = Math.max(1.0, Double.isFinite(mass) ? mass : 1.0);
        if (distance <= core) {
            Point held = velocity.scale(CORE_DAMPING);
            Point nudge = toCentre.scale(strength * 0.25 / heaviness / Math.max(core, 0.25));
            return clamp(held.add(nudge));
        }
        double falloff = 1.0 - (distance - core) / Math.max(1.0e-6, radius - core);
        double pull = strength * (0.35 + 0.65 * falloff * falloff) / heaviness;
        Point inward = toCentre.scale(1.0 / distance);
        // Swirl: perpendicular to the inward direction, round the vertical axis.
        Point swirl = new Point(-inward.z(), 0.0, inward.x()).normalized(Point.ZERO);
        Point push = inward.scale(pull).add(swirl.scale(pull * SWIRL));
        return clamp(velocity.add(push));
    }

    /**
     * The push an eruption gives a body.
     *
     * @param fromCentre from the eruption to the body
     * @param strength   the push right at the centre, blocks per tick
     * @param radius     how far it reaches, blocks
     * @param lift       how much it also throws upwards, blocks per tick at the centre
     * @return the push to add to the body's velocity; zero out of reach
     */
    public static Point blast(Point fromCentre, double strength, double radius, double lift) {
        double distance = fromCentre.length();
        if (!(distance < radius) || !(strength > 0.0)) {
            return Point.ZERO;
        }
        double falloff = 1.0 - distance / radius;
        Point outward = fromCentre.normalized(new Point(0.0, 1.0, 0.0));
        Point push = outward.scale(strength * (0.4 + 0.6 * falloff));
        return push.add(new Point(0.0, Math.max(0.0, lift) * (0.3 + 0.7 * falloff), 0.0));
    }

    private static Point clamp(Point velocity) {
        double speed = velocity.length();
        return speed > MAX_SPEED ? velocity.scale(MAX_SPEED / speed) : velocity;
    }
}
