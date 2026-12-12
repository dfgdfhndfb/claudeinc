package com.example.bubblegun.ranger.core;

/**
 * Something a ranger weapon did, shown to every player who can see the shooter (server to client,
 * {@code RangerEventPayload}): animations, sounds, muzzle flashes and recoil are played from these. The shooter
 * plays their own from local prediction and receives only {@link #corrective()} events.
 */
public enum RangerEvent {
    EQUIP, UNEQUIP, FIRE, FIRE_CHARGED, CRITICAL, DRAW_START, CHARGE_FULL, CHARGE_CANCEL, RELOAD_START,
    RELOAD_END, EMPTY, JAM, MODE_SWITCH, AMMO_SWITCH, INSPECT, SPECIAL;

    private static final RangerEvent[] VALUES = values();

    /** The event with this index, or {@code null} for an unknown index. */
    public static RangerEvent byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /**
     * Whether the shooter is told about this event too: things the client cannot predict (a jam, an empty click
     * after the server found no ammo, the end of a reload the server finished).
     */
    public boolean corrective() {
        return this == JAM || this == EMPTY || this == RELOAD_END || this == CRITICAL;
    }
}
