package com.example.bubblegun.ranger.core;

/**
 * Draconic Assault's energy gauge: hits fill it; once full, the special attack spends it on a few seconds of
 * empowered fire (more damage, burning rounds) while the gauge drains.
 */
public final class DraconicEnergy {

    /** Gauge gained per hit, 0..1. */
    public static final float PER_HIT = 0.04f;
    /** How long empowered fire lasts, ticks. */
    public static final int BOOST_TICKS = 120;
    /** Damage multiplier of empowered shots. */
    public static final float BOOST_DAMAGE = 1.5f;

    private float energy;
    private int boostLeft;

    /** A hit landed: the gauge fills (not while empowered). */
    public void hit() {
        if (boostLeft == 0) {
            energy = Math.min(1.0f, energy + PER_HIT);
        }
    }

    /** Whether the gauge is full and empowered fire can start. */
    public boolean ready() {
        return boostLeft == 0 && energy >= 1.0f;
    }

    /**
     * Starts empowered fire if the gauge is full.
     *
     * @return whether it started
     */
    public boolean activate() {
        if (!ready()) {
            return false;
        }
        boostLeft = BOOST_TICKS;
        return true;
    }

    /** One tick passes: empowered fire runs down and drains the gauge with it. */
    public void tick() {
        if (boostLeft > 0) {
            boostLeft--;
            energy = boostLeft / (float) BOOST_TICKS;
        }
    }

    /** Whether fire is empowered right now. */
    public boolean boosted() {
        return boostLeft > 0;
    }

    /** The gauge 0..1 (for the HUD). */
    public float gauge() {
        return energy;
    }

    /** Empties the gauge and ends empowered fire (the weapon was put away). */
    public void reset() {
        energy = 0.0f;
        boostLeft = 0;
    }
}
