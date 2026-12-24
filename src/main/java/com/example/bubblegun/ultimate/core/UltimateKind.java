package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The ultimate abilities. Each player has at most one chosen at a time; it is kept with the player and survives
 * death, leaving and restarts. The first two can be chosen from the start; the expansion's four are late-game and
 * sealed until the player breaks their sigil ({@code UltimateSigilItem}), after which they can be chosen like the
 * others.
 */
public enum UltimateKind {

    /** A giant bubble meteor falls on a point and sets off a four-level cascade of ever smaller blasts. */
    BUBBLE_APOCALYPSE("bubble_apocalypse", true, false),
    /** A bubble singularity pulls foes in, collapses and erupts; played without a cutscene. */
    ABYSSAL_SINGULARITY("abyssal_singularity", false, false),
    /** OCEAN GOD — a fragment of ocean held over the area breaks into a giant wave that sweeps it and collapses. */
    OCEAN_GOD("ocean_god", false, true),
    /** GATE OF A THOUSAND BUBBLES — portals open in waves and loose hundreds of bubble weapons in five patterns. */
    THOUSAND_GATE("thousand_gate", false, true),
    /** HEAVEN'S DROP — a sky dome rains waves of water meteors, then gathers itself into one divine meteor. */
    HEAVENS_DROP("heavens_drop", false, true),
    /** HANDS OF THE ABYSS — giant hands of liquid rise under foes, grab, lift, slam and throw, then clutch as one. */
    ABYSS_HANDS("abyss_hands", false, true);

    private static final UltimateKind[] VALUES = values();

    private final String id;
    private final boolean cinematic;
    private final boolean expansion;

    UltimateKind(String id, boolean cinematic, boolean expansion) {
        this.id = id;
        this.cinematic = cinematic;
        this.expansion = expansion;
    }

    /** The name in commands, configs, saved data and resources. */
    public String id() {
        return id;
    }

    /** Whether casting it plays a cutscene for the caster. */
    public boolean cinematic() {
        return cinematic;
    }

    /** Whether it is one of the late-game four, sealed until its sigil is broken. */
    public boolean expansion() {
        return expansion;
    }

    /** This kind's bit in a mask of kinds (as sent to clients). */
    public int bit() {
        return 1 << ordinal();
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
