package com.example.bubblegun.ranger.core;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The Divine Tidebreaker's draw, shared by the server and the clients: five stages by how far the bow is drawn
 * (the draw grows with the time held, at the shooter's draw speed, over the spec's charge ticks), the arrow each
 * draw looses, and what happens when the bow is held drawn too long.
 *
 * <ul>
 *   <li>0–20 % {@link Stage#CONDENSATION}: water condenses on the string.</li>
 *   <li>20–40 % {@link Stage#BUBBLE_FORMATION}: a bubble sheath forms round the arrow.</li>
 *   <li>40–60 % {@link Stage#TIDAL_COMPRESSION}: the water is pressed into the arrow.</li>
 *   <li>60–80 % {@link Stage#ABYSSAL_PRESSURE}: the core darkens under the pressure of the deep.</li>
 *   <li>80–100 % {@link Stage#DIVINE_AWAKENING}: the core opens; at 100 % the spear is ready.</li>
 * </ul>
 *
 * <p>The draw never grows past full. Held at full for more than {@link #OVERHOLD_TICKS}, the overcharged core
 * spills: the draw falls back to {@link #SPILL_POWER} (Abyssal Pressure) and stays there until the arrow is loosed
 * or the draw is let go. The weapon controller reports every stage change as {@link RangerEvent#CHARGE_STAGE}
 * (variant = stage index); a change to a lower stage is the spill.
 */
public final class TideChargeStages {

    /** How many stages the draw has. */
    public static final int STAGES = 5;
    /** A bow held at full draw for longer than this spills its charge, ticks. */
    public static final int OVERHOLD_TICKS = 60;
    /** The draw a spilled charge falls back to (and is held at until release). */
    public static final float SPILL_POWER = 0.7f;
    /** From this draw on, the arrow is a Prismatic Tide. */
    public static final float PRISMATIC_FROM = 0.4f;
    /** From this draw on (below full), the arrow is an Abyssal Pierce. */
    public static final float ABYSSAL_FROM = 0.8f;

    private TideChargeStages() {
    }

    /** A stage of the draw. */
    public enum Stage {
        CONDENSATION,
        BUBBLE_FORMATION,
        TIDAL_COMPRESSION,
        ABYSSAL_PRESSURE,
        DIVINE_AWAKENING;

        private static final Stage[] VALUES = values();

        /** The draw this stage starts at. */
        public float from() {
            return ordinal() / (float) STAGES;
        }

        /** The stage with this index, or null. */
        @Nullable
        public static Stage byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : null;
        }

        /** Its id in effect and sound names ({@code tidal_compression}). */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** The arrow a release looses. */
    public enum Arrow {
        /** Up to 40 %: a straight water arrow. */
        TIDE_ARROW(ProjectileVisual.TIDE_ARROW),
        /** 40–80 %: a rainbow-shelled arrow with a small burst. */
        PRISMATIC_TIDE(ProjectileVisual.PRISMATIC_TIDE),
        /** 80–99 %: a fast, dense, piercing arrow. */
        ABYSSAL_PIERCE(ProjectileVisual.ABYSSAL_PIERCE),
        /** 100 %: the Tidebreaker Spear and its Oceanic Cataclysm. */
        TIDEBREAKER_SPEAR(ProjectileVisual.TIDEBREAKER_SPEAR);

        private final ProjectileVisual visual;

        Arrow(ProjectileVisual visual) {
            this.visual = visual;
        }

        /** What it looks like. */
        public ProjectileVisual visual() {
            return visual;
        }

        /** The arrow drawn as {@code visual}, or null for a look that is none of them. */
        @Nullable
        public static Arrow byVisual(ProjectileVisual visual) {
            for (Arrow arrow : values()) {
                if (arrow.visual == visual) {
                    return arrow;
                }
            }
            return null;
        }
    }

    /**
     * The index of the stage of a draw split into {@code stages} equal stages: 0 for an empty draw, {@code stages}
     * − 1 for a full one; 0 for a weapon without stages or a draw that is not a number.
     */
    public static int stageIndex(float power, int stages) {
        if (stages <= 0 || !Float.isFinite(power)) {
            return 0;
        }
        float clamped = Math.max(0.0f, Math.min(1.0f, power));
        return Math.min(stages - 1, (int) Math.floor(clamped * stages + 1.0e-4f));
    }

    /** The stage of a draw 0..1. */
    public static Stage stageOf(float power) {
        return Stage.VALUES[stageIndex(power, STAGES)];
    }

    /** How far through its stage a draw is, 0..1 (1 at full draw). */
    public static float progressInStage(float power) {
        if (!Float.isFinite(power)) {
            return 0.0f;
        }
        float clamped = Math.max(0.0f, Math.min(1.0f, power));
        if (clamped >= 1.0f) {
            return 1.0f;
        }
        float scaled = clamped * STAGES;
        return Math.max(0.0f, Math.min(1.0f, scaled - stageIndex(clamped, STAGES)));
    }

    /** The arrow a release at this draw looses. */
    public static Arrow arrowOf(float power) {
        if (!Float.isFinite(power) || power < PRISMATIC_FROM) {
            return Arrow.TIDE_ARROW;
        }
        if (power >= RangerWeaponSpec.FULL_CHARGE) {
            return Arrow.TIDEBREAKER_SPEAR;
        }
        return power >= ABYSSAL_FROM ? Arrow.ABYSSAL_PIERCE : Arrow.PRISMATIC_TIDE;
    }

    /**
     * Whether a full draw held this long has spilled.
     *
     * @param fullHeldTicks ticks the draw has been held at full
     */
    public static boolean spilled(int fullHeldTicks) {
        return fullHeldTicks > OVERHOLD_TICKS;
    }
}
