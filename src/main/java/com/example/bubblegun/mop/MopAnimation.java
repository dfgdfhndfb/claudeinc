package com.example.bubblegun.mop;

import org.jetbrains.annotations.Nullable;

/**
 * Mop animations other clients should play for a player; sent server to client in a
 * {@link MopAnimationPayload}. Animations started by the player's own input are played by their own client at
 * once and only sent to others; ones the server decides (impacts, critical hits) go to everybody.
 */
public enum MopAnimation {
    /** Pulling back for a thrust (held until {@link #THRUST} or {@link #CANCEL}). */
    THRUST_CHARGE(-1),
    /** The thrust itself; power is the charge 0..1. */
    THRUST(10),
    /** Raising the mop overhead in a jump (held until {@link #SLAM_IMPACT}). */
    SLAM_RAISE(-1),
    /** The slam hitting the ground. */
    SLAM_IMPACT(12),
    /** Bubble Sweep spin; power is its length in ticks. */
    SWEEP(-1),
    /** Charging a Soap Strike (held until {@link #STRIKE} or {@link #CANCEL}). */
    STRIKE_CHARGE(-1),
    /** The Soap Strike lunge; power is the charge 0..1. */
    STRIKE(12),
    /** A hit landed: the mop head squashes. Power 1 for a combo finisher. */
    HIT(8),
    /** A critical hit: the mop head flares. */
    CRIT(10),
    /** Charging dropped. */
    CANCEL(6);

    /** Ticks the animation lasts by itself; -1 for ones that last until the next animation. */
    private final int ticks;

    MopAnimation(int ticks) {
        this.ticks = ticks;
    }

    /** Ticks the animation lasts by itself; -1 for ones that last until replaced. */
    public int ticks() {
        return ticks;
    }

    /** The animation with this index, or {@code null} for an unknown one. */
    @Nullable
    public static MopAnimation byIndex(int index) {
        MopAnimation[] values = values();
        return index >= 0 && index < values.length ? values[index] : null;
    }
}
