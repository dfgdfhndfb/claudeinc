package com.example.bubblegun.ranger.core;

/**
 * A moment of a special attack the server tells clients about ({@code RangerSpecialPayload}), so they stage it
 * where and when it happens. Which stages an attack uses, and what its position, direction, index and value mean,
 * is written by each stage.
 */
public enum SpecialStage {
    /** The attack begins: position is the muzzle, direction the aim, index the variant or mode, value the seed. */
    BEGIN,
    /** A projectile is let go: position where, direction its velocity (blocks a tick), index which one. */
    LAUNCH,
    /** A projectile struck: position where, index which one, value the struck body's size (0 for none). */
    IMPACT,
    /** A pillar of energy falls: position where it lands, value its radius, index which pillar. */
    PILLAR,
    /** A shock wave: position its centre, value its radius. */
    WAVE,
    /** A core starts drawing things in: position its centre, value its radius. */
    PULL,
    /** A core collapses and throws out what it gathered: position its centre, value its radius. */
    COLLAPSE,
    /** Two cores meet: position where, direction the way the merged shot will go. */
    MERGE,
    /** A portal opens: position its centre, direction the way it faces, index which portal, value its form. */
    PORTAL_OPEN,
    /** The attack ends: clients let go of everything left of it. */
    END;

    private static final SpecialStage[] VALUES = values();

    /** The stage with this index, or null. */
    public static SpecialStage byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }
}
