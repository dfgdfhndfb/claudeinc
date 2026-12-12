package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * How rare a ranger weapon is: its colour in names and icon frames, how much it glows, and where it sits in the
 * progression. Rarity never replaces mechanics: two weapons of one rarity always play differently.
 */
public enum RangerRarity {
    COMMON(0xFFD8D8D8, 0.0f, 1),
    UNCOMMON(0xFF6FE07A, 0.1f, 1),
    RARE(0xFF4FA8FF, 0.25f, 2),
    EPIC(0xFFB46CFF, 0.45f, 3),
    LEGENDARY(0xFFFFB13B, 0.65f, 4),
    MYTHIC(0xFFFF4F7A, 0.85f, 5),
    SUPREME(0xFFFFFFFF, 1.0f, 5);

    private final int color;
    private final float glow;
    private final int stage;

    RangerRarity(int color, float glow, int stage) {
        this.color = color;
        this.glow = glow;
        this.stage = stage;
    }

    /** The rarity's colour, 0xAARRGGBB (Supreme is drawn as a moving rainbow; this is its base). */
    public int color() {
        return color;
    }

    /** How strongly items of this rarity glow, 0..1 (icon frame shine, held-weapon emissive boost). */
    public float glow() {
        return glow;
    }

    /** The earliest progression stage (1..5, as for the summoner and warrior classes) it belongs to. */
    public int stage() {
        return stage;
    }

    /** The rarity's id ({@code common}, {@code supreme}...), for translation keys and textures. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
