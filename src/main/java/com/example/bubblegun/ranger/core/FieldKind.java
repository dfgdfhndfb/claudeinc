package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * Lingering areas ranger shots leave behind: zones, clouds, rifts, portals, singularities. Every player may have at
 * most {@link RangerLimits#MAX_FIELDS} at once. The shot that makes a field picks its radius and length; the values
 * here are what a field has when nothing else is said.
 */
public enum FieldKind {
    /** Frost on the ground: slows everything inside. */
    FROST_ZONE(3.0f, 80, 10),
    /** A cloud of soap venom. */
    VENOM_CLOUD(1.5f, 60, 10),
    /** A tear in space: pulls creatures to its middle and cuts them. */
    RIFT(2.5f, 40, 10),
    /** A small portal; a second shot comes out of it at the nearest enemy. */
    PORTAL(0.8f, 20, 8),
    /** Pulls everything round it to its centre, then (for most) bursts in a rainbow blast. */
    SINGULARITY(6.0f, 40, 1),
    /** A mark of stopped time on a creature: when it runs out, part of the hit strikes again. */
    TIME_MARK(0.6f, 40, 40),
    /** A burst of burning bubbles: sets everything around on fire. */
    EMBER_BURST(2.0f, 10, 10),
    /** A giant bubble that waits a second, then gives off four energy pulses, half a second apart. */
    PULSE_BUBBLE(4.0f, 50, 10);

    private static final FieldKind[] VALUES = values();

    private final float radius;
    private final int durationTicks;
    private final int pulseTicks;

    FieldKind(float radius, int durationTicks, int pulseTicks) {
        this.radius = radius;
        this.durationTicks = durationTicks;
        this.pulseTicks = pulseTicks;
    }

    /** The field with this index, or {@code null} for an unknown index. */
    public static FieldKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /** Its usual radius, in blocks. */
    public float radius() {
        return radius;
    }

    /** How long it usually lasts, in ticks. */
    public int durationTicks() {
        return durationTicks;
    }

    /** Ticks between two of its pulses (slowing, damage, a pull step). */
    public int pulseTicks() {
        return pulseTicks;
    }

    /** The field's id ({@code frost_zone}, {@code rift}...), for renderers, effects and translation keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
