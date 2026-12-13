package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * The sight a ranger weapon is aimed through. {@link #NONE} and {@link #IRON} only move the weapon to the eye; the
 * others are full scopes with their own reticle texture, {@code textures/gui/ranger/scope_<id>.png}.
 */
public enum ScopeType {
    /** No sight: bows and crossbows are brought up to the eye. */
    NONE(false),
    /** Iron sights of pistols and rifles. */
    IRON(false),
    /** A simple cross (Pearlshot). */
    SIMPLE(true),
    /** Faceted crystal lens (Frostbite Sniper). */
    CRYSTAL(true),
    /** A living, organic eye (Venom Longshot). */
    ORGANIC(true),
    /** Energy rings with a charge gauge (Bubble Rail). */
    ENERGY(true),
    /** Two linked lenses (Portal Piercer). */
    DUAL(true),
    /** A star map (Celestial Longbow Rifle). */
    STELLAR(true),
    /** Dark void glass (Abyssal Executioner). */
    ABYSS(true),
    /** A dragon's eye (Draconic Obliterator). */
    DRACONIC(true),
    /** Clock hands and time rings (Timebreaker). */
    CLOCKWORK(true),
    /** A swirling singularity with a charge ring (Bubble Singularity Cannon). */
    SINGULARITY(true);

    private final boolean scoped;

    ScopeType(boolean scoped) {
        this.scoped = scoped;
    }

    /** Whether aiming looks through a scope (darkened screen and a reticle) rather than over sights. */
    public boolean scoped() {
        return scoped;
    }

    /** The sight's id ({@code simple}, {@code crystal}...), the suffix of its reticle texture. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
