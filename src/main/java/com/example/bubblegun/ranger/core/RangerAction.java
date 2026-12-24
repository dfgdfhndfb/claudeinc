package com.example.bubblegun.ranger.core;

/**
 * What the local player asks of their ranger weapon (client to server, {@code RangerInputPayload}). The server
 * decides everything: it fires on its own clock while the trigger is held, so a lost or repeated message never
 * spawns extra projectiles.
 */
public enum RangerAction {
    /** Fire pressed (left mouse): fire, start a burst or automatic fire, or start drawing / charging. */
    TRIGGER_PRESS,
    /** Fire released: loose a drawn bow, release a charged shot, stop automatic fire. */
    TRIGGER_RELEASE,
    /** Aim pressed (right mouse): aim down sights / scope; tighter spread. */
    AIM_START,
    /** Aim released. */
    AIM_END,
    /** Reload (or cock and load a crossbow). */
    RELOAD,
    /** Next fire mode. */
    CYCLE_MODE,
    /** Next compatible ammunition in the inventory. */
    CYCLE_AMMO,
    /** Inspect the weapon (purely visual; shown to other players). */
    INSPECT,
    /** The weapon's special attack. */
    SPECIAL;

    private static final RangerAction[] VALUES = values();

    /** The action with this index, or {@code null} for an unknown index. */
    public static RangerAction byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }
}
