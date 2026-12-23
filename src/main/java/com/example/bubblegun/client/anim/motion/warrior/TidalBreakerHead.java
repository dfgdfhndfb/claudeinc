package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.warrior.WarriorMove;
import org.jetbrains.annotations.Nullable;

/**
 * What the Tidal Breaker's head does, on top of how the hammer is swung ({@link TidalBreakerMotion}): its detailed
 * model ({@code geo/warrior/tidal_breaker}, made by {@code tools/tide_weapons/hammer.py}) has animations of its own
 * ({@code animation.warrior.tidal_breaker.<name>}): the core's whirlpool and lights, the fish and bubbles inside its water chamber, the
 * breathing water, the pressure gauge. This picks which one a move plays and keeps the shown Ocean Pressure moving
 * smoothly towards the real one. Pure: unit-tested without the game.
 */
public final class TidalBreakerHead {

    /** The detailed model's id path (namespace {@code bubblegun}). */
    public static final String MODEL = "warrior/tidal_breaker";
    /** Its texture path (namespace {@code bubblegun}). */
    public static final String TEXTURE = "textures/entity/warrior/tidal_breaker.png";
    /** The prefix of its animations. */
    public static final String PREFIX = "animation.warrior.tidal_breaker.";
    /** The loop it always plays; the loop it adds while sprinting; the one scrubbed by the charge reached. */
    public static final String IDLE = "idle";
    public static final String SPRINT = "sprint";
    public static final String CHARGE = "charge";
    /** The one scrubbed by Ocean Pressure (0..{@link #MAX_PRESSURE} seconds for 0..5 stacks). */
    public static final String PRESSURE = "pressure";
    /** World Tidebreaker's gesture (the raise, the slam at 2 s and the recovery). */
    public static final String ULTIMATE = "ultimate";
    /** A critical hit's flare. */
    public static final String CRIT = "crit";
    /** How many stacks of Ocean Pressure the gauge shows. */
    public static final int MAX_PRESSURE = 5;
    /** How fast the shown pressure follows the real one, stacks per second (a ring swells in, never pops). */
    public static final float PRESSURE_RATE = 4.0f;

    private TidalBreakerHead() {
    }

    /** An animation's full name. */
    public static String animation(String shortName) {
        return PREFIX + shortName;
    }

    /**
     * The head's animation for a move, or null if the move leaves the head to its idle: the equip, the light swings
     * (combo 1-2, and the third's longer finisher), the heavy overhead (combo 4 and on), the air slam's landing, the
     * charge (scrubbed, see {@link #CHARGE}), the charged slam and Tidal Impact. World Tidebreaker
     * ({@link TidalBreakerMotion#WORLD_POWER}) plays {@link #ULTIMATE} instead of the charge.
     */
    @Nullable
    public static String forMove(WarriorMove move, boolean world) {
        return switch (move) {
            case EQUIP -> "equip";
            case COMBO_1, COMBO_2 -> "swing";
            case COMBO_3 -> "finisher";
            case COMBO_4, COMBO_5 -> "heavy";
            case AIR -> "landing";
            case CHARGE -> world ? ULTIMATE : CHARGE;
            case CHARGED -> "charged";
            case SPECIAL -> "special";
            case CRIT -> CRIT;
            case BLOCK, PARRY, COUNTER, CANCEL, HIT -> null;
        };
    }

    /**
     * The pressure shown after {@code seconds} more, moving from {@code shown} towards {@code target} stacks at
     * {@link #PRESSURE_RATE}; clamped to 0..{@link #MAX_PRESSURE}, and a value that is not a number starts again at
     * the target.
     */
    public static float follow(float shown, int target, float seconds) {
        float goal = Math.max(0, Math.min(MAX_PRESSURE, target));
        if (!Float.isFinite(shown) || !(seconds >= 0.0f)) {
            return goal;
        }
        float step = PRESSURE_RATE * seconds;
        if (Math.abs(goal - shown) <= step) {
            return goal;
        }
        return shown + Math.copySign(step, goal - shown);
    }
}
