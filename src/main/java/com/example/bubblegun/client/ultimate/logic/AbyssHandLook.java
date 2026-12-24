package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandRole;

import java.util.Locale;

/**
 * How an abyss hand of the Hands of the Abyss is drawn from what the server tracks on it
 * ({@code docs/ULTIMATES_EXPANSION.md}, "The abyss hand entity"): which of its model's animations its action
 * ({@link HandAction}) plays and how far into it the hand is, whether it is a left hand (the model is a right one,
 * mirrored for the left roles), and how a new action blends in over the last.
 *
 * <p>The model is {@code geo/ultimate/abyss_hand.geo.json} ({@code tools/ultimate_models/hand.py}): pixels with the
 * ground at its origin, about five blocks tall at scale 1, the palm facing -z, the thumb on +x. Its animations are
 * {@code animation.ultimate.abyss_hand.<action>}; every one-shot holds its last frame until the next action starts.
 * Pure: unit-tested without the game.
 */
public final class AbyssHandLook {

    /** The model's id path (namespace {@code bubblegun}). */
    public static final String MODEL = "ultimate/abyss_hand";
    /** The model's texture path (namespace {@code bubblegun}). */
    public static final String TEXTURE = "textures/entity/ultimate/abyss_hand.png";
    /** The prefix of the model's animations. */
    public static final String ANIMATION_PREFIX = "animation.ultimate.abyss_hand.";
    /** How long a new action takes to take over from the one before it, seconds. */
    public static final float BLEND_SECONDS = 0.15f;
    /** How far the model reaches out of its hitbox when it swings (a slam, a throw), in its heights. */
    public static final float REACH = 0.8f;

    /** One cycle of the idle loop (its sway), seconds. */
    public static final float IDLE_SECONDS = 6.0f;
    /** One cycle of the hold loop (its squeeze), seconds. */
    public static final float HOLD_SECONDS = 1.0f;

    private static final float TICKS_PER_SECOND = 20.0f;

    private AbyssHandLook() {
    }

    /** The name of an action's animation in the model's animation file ({@code ...abyss_hand.clutch_raise}). */
    public static String animation(HandAction action) {
        return ANIMATION_PREFIX + action.name().toLowerCase(Locale.ROOT);
    }

    /**
     * How long an action's animation is, seconds: as long as the server runs the action, or one cycle of a loop
     * ({@link #IDLE_SECONDS}, {@link #HOLD_SECONDS}).
     */
    public static float animationSeconds(HandAction action) {
        if (action.loops()) {
            return action == HandAction.HOLD ? HOLD_SECONDS : IDLE_SECONDS;
        }
        return action.ticks() / TICKS_PER_SECOND;
    }

    /** Whether a hand of this role is a left hand, drawn mirrored (the twin and the crushing left ones). */
    public static boolean mirrored(HandRole role) {
        return role == HandRole.TWIN_LEFT || role == HandRole.CRUSHING_LEFT;
    }

    /**
     * How far into its action a hand is, seconds: {@code age - start + tickDelta} ticks, never below 0 (a start the
     * client has not caught up with yet counts as now).
     *
     * @param age       the entity's age, ticks
     * @param start     its tracked {@code ACTION_START}, ticks
     * @param tickDelta the frame's fraction of the tick, 0..1
     */
    public static float seconds(int age, int start, float tickDelta) {
        float ticks = age - start + (Float.isFinite(tickDelta) ? tickDelta : 0.0f);
        return Math.max(0.0f, ticks) / TICKS_PER_SECOND;
    }

    /**
     * How much of a new action shows over the one before it, {@code seconds} into the new one: 0 at its start, 1 once
     * {@link #BLEND_SECONDS} have passed, easing in and out between.
     */
    public static float blend(float seconds) {
        if (!(seconds > 0.0f)) {
            return 0.0f;
        }
        float share = Math.min(1.0f, seconds / BLEND_SECONDS);
        return share * share * (3.0f - 2.0f * share);
    }
}
