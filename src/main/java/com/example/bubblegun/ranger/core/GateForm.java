package com.example.bubblegun.ranger.core;

/**
 * What one portal of Gate of Bubbles looses: each form has its own look, speed, drop, share of the volley's damage
 * and burst, so a volley reads as an arsenal rather than one projectile many times.
 *
 * @see GateFormation
 */
public enum GateForm {
    /** A fast, straight foam arrow. */
    ARROW(ProjectileVisual.ARROW, 2.6, 0.0, 0.5f, 0.0f),
    /** A heavy spear that flies in a slight arc and pierces. */
    SPEAR(ProjectileVisual.HARPOON, 2.0, 0.02, 0.7f, 0.0f),
    /** A blade of light: the fastest, thin and straight. */
    BLADE(ProjectileVisual.RAIL_BUBBLE, 3.2, 0.0, 0.45f, 0.0f),
    /** A bubble rocket: slower, bursting where it lands. */
    ROCKET(ProjectileVisual.FOAM_GLOB, 1.5, 0.0, 0.35f, 2.2f);

    private static final GateForm[] VALUES = values();

    private final ProjectileVisual visual;
    private final double speed;
    private final double gravity;
    private final float damageShare;
    private final float burstRadius;

    GateForm(ProjectileVisual visual, double speed, double gravity, float damageShare, float burstRadius) {
        this.visual = visual;
        this.speed = speed;
        this.gravity = gravity;
        this.damageShare = damageShare;
        this.burstRadius = burstRadius;
    }

    /** How it looks. */
    public ProjectileVisual visual() {
        return visual;
    }

    /** Blocks a tick. */
    public double speed() {
        return speed;
    }

    /** Blocks a tick squared it drops. */
    public double gravity() {
        return gravity;
    }

    /** Its damage against the weapon's fully charged shot. */
    public float damageShare() {
        return damageShare;
    }

    /** Radius of the burst where it lands, blocks (0 for none). */
    public float burstRadius() {
        return burstRadius;
    }

    /** The form with this index, or {@link #ARROW} for an unknown index. */
    public static GateForm byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : ARROW;
    }

    /** How many forms there are. */
    public static int count() {
        return VALUES.length;
    }
}
