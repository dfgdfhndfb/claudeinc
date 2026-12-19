package com.example.bubblegun.ranger.core;

/**
 * What a ranger projectile did when it stopped or struck something, as the server tells clients
 * ({@code RangerImpactPayload}) so they can play the right part of the projectile's look. Purely a description:
 * damage was dealt (or not) by the server before it was sent.
 */
public enum ImpactKind {
    /** Struck a creature and stopped. */
    ENTITY,
    /** Struck a big creature (a boss, or anything with a large body) and stopped. */
    BOSS,
    /** Struck a block and stopped. */
    BLOCK,
    /** Struck water or lava and stopped. */
    LIQUID,
    /** Passed through a creature and flew on. */
    PIERCE,
    /** Bounced off a block and flew on. */
    RICOCHET,
    /** Broke into smaller projectiles. */
    SPLIT,
    /** Turned into a creature. */
    TRANSFORM,
    /** Burst in an explosion. */
    EXPLODE,
    /** Ran out of time or range in the air. */
    EXPIRE;

    private static final ImpactKind[] VALUES = values();

    /** The kind with this index, or {@link #EXPIRE} for an unknown index. */
    public static ImpactKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : EXPIRE;
    }

    /** Whether the projectile keeps flying after this. */
    public boolean fliesOn() {
        return this == PIERCE || this == RICOCHET;
    }
}
