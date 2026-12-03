package com.example.bubblegun.entity;

/**
 * Tunable behaviour of a bubble projectile.
 *
 * @param maxLifetimeTicks  the bubble pops by itself after this many ticks
 * @param gravity           downward acceleration per tick (vanilla snowball: 0.03)
 * @param directDamage      damage dealt to the creature the bubble hits directly
 * @param splashRadius      half size, in blocks, of the area soaked when the bubble pops
 * @param splashDamage      damage dealt to every creature in the area
 * @param levitationTicks   levitation duration for the affected creatures
 * @param levitateEveryone  whether everybody in the area levitates (otherwise only the direct target)
 * @param knockback         push away from the pop point, 0 for none
 * @param splashDroplets    number of water droplet particles in the pop
 * @param splashBubbles     number of soap bubble particles in the pop
 */
public record BubbleProfile(
        int maxLifetimeTicks,
        double gravity,
        float directDamage,
        double splashRadius,
        float splashDamage,
        int levitationTicks,
        boolean levitateEveryone,
        double knockback,
        int splashDroplets,
        int splashBubbles) {

    /** The normal bubble of the single and burst modes. */
    public static final BubbleProfile SMALL = new BubbleProfile(
            40, 0.01, 1.0f, 1.6, 0.0f, 20, false, 0.0, 14, 8);

    /** The slow big bubble that pops into an area splash. */
    public static final BubbleProfile BIG = new BubbleProfile(
            50, 0.005, 0.0f, 4.0, 3.0f, 40, true, 0.5, 90, 45);

    public BubbleProfile {
        if (maxLifetimeTicks <= 0) {
            throw new IllegalArgumentException("maxLifetimeTicks must be positive, got " + maxLifetimeTicks);
        }
        if (splashRadius <= 0.0) {
            throw new IllegalArgumentException("splashRadius must be positive, got " + splashRadius);
        }
        if (directDamage < 0.0f || splashDamage < 0.0f) {
            throw new IllegalArgumentException("damage must not be negative");
        }
        if (splashDroplets < 0 || splashBubbles < 0) {
            throw new IllegalArgumentException("particle counts must not be negative");
        }
    }
}
