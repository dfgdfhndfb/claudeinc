package com.example.bubblegun.ranger.core;

/**
 * The five kinds of ranger weapon. Each has its own handling: how it is fired, how it is loaded, how it kicks and
 * which ammunition families it takes.
 */
public enum WeaponCategory {
    /** Drawn and loosed; the longer the draw, the stronger the arrow. Springy recoil. */
    BOW,
    /** Cocked and loaded bolt by bolt (or from a feeder), then fired; mechanical, heavy single shots. */
    CROSSBOW,
    /** Compact, fast, short reloads; sharp, quick recoil. */
    PISTOL,
    /** Automatic and assault rifles: steady fire, magazines, rhythmic recoil, switchable fire modes. */
    RIFLE,
    /** Heavy single shots through a scope, often charged; strong, slow recoil. */
    SNIPER;

    /** The category's id as used in file names and translation keys ({@code bow}, {@code crossbow}...). */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
