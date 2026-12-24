package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * How a ranger weapon fires while in a mode. A weapon lists the modes it has ({@link RangerWeaponSpec#modes()}); the
 * player switches between them with {@link RangerAction#CYCLE_MODE}.
 */
public enum RangerFireMode {
    /** One shot per trigger press. */
    SINGLE,
    /** A press fires a burst of {@link RangerWeaponSpec#burstCount()} shots (all at once if their interval is 0). */
    BURST,
    /** Fires for as long as the trigger is held. */
    AUTO,
    /**
     * Holding the trigger draws (bows) or charges; letting go fires, stronger the longer it was held. A full charge
     * adds the weapon's {@link RangerWeaponSpec#fullChargeTraits()}.
     */
    CHARGED,
    /** One press fires a fan of {@link RangerWeaponSpec#spreadCount()} projectiles from one round. */
    SPREAD,
    /** One shot per press, each with the weapon's explosive {@link RangerWeaponSpec#modeTraits(RangerFireMode)}. */
    EXPLOSIVE;

    private static final RangerFireMode[] VALUES = values();

    /** The mode with this index, or {@code null} for an unknown index. */
    public static RangerFireMode byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /** Whether the trigger is held to charge and released to fire. */
    public boolean charges() {
        return this == CHARGED;
    }

    /** The mode's id ({@code single}, {@code burst}...), for translation keys and HUD icons. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
