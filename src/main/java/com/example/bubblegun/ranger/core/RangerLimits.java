package com.example.bubblegun.ranger.core;

/**
 * Limits every ranger weapon obeys, so that no combination of weapon and ammunition can flood a server: how many
 * critters and fields a player may have, how often one projectile may strike one target, how far splitting goes,
 * and how many messages a client may send.
 */
public final class RangerLimits {

    /** Critters (bees, hounds, jellyfish, worms, mimics, hydra heads, beasts, arsenal copies) alive per player. */
    public static final int MAX_CRITTERS = 24;
    /** Fields (zones, clouds, rifts, portals, singularities, time marks, bursts) alive per player. */
    public static final int MAX_FIELDS = 6;
    /** One projectile, field or critter strikes the same target again no sooner than this, ticks. */
    public static final int REHIT_TICKS = 10;
    /** Extra projectiles (splits, released shots, mini bubbles, stars) one shot may make in total. */
    public static final int MAX_EXTRA_PROJECTILES = 32;
    /** Deepest generation of split children. */
    public static final int MAX_SPLIT_GENERATIONS = 3;
    /** Projectiles one shot may fire at once (fans, barrages, volleys). */
    public static final int MAX_PROJECTILES_PER_SHOT = 12;
    /** The longest a projectile flies before it pops, ticks. */
    public static final int MAX_PROJECTILE_LIFETIME = 200;
    /** Damage multiplier of a critical hit. */
    public static final float CRIT_MULTIPLIER = 1.75f;
    /** Messages a client may send in one tick; more are ignored. */
    public static final int MAX_ACTIONS_PER_TICK = 6;
    /** Messages a client may send in one second; more are ignored. */
    public static final int MAX_ACTIONS_PER_SECOND = 40;

    private RangerLimits() {
    }
}
