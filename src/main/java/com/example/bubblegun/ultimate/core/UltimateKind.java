package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The ultimate abilities a player can choose when they first enter a world. Each player has at most one; it is kept
 * with the player and survives death, leaving and restarts.
 */
public enum UltimateKind {

    /** A giant bubble meteor falls on a point and sets off a four-level cascade of ever smaller blasts. */
    BUBBLE_APOCALYPSE("bubble_apocalypse", true),
    /** A bubble singularity pulls foes in, collapses and erupts; played without a cutscene. */
    ABYSSAL_SINGULARITY("abyssal_singularity", false);

    private static final UltimateKind[] VALUES = values();

    private final String id;
    private final boolean cinematic;

    UltimateKind(String id, boolean cinematic) {
        this.id = id;
        this.cinematic = cinematic;
    }

    /** The name in commands, configs, saved data and resources. */
    public String id() {
        return id;
    }

    /** Whether casting it plays a cutscene for the caster. */
    public boolean cinematic() {
        return cinematic;
    }

    /** The kind with this index, or null. */
    @Nullable
    public static UltimateKind byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /** The kind with this id (case and surrounding spaces ignored), or null. */
    @Nullable
    public static UltimateKind byId(@Nullable String id) {
        if (id == null) {
            return null;
        }
        String wanted = id.trim().toLowerCase(Locale.ROOT);
        for (UltimateKind kind : VALUES) {
            if (kind.id.equals(wanted)) {
                return kind;
            }
        }
        return null;
    }
}
