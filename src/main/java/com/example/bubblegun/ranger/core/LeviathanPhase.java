package com.example.bubblegun.ranger.core;

import org.jetbrains.annotations.Nullable;

/**
 * What the Leviathan Tide's sea dragon is doing, synced to clients with the entity ({@code LeviathanEntity#PHASE},
 * as {@link #id()}); its animation runs from the phase's start ({@code LeviathanEntity#PHASE_START}). The phases
 * come in this order; a run cut short (a wall, its range) goes straight on to {@link #JAWS}.
 */
public enum LeviathanPhase {
    /** The bow's core opens and the dragon forms out of it, drifting slowly forward. */
    FORM(0, 16),
    /** It swims along the shooter's aim, steering a little, through every foe in its way. */
    SWIM(1, 44),
    /** It stops, opens its jaws and breathes out a cone of water. */
    JAWS(2, 14),
    /** Its body breaks into huge bubbles that burst one after another, head to tail, leaving foam. */
    BREAK(3, 24);

    private static final LeviathanPhase[] VALUES = values();

    private final int id;
    private final int maxTicks;

    LeviathanPhase(int id, int maxTicks) {
        this.id = id;
        this.maxTicks = maxTicks;
    }

    /** Its number in the entity's tracked data. */
    public int id() {
        return id;
    }

    /** How long it lasts at most, ticks (the forming, the jaws and the break last exactly this long). */
    public int maxTicks() {
        return maxTicks;
    }

    /** The phase with this number, or null. */
    @Nullable
    public static LeviathanPhase byId(int id) {
        for (LeviathanPhase phase : VALUES) {
            if (phase.id == id) {
                return phase;
            }
        }
        return null;
    }

    /** The longest a whole run can last, ticks. */
    public static int longestRun() {
        int total = 0;
        for (LeviathanPhase phase : VALUES) {
            total += phase.maxTicks;
        }
        return total;
    }
}
