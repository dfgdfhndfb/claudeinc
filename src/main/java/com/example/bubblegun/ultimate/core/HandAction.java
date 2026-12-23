package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

/**
 * What an abyss hand is doing, as its tracked {@code ACTION} byte (the contract's numbering): its model plays the
 * animation of the same name from the moment the action began. The server moves the hand itself (rising for a lift,
 * dropping for a slam, gathering for the clutch); the animations are the hand's own gestures on top of that.
 */
public enum HandAction {

    /** Bursting out of the ground. */
    EMERGE(0, 12),
    /** Waiting, swaying (loops). */
    IDLE(1, 0),
    /** Reaching for and closing on a target. */
    GRAB(2, 7),
    /** Holding a target in place (loops); crushing hands hold to immobilise and squeeze. */
    HOLD(3, 0),
    /** Lifting a target into the air. */
    LIFT(4, 16),
    /** Slamming a target down into the ground. */
    SLAM(5, 10),
    /** Throwing a target sideways. */
    THROW(6, 12),
    /** Knocking a held target into another one. */
    CLASH(7, 10),
    /** Rising with open fingers before the final clutch. */
    CLUTCH_RAISE(8, 16),
    /** Closing together in the final clutch. */
    CLUTCH_CLOSE(9, 8),
    /** Sinking back into the ground. */
    SINK(10, 20),
    /** Broken: letting go and dissolving. */
    BREAK(11, 16);

    private static final HandAction[] BY_ID = new HandAction[12];

    static {
        for (HandAction action : values()) {
            BY_ID[action.id] = action;
        }
    }

    private final int id;
    private final int ticks;

    HandAction(int id, int ticks) {
        this.id = id;
        this.ticks = ticks;
    }

    /** The tracked byte. */
    public int id() {
        return id;
    }

    /** How long its animation runs, ticks; 0 for the ones that loop. */
    public int ticks() {
        return ticks;
    }

    /** Whether its animation loops until the next action. */
    public boolean loops() {
        return ticks == 0;
    }

    /** The action with this tracked byte, or null. */
    @Nullable
    public static HandAction byId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }
}
