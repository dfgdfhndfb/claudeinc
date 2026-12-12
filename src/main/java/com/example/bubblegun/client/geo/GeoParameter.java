package com.example.bubblegun.client.geo;

/**
 * The named values code hands to animations in place of Molang: an animation layer's weight, speed or moment can
 * follow any of them ({@link AnimationController.Layer#weightFrom}, {@link AnimationController.Layer#timeFrom}).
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
    FULL_SET,
    /** A ranged weapon's draw (bows) or cocking (crossbows), 0 (slack) to 1 (fully drawn). */
    DRAW,
    /** A ranged weapon's charge, 0 to 1 (full). */
    CHARGE,
    /** How full a ranged weapon's magazine is, 0 (empty) to 1 (full). */
    MAGAZINE,
    /** The index of a ranged weapon's fire mode. */
    MODE,
    /** How far a ranged weapon is raised to the eye, 0 (hip) to 1 (aiming). */
    AIM,
    /** How far a running reload has got, 0 to 1 (0 when not reloading). */
    RELOAD,
    /** A ranged weapon's own gauge (heat, stored energy), 0 to 1. */
    ENERGY
}
