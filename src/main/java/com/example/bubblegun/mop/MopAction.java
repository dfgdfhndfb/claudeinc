package com.example.bubblegun.mop;

import org.jetbrains.annotations.Nullable;

/**
 * What a player's input asks the mop to do; sent client to server in a {@link MopActionPayload}.
 */
public enum MopAction {
    /** Right button pressed: start charging a thrust. */
    THRUST_START,
    /** Right button released: thrust. */
    THRUST_RELEASE,
    /** Ability key held: start charging a Soap Strike. */
    STRIKE_START,
    /** Ability key released after holding: Soap Strike. */
    STRIKE_RELEASE,
    /** Ability key tapped: Bubble Sweep. */
    SWEEP,
    /** Attack in the air: overhead slam on landing. */
    SLAM,
    /** Attack while charging, or the mop put away: drop the charge. */
    CANCEL;

    /** The action with this index, or {@code null} for an unknown one (from a modified client). */
    @Nullable
    public static MopAction byIndex(int index) {
        MopAction[] values = values();
        return index >= 0 && index < values.length ? values[index] : null;
    }
}
