package com.example.bubblegun.warrior;

import org.jetbrains.annotations.Nullable;

/**
 * The moves of a warrior weapon. Which ones a weapon has, how long they last and when they land is up to its
 * {@link WarriorWeaponSpec}; what they do is up to its {@link WeaponBehavior}. Moves are shown on every client
 * as animations (see {@code WarriorAnimationPayload}).
 */
public enum WarriorMove {
    /** Drawing the weapon. */
    EQUIP,
    /** The steps of the weapon's combo, in order. */
    COMBO_1,
    COMBO_2,
    COMBO_3,
    COMBO_4,
    COMBO_5,
    /** An attack in the air. */
    AIR,
    /** Charging a heavy attack (held until {@link #CHARGED} or {@link #CANCEL}); power is unused. */
    CHARGE,
    /** The charged attack; power is the charge 0..1. */
    CHARGED,
    /** The weapon's special ability. */
    SPECIAL,
    /** Blocking (held until released). */
    BLOCK,
    /** A perfectly timed block turned the blow aside. */
    PARRY,
    /** The quick strike right after a parry. */
    COUNTER,
    /** A charge or block let go without an attack. */
    CANCEL,
    /** A hit landed: a small kick of the weapon (a flash, it does not interrupt a move). */
    HIT,
    /** A critical hit: a bigger kick and a flare (a flash). */
    CRIT;

    private static final WarriorMove[] COMBO = {COMBO_1, COMBO_2, COMBO_3, COMBO_4, COMBO_5};

    /** Whether the move lasts until replaced instead of for a set time. */
    public boolean held() {
        return this == CHARGE || this == BLOCK;
    }

    /** Whether the move is a flash, played on top of the current move. */
    public boolean flash() {
        return this == HIT || this == CRIT;
    }

    /** Whether the move is one of the combo steps. */
    public boolean combo() {
        return comboIndex() >= 0;
    }

    /** Index of the combo step (0 for {@link #COMBO_1}), or -1 for other moves. */
    public int comboIndex() {
        for (int i = 0; i < COMBO.length; i++) {
            if (COMBO[i] == this) {
                return i;
            }
        }
        return -1;
    }

    /** The combo step with this index (0-based). */
    public static WarriorMove comboStep(int index) {
        if (index < 0 || index >= COMBO.length) {
            throw new IllegalArgumentException("no combo step " + index);
        }
        return COMBO[index];
    }

    /** The move with this index, or {@code null} for an unknown one (from a modified client). */
    @Nullable
    public static WarriorMove byIndex(int index) {
        WarriorMove[] values = values();
        return index >= 0 && index < values.length ? values[index] : null;
    }
}
