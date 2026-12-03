package com.example.bubblegun.entity;

/**
 * Strength and size of the soapy splash that follows a pop or an explosion.
 *
 * @param radius           half size, in blocks, of the area that gets soaked
 * @param damage           damage dealt to every creature in the area
 * @param levitationTicks  levitation duration; 0 means no levitation
 * @param levitateEveryone whether everybody in the area levitates (otherwise only the direct target)
 * @param knockback        push away from the centre, 0 for none
 * @param droplets         number of water droplet particles
 * @param bubbles          number of soap bubble particles
 * @param puddleRadius     rough radius, in blocks, of the lumpy soap puddle left on the ground; 0 leaves none
 * @param blobs            number of soap blobs thrown out in all directions, each leaving its own splotch
 */
public record SplashProfile(
        double radius,
        float damage,
        int levitationTicks,
        boolean levitateEveryone,
        double knockback,
        int droplets,
        int bubbles,
        double puddleRadius,
        int blobs) {

    /** The pop of a normal bubble. */
    public static final SplashProfile SMALL = new SplashProfile(1.6, 0.0f, 20, false, 0.0, 14, 8, 0.0, 0);

    /** The pop of the big bubble. */
    public static final SplashProfile BIG = new SplashProfile(4.0, 3.0f, 40, true, 0.5, 90, 45, 1.8, 8);

    /** The explosion of the soap grenade: wide, damaging, no levitation. */
    public static final SplashProfile GRENADE = new SplashProfile(5.0, 4.0f, 0, false, 0.6, 150, 60, 2.4, 14);

    public SplashProfile {
        if (radius <= 0.0) {
            throw new IllegalArgumentException("radius must be positive, got " + radius);
        }
        if (damage < 0.0f || knockback < 0.0) {
            throw new IllegalArgumentException("damage and knockback must not be negative");
        }
        if (levitationTicks < 0) {
            throw new IllegalArgumentException("levitationTicks must not be negative, got " + levitationTicks);
        }
        if (droplets < 0 || bubbles < 0 || blobs < 0) {
            throw new IllegalArgumentException("particle counts must not be negative");
        }
        if (puddleRadius < 0.0) {
            throw new IllegalArgumentException("puddleRadius must not be negative, got " + puddleRadius);
        }
    }
}
