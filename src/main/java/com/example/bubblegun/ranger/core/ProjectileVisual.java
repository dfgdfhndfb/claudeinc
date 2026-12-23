package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * The shape a ranger projectile is drawn as. Synced to clients with the projectile ({@code RangerProjectileEntity});
 * its colour comes from its element and its ammunition, its size from its scale.
 */
public enum ProjectileVisual {
    /** A foam arrow. */
    ARROW,
    /** A crossbow bolt. */
    BOLT,
    /** A small, fast foam bolt (repeaters). */
    FOAM_BOLT,
    /** A soap bubble round. */
    BUBBLE,
    /** A tiny bubble (barrages, splits, the bubbles of arsenal copies). */
    MINI_BUBBLE,
    /** A huge wobbling bubble (the Sovereign Handcannon's charged shot). */
    GIANT_BUBBLE,
    /** A dense pearl round. */
    PEARL,
    /** A harpoon on an energy line. */
    HARPOON,
    /** A dragon-shaped bolt of energy with a fiery trail. */
    DRAGON_BOLT,
    /** A rail bubble: a long streak of light. */
    RAIL_BUBBLE,
    /** A star (starfall and celestial shots). */
    STAR,
    /** A dark orb with rainbow rings that becomes a singularity. */
    SINGULARITY_ORB,
    /** A glob of unstable foam. */
    FOAM_GLOB,
    /** The Divine Tidebreaker's spear of compressed water and soap, wrapped in a rotating current. */
    TIDEBREAKER_SPEAR,
    /** Gate of a Thousand Bubbles: a long dense bubble, very fast, piercing, with a narrow blue trail. */
    BUBBLE_LANCE,
    /** Gate of a Thousand Bubbles: a large rainbow sphere, middling speed, a heavy burst ringed with colours. */
    PRISMATIC_ORB,
    /** Gate of a Thousand Bubbles: a dark blue bubble that draws foes in and opens a small whirlpool where it hits. */
    ABYSSAL_SPHERE,
    /** Gate of a Thousand Bubbles: a dense ball of foam that breaks into many small bubbles and leaves puddles. */
    FOAM_BOMB,
    /** Gate of a Thousand Bubbles: a bubble that steers itself after a foe, leaving a rainbow trail. */
    HOMING_BUBBLE,
    /** Gate of a Thousand Bubbles: a bubble that splits in flight into several, each on its own path. */
    CLUSTER_BUBBLE,
    /** Divine Tidebreaker, up to 40 % draw: an elongated water arrow in a bubble sheath, a thin rainbow trail. */
    TIDE_ARROW,
    /** Divine Tidebreaker, 40–80 % draw: a rainbow-shelled arrow that bursts in a small blast of bubbles. */
    PRISMATIC_TIDE,
    /** Divine Tidebreaker, 80–99 % draw: a dense dark-blue arrow, fast and piercing, with a narrow energy trail. */
    ABYSSAL_PIERCE;

    private static final ProjectileVisual[] VALUES = values();

    /** The visual with this index, or {@link #BUBBLE} for an unknown index. */
    public static ProjectileVisual byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : BUBBLE;
    }

    /** How a basic round of a family looks. */
    public static ProjectileVisual of(AmmoFamily family) {
        return switch (family) {
            case ARROW -> ARROW;
            case BOLT -> BOLT;
            case BUBBLE -> BUBBLE;
            case PEARL -> PEARL;
        };
    }

    /** The visual's id ({@code arrow}, {@code dragon_bolt}...), for models under {@code geo/ranger/projectile/}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
