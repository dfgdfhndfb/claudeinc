package com.example.bubblegun.ranger.core;

/**
 * How the projectiles of one shot leave the weapon (outside {@link RangerFireMode#SPREAD}, which always fans).
 */
public enum ShotPattern {
    /** All along the aim, within the weapon's spread. */
    STRAIGHT,
    /**
     * A volley: the first projectile flies along the aim, the others leave at an angle to either side and bend
     * back to meet it at the aimed point.
     */
    CONVERGE,
    /** Two barrels side by side that fire in turn (the event's variant tells which). */
    TWIN
}
