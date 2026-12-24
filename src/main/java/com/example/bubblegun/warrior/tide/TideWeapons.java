package com.example.bubblegun.warrior.tide;

/**
 * The tide weapons' server-side setup: the Ocean Pressure component, the per-tick work (later parts of moves,
 * World Tidebreaker, landing waves) and the synergies. The items themselves are registered with the other warrior
 * weapons ({@code WarriorWeapons}); the messages with the warrior messages ({@code WarriorNetworking}).
 */
public final class TideWeapons {

    private TideWeapons() {
    }

    /** Sets everything up. Call once from the common entrypoint, after the warrior combat system. */
    public static void initialize() {
        TideComponents.initialize();
        TideTasks.initialize();
        TideSynergies.initialize();
    }
}
