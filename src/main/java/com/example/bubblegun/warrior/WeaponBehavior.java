package com.example.bubblegun.warrior;

/**
 * What a warrior weapon's moves do. The combat system decides when a move lands (its impact tick) and takes care
 * of damage bonuses, momentum, mastery and effects levels; a behavior only says whom the move hits and how.
 */
public interface WeaponBehavior {

    /**
     * A move lands.
     *
     * @param hit   the context: the player, the weapon and helpers to hit things
     * @param move  the move
     * @param power the move's power (the charge of a charged attack; 1 otherwise)
     */
    void impact(WarriorCombat.Context hit, WarriorMove move, float power);

    /** Called every tick while the weapon charges (charge 0..1), for building effects. */
    default void chargeTick(WarriorCombat.Context hit, float charge) {
    }
}
