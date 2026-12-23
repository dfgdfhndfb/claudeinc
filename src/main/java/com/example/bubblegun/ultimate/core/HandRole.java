package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

/**
 * Which part an abyss hand plays, as its tracked {@code ROLE} byte (the contract's numbering), with its size and
 * the side of its target it rises on.
 */
public enum HandRole {

    /** Abyssal Grip: one big hand from under the target. */
    GRIP(0, 1.25f, 0),
    /** Twin Grasp: the hand on the target's left. */
    TWIN_LEFT(1, 0.95f, -1),
    /** Twin Grasp: the hand on the target's right. */
    TWIN_RIGHT(2, 0.95f, 1),
    /** Rising Hand: from right below, tossing the target up. */
    RISING(3, 1.05f, 0),
    /** Crushing Hands: the hand closing from the left. */
    CRUSHING_LEFT(4, 1.0f, -1),
    /** Crushing Hands: the hand closing from the right. */
    CRUSHING_RIGHT(5, 1.0f, 1),
    /** Abyssal Cage: one of the hands ringing the area. */
    CAGE(6, 1.1f, 0);

    private static final HandRole[] BY_ID = new HandRole[7];

    static {
        for (HandRole role : values()) {
            BY_ID[role.id] = role;
        }
    }

    private final int id;
    private final float scale;
    private final int side;

    HandRole(int id, float scale, int side) {
        this.id = id;
        this.scale = scale;
        this.side = side;
    }

    /** The tracked byte. */
    public int id() {
        return id;
    }

    /** The hand's size (1.0 is about 5 blocks tall). */
    public float scale() {
        return scale;
    }

    /** The side of its target it rises on: −1 left, 1 right, 0 right under it (or, for the cage, on the ring). */
    public int side() {
        return side;
    }

    /** The role with this tracked byte, or null. */
    @Nullable
    public static HandRole byId(int id) {
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }
}
