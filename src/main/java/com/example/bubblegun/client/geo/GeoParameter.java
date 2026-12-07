package com.example.bubblegun.client.geo;

/**
 * The named values code hands to animations in place of Molang: an animation layer's weight or speed can follow
 * any of them ({@link AnimationController.Layer#weightFrom}).
 */
public enum GeoParameter {
    /** How fast the wearer or holder moves, blocks per second. */
    MOVE_SPEED,
    /** The armour set's step (0 for the first set). */
    SET_TIER,
    /** How many minions the summoner has out. */
    MINION_COUNT,
    /** The wearer's age, seconds (for anything that should drift slowly). */
    TIME,
    /** How hurt the wearer is: damage taken just now, fading. */
    DAMAGE,
    /** 1 while the wearer has a whole armour set on, else 0. */
    FULL_SET
}
