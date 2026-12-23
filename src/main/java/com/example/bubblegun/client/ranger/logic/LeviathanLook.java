package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.LeviathanPhase;
import org.jetbrains.annotations.Nullable;

/**
 * How the Leviathan Tide's sea dragon is put together from its models ({@code tools/tide_weapons/leviathan.py}):
 * which animation each part plays in each phase and from when, how the body forms and breaks head to tail, how it
 * tapers and sways. Pure: unit-tested without the game.
 */
public final class LeviathanLook {

    /** The models: the head, a body segment (drawn once per segment) and the tail's end. */
    public static final String HEAD = "leviathan_head";
    public static final String SEGMENT = "leviathan_segment";
    public static final String TAIL = "leviathan_tail";
    /** The head is drawn this much larger than the body's models (it is the dragon's widest part). */
    public static final float HEAD_SCALE = 1.5f;
    /** How far past the last segment the tail's end lies, blocks at size 1. */
    public static final double TAIL_GAP = 0.9;
    /** The thinnest the body gets at the tail, a share of its thickness at the head. */
    public static final float TAIL_TAPER = 0.45f;
    /** How long a body part takes to burst, ticks (its {@code break} animation). */
    public static final float PART_BREAK_TICKS = 12.0f;
    /** How long a part takes to grow in once its turn to form comes, ticks. */
    public static final float GROW_TICKS = 4.0f;
    /** The sway of the body: how far each part turns, radians, how fast, and how far behind each part is. */
    private static final float SWAY = 0.12f;
    private static final float SWAY_RATE = 0.35f;
    private static final float SWAY_LAG = 0.7f;
    /** How far behind the one before it each part's swim is, seconds of its one-second loop. */
    private static final float SWIM_LAG = 0.09f;
    private static final float TICKS_PER_SECOND = 20.0f;

    private LeviathanLook() {
    }

    /**
     * The animation a part plays over its swim in a phase, or null for none: the head forms, opens its jaws and
     * breaks; the body only breaks.
     */
    @Nullable
    public static String action(boolean head, LeviathanPhase phase) {
        if (head) {
            return switch (phase) {
                case FORM -> "form";
                case SWIM -> null;
                case JAWS -> "jaws";
                case BREAK -> "break";
            };
        }
        return phase == LeviathanPhase.BREAK ? "break" : null;
    }

    /**
     * How far into its action a part is, ticks: the phase's time, but in the break each body part waits its turn,
     * head to tail, so the last one bursts as the phase ends. Never below 0.
     *
     * @param order the part's place: 0 the head, then 1.. down the body to {@code count} (the tail)
     * @param count how many body parts there are, the tail included
     */
    public static float actionTicks(LeviathanPhase phase, float phaseTicks, int order, int count) {
        float ticks = Float.isFinite(phaseTicks) ? phaseTicks : 0.0f;
        if (phase == LeviathanPhase.BREAK && order > 0) {
            ticks -= breakDelay(order, count);
        }
        return Math.max(0.0f, ticks);
    }

    /** When body part {@code order} (1..count) starts to burst, ticks into the break. */
    public static float breakDelay(int order, int count) {
        float span = LeviathanPhase.BREAK.maxTicks() - PART_BREAK_TICKS;
        return span * (order - 1) / Math.max(1, count - 1);
    }

    /**
     * How much of body part {@code index} (0 next to the head .. count - 1 the tail) has formed, 0..1: while the
     * dragon forms the parts grow in one after another from the head; afterwards all of it.
     */
    public static float formed(LeviathanPhase phase, float phaseTicks, int index, int count) {
        if (phase != LeviathanPhase.FORM) {
            return 1.0f;
        }
        float span = LeviathanPhase.FORM.maxTicks() - GROW_TICKS;
        float start = span * index / Math.max(1, count);
        float share = (phaseTicks - start) / GROW_TICKS;
        return Float.isFinite(share) ? Math.max(0.0f, Math.min(1.0f, share)) : 0.0f;
    }

    /** How thick body part {@code index} is against the body at the head: thinning to {@link #TAIL_TAPER}. */
    public static float taper(int index, int count) {
        float share = count <= 1 ? 0.0f : Math.max(0.0f, Math.min(1.0f, index / (float) (count - 1)));
        return 1.0f - (1.0f - TAIL_TAPER) * (float) Math.pow(share, 1.3);
    }

    /** Whether body segment {@code index} shows its ring of water (every third, so they read as rings). */
    public static boolean ringed(int index) {
        return index % 3 == 1;
    }

    /** How far body part {@code index} is turned sideways now, radians: a wave running down the body. */
    public static float sway(float ageTicks, int index) {
        return SWAY * (float) Math.sin(ageTicks * SWAY_RATE - index * SWAY_LAG);
    }

    /** Where in its one-second swim loop part {@code order} (0 the head) is, seconds, each a little behind. */
    public static float swimSeconds(float ageTicks, int order) {
        float seconds = ageTicks / TICKS_PER_SECOND - order * SWIM_LAG;
        float wrapped = seconds % 1.0f;
        return wrapped < 0.0f ? wrapped + 1.0f : wrapped;
    }
}
