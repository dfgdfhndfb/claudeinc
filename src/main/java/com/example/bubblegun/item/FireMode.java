package com.example.bubblegun.item;

import com.example.bubblegun.BubbleGunMod;

/**
 * Firing modes of the bubble gun. The order here is the order of switching (sneak + right click).
 */
public enum FireMode {
    /** One bubble per click. */
    SINGLE("single"),
    /** Three bubbles in a quick series. */
    BURST("burst"),
    /** One slow big bubble that pops into an area splash. */
    BIG_BUBBLE("big_bubble");

    private final String id;

    FireMode(String id) {
        this.id = id;
    }

    /** Translation key of the human readable mode name. */
    public String getTranslationKey() {
        return "mode." + BubbleGunMod.MOD_ID + "." + id;
    }

    /** The mode that follows this one, wrapping around after the last. */
    public FireMode next() {
        FireMode[] modes = values();
        return modes[(ordinal() + 1) % modes.length];
    }

    /**
     * Converts a stored index to a mode. Any integer is accepted, so a corrupted or
     * outdated stored value can never crash the game.
     */
    public static FireMode fromIndex(int index) {
        FireMode[] modes = values();
        return modes[Math.floorMod(index, modes.length)];
    }
}
