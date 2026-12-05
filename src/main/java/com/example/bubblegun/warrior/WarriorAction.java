package com.example.bubblegun.warrior;

import org.jetbrains.annotations.Nullable;

/** What a player's input asks a warrior weapon to do; sent client to server in a {@code WarriorActionPayload}. */
public enum WarriorAction {
    /** Left click: the move the client plays (a combo step, an air attack or a counter). */
    ATTACK,
    /** Right button pressed: start charging a heavy attack. */
    CHARGE_START,
    /** Right button released: the charged attack. */
    CHARGE_RELEASE,
    /** Sneak + right button pressed: start blocking. */
    BLOCK_START,
    /** Block released. */
    BLOCK_END,
    /** Ability key: the special ability. */
    SPECIAL,
    /** Weapon put away or attack while charging: drop the charge or block. */
    CANCEL;

    /** The action with this index, or {@code null} for an unknown one. */
    @Nullable
    public static WarriorAction byIndex(int index) {
        WarriorAction[] values = values();
        return index >= 0 && index < values.length ? values[index] : null;
    }
}
