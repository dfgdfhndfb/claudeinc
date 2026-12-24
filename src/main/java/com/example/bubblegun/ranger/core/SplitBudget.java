package com.example.bubblegun.ranger.core;

/**
 * How many more projectiles one shot may still make (split children, released inner shots, mini bubbles, falling
 * stars) and how deep its splits may go. One budget is shared by every projectile descended from the same shot, so
 * a recursive bubble fired from a splitting weapon can never multiply beyond it. Not thread-safe: it lives on the
 * server thread with its projectiles.
 */
public final class SplitBudget {

    private final int maxGeneration;
    private int remaining;
    private int crittersLeft = RangerLimits.MAX_CRITTERS_PER_SHOT;

    /**
     * @param maxGeneration deepest generation of children (the shot's own projectiles are generation 0), at most
     *                      {@link RangerLimits#MAX_SPLIT_GENERATIONS}
     * @param maxExtra      projectiles it may make in all, at most {@link RangerLimits#MAX_EXTRA_PROJECTILES}
     */
    public SplitBudget(int maxGeneration, int maxExtra) {
        this.maxGeneration = Math.max(0, Math.min(RangerLimits.MAX_SPLIT_GENERATIONS, maxGeneration));
        this.remaining = Math.max(0, Math.min(RangerLimits.MAX_EXTRA_PROJECTILES, maxExtra));
    }

    /** A budget that allows nothing. */
    public static SplitBudget none() {
        return new SplitBudget(0, 0);
    }

    /** A budget fitting what projectiles with these traits may make, within the global limits. */
    public static SplitBudget forTraits(ProjectileTraits traits) {
        return new SplitBudget(traits.splitGenerations(), traits.extraProjectileDemand());
    }

    /**
     * Asks to make {@code wanted} children of generation {@code generation} (1 for the children of the shot's own
     * projectiles). Grants as many as the budget still allows, and takes them from it.
     *
     * @return how many may be made, 0..wanted
     */
    public int grant(int generation, int wanted) {
        if (wanted <= 0 || generation < 1 || generation > maxGeneration) {
            return 0;
        }
        int granted = Math.min(wanted, remaining);
        remaining -= granted;
        return granted;
    }

    /**
     * Asks for {@code wanted} extra projectiles that are not split children (stars, released shots, mini bubbles):
     * they only count against the total.
     *
     * @return how many may be made, 0..wanted
     */
    public int grantExtra(int wanted) {
        if (wanted <= 0) {
            return 0;
        }
        int granted = Math.min(wanted, remaining);
        remaining -= granted;
        return granted;
    }

    /**
     * Asks to make {@code wanted} critters from this shot; at most {@link RangerLimits#MAX_CRITTERS_PER_SHOT} in
     * all, whatever the shot's projectiles add up to.
     *
     * @return how many may be made, 0..wanted
     */
    public int grantCritters(int wanted) {
        if (wanted <= 0) {
            return 0;
        }
        int granted = Math.min(wanted, crittersLeft);
        crittersLeft -= granted;
        return granted;
    }

    /** Critters it may still make. */
    public int crittersLeft() {
        return crittersLeft;
    }

    /** Projectiles it may still make. */
    public int remaining() {
        return remaining;
    }

    /** The deepest generation of children it allows. */
    public int maxGeneration() {
        return maxGeneration;
    }
}
