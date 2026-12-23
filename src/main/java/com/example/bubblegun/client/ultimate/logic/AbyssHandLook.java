package com.example.bubblegun.client.ultimate.logic;

/**
 * How an abyss hand of the Hands of the Abyss is drawn from what the server tracks on it
 * ({@code docs/ULTIMATES_EXPANSION.md}, "The abyss hand entity"): which of its model's animations its action plays and
 * how far into it the hand is, whether it is a left hand (the model is a right one, mirrored for the left roles),
 * and how a new action blends in over the last.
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

    private static final float TICKS_PER_SECOND = 20.0f;
    /** The roles whose hands are left hands: the twin left (1) and the crushing left (4). */
    private static final int TWIN_LEFT = 1;
    private static final int CRUSHING_LEFT = 4;

    private AbyssHandLook() {
    }

    /** The hand's actions, in the order of the entity's {@code ACTION} values, with their animations. */
    public enum Action {
        /** Rising wrist-first out of the ground. */
        EMERGE("emerge", 0.6f, false),
        /** Swaying, its fingers flexing (a loop). */
        IDLE("idle", 6.0f, true),
        /** Reaching for its target and closing on it. */
        GRAB("grab", 0.35f, false),
        /** Squeezing what it holds (a loop). */
        HOLD("hold", 1.0f, true),
        /** Lifting what it holds up out of reach. */
        LIFT("lift", 0.8f, false),
        /** Hammering it into the ground. */
        SLAM("slam", 0.5f, false),
        /** Hurling it away. */
        THROW("throw", 0.6f, false),
        /** Striking forwards into its twin. */
        CLASH("clash", 0.5f, false),
        /** Rising over the clutch with its fingers hooked. */
        CLUTCH_RAISE("clutch_raise", 0.8f, false),
        /** Snapping shut on the clutch. */
        CLUTCH_CLOSE("clutch_close", 0.4f, false),
        /** Sinking back into the ground. */
        SINK("sink", 1.0f, false),
        /** Coming apart into water when it is broken. */
        BREAK("break", 0.8f, false);

        private static final Action[] VALUES = values();

        private final String name;
        private final float seconds;
        private final boolean loops;

        Action(String name, float seconds, boolean loops) {
            this.name = name;
            this.seconds = seconds;
            this.loops = loops;
        }

        /** The animation's short name ({@code emerge}, {@code idle}...). */
        public String shortName() {
            return name;
        }

        /** The animation's full name in the model's animation file. */
        public String animation() {
            return ANIMATION_PREFIX + name;
        }

        /** The animation's length, seconds (one cycle for a loop). */
        public float seconds() {
            return seconds;
        }

        /** Whether it loops (otherwise it holds its last frame). */
        public boolean loops() {
            return loops;
        }

        /** The action of a tracked {@code ACTION} value; an unknown value is taken as {@link #IDLE}. */
        public static Action of(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
        }
    }

    /** Whether the hand of a tracked {@code ROLE} is a left hand, drawn mirrored. */
    public static boolean mirrored(int role) {
        return role == TWIN_LEFT || role == CRUSHING_LEFT;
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
