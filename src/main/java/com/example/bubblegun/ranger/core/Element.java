package com.example.bubblegun.ranger.core;

import java.util.Locale;

/**
 * The element a ranger projectile carries: what it does to what it hits (on the server) and its colour (on the
 * client). Synced to clients as the projectile's, field's and critter's element.
 */
public enum Element {
    /** Plain soap. */
    NONE(0xBFEFFF),
    /** Slows what it hits. */
    FROST(0x9FDCFF),
    /** Sets what it hits on fire. */
    EMBER(0xFF7A2E),
    /** Soap venom (the summoner's {@code soap_venom} effect). */
    VENOM(0x7CE05A),
    /** Shock (the summoner's {@code shocked} effect). */
    ELECTRIC(0x8FD8FF),
    /** Purple space-bending energy; tears small rifts. */
    ABYSSAL(0x9A4BE0),
    /** Starlight; finds weak spots (more critical hits). */
    CELESTIAL(0xFFE38A),
    /**
     * Cycles through frost, ember, venom and electric shot by shot ({@link #rainbowCycle(int)}); a projectile never
     * carries it after its shot is planned, only its ammunition shows it.
     */
    RAINBOW(0xFF9FE0);

    private static final Element[] VALUES = values();
    private static final Element[] RAINBOW_ORDER = {FROST, EMBER, VENOM, ELECTRIC};

    private final int color;

    Element(int color) {
        this.color = color;
    }

    /** The element with this index, or {@link #NONE} for an unknown index. */
    public static Element byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : NONE;
    }

    /**
     * The element a rainbow round turns into on shot number {@code shot}: frost, ember, venom, electric, then again.
     * Works for any shot number, negative ones included.
     */
    public static Element rainbowCycle(int shot) {
        return RAINBOW_ORDER[Math.floorMod(shot, RAINBOW_ORDER.length)];
    }

    /** The element's colour, 0xRRGGBB. */
    public int color() {
        return color;
    }

    /** The element's id ({@code frost}, {@code ember}...), for translation keys and effect files. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
