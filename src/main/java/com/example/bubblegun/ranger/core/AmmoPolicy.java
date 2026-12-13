package com.example.bubblegun.ranger.core;

/**
 * Which ammunition a weapon accepts.
 */
public enum AmmoPolicy {
    /** Only the basic rounds of its family. */
    BASE,
    /** Its basic rounds and every special bubble charge compatible with its category. */
    ANY,
    /**
     * The weapon makes its own projectile (a harpoon, a bubble beast) and spends basic rounds of its family on it;
     * special charges are never used.
     */
    INNATE;

    /** Whether special bubble charges can be loaded. */
    public boolean acceptsSpecial() {
        return this == ANY;
    }
}
