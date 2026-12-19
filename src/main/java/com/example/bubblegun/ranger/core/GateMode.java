package com.example.bubblegun.ranger.core;

/** How Gate of Bubbles looses its volley. Chosen with sneak + special; kept on the weapon. */
public enum GateMode {
    /** Every portal at the one target, one after another. */
    SINGLE,
    /** Every portal at points spread over the target's area. */
    BARRAGE,
    /** Portals in a spiral, firing round it in turn. */
    SPIRAL,
    /** Portals open high above the target and rain down on it. */
    RAIN,
    /** Every portal opens at once and fires together. */
    JUDGMENT;

    private static final GateMode[] VALUES = values();

    /** The next mode, round to the first. */
    public GateMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    /** The mode with this index, or {@link #SINGLE} for an unknown index. */
    public static GateMode byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : SINGLE;
    }
}
