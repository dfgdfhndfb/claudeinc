package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxQuality;

/**
 * How much of the projectile effects a quality setting can afford, and the measurements that show what they cost.
 * Quality changes the <i>cost</i>, never whether an effect reads: at every setting a projectile keeps its model,
 * shells and the core and sheath of its trail, and its key cues play; lower settings drop secondary particles,
 * afterimages, far detail and long histories.
 */
public final class PerformanceManager {

    /** Who an effect is for: when the budget is full, a higher priority pushes out a lower one. */
    public enum Priority {
        /** Someone else's shot far away. */
        FAR,
        /** Someone else's shot nearby. */
        NEARBY,
        /** The player's own shot. */
        OWN,
        /** A special attack: always shown. */
        SPECIAL
    }

    /** How much detail an effect is drawn with at its distance. */
    public enum Detail {
        /** Everything the quality setting allows. */
        FULL,
        /** No afterimages or bands; shorter trail. */
        REDUCED,
        /** Model, shells and the trail's core only. */
        MINIMAL
    }

    /**
     * A quality setting's limits.
     *
     * @param timelines       phases playing at once
     * @param trails          trails drawn at once
     * @param trailPoints     points kept per trail (its smoothness)
     * @param fullRange       blocks within which effects are drawn in full
     * @param reducedRange    blocks within which they are drawn reduced (minimal beyond)
     * @param afterimages     whether afterimages are drawn at all
     */
    public record Budget(int timelines, int trails, int trailPoints, float fullRange, float reducedRange,
                         boolean afterimages) {
    }

    /** Frames averaged for the frame time. */
    private static final int FRAMES = 120;

    private Budget budget;
    private final long[] frameNanos = new long[FRAMES];
    private int frameCount;
    private int frameIndex;
    private long refused;
    private long evicted;

    /** A manager for a quality setting. */
    public PerformanceManager(FxQuality quality) {
        this.budget = budget(quality);
    }

    /** The limits of a quality setting. */
    public static Budget budget(FxQuality quality) {
        return switch (quality) {
            case LOW -> new Budget(64, 24, 24, 16.0f, 32.0f, false);
            case MEDIUM -> new Budget(128, 48, 40, 24.0f, 48.0f, true);
            case HIGH -> new Budget(192, 96, 64, 40.0f, 64.0f, true);
            case ULTRA -> new Budget(320, 160, 96, 64.0f, 96.0f, true);
        };
    }

    /** Switches to another quality setting. */
    public void setQuality(FxQuality quality) {
        this.budget = budget(quality);
    }

    /** The current limits. */
    public Budget budget() {
        return budget;
    }

    /**
     * Whether a new effect may start with {@code active} already running against a limit of {@code limit}: always
     * under the limit; at it, only if something of lower priority can make room ({@code lowest} is the lowest
     * priority running), which the caller then stops.
     */
    public Admission admit(Priority priority, int active, int limit, Priority lowest) {
        if (active < limit) {
            return Admission.START;
        }
        if (priority.ordinal() > lowest.ordinal() || priority == Priority.SPECIAL) {
            evicted++;
            return Admission.EVICT_LOWEST;
        }
        refused++;
        return Admission.REFUSE;
    }

    /** What to do with a new effect. */
    public enum Admission {
        /** Start it. */
        START,
        /** Stop the lowest-priority running effect, then start it. */
        EVICT_LOWEST,
        /** Do not start it. */
        REFUSE
    }

    /** How much detail an effect gets at this distance (blocks); its own player's and specials always get full. */
    public Detail detail(float distance, Priority priority) {
        if (priority == Priority.OWN || priority == Priority.SPECIAL) {
            return Detail.FULL;
        }
        if (!Float.isFinite(distance) || distance > budget.reducedRange()) {
            return Detail.MINIMAL;
        }
        return distance <= budget.fullRange() ? Detail.FULL : Detail.REDUCED;
    }

    /** Records how long a frame of projectile effects took. */
    public void recordFrame(long nanos) {
        frameNanos[frameIndex] = Math.max(0L, nanos);
        frameIndex = (frameIndex + 1) % FRAMES;
        frameCount = Math.min(FRAMES, frameCount + 1);
    }

    /** The average time of the recent frames, milliseconds (0 before any). */
    public double averageMillis() {
        if (frameCount == 0) {
            return 0.0;
        }
        long sum = 0L;
        for (int index = 0; index < frameCount; index++) {
            sum += frameNanos[index];
        }
        return sum / (double) frameCount / 1.0e6;
    }

    /** The longest of the recent frames, milliseconds (0 before any). */
    public double worstMillis() {
        long worst = 0L;
        for (int index = 0; index < frameCount; index++) {
            worst = Math.max(worst, frameNanos[index]);
        }
        return worst / 1.0e6;
    }

    /** Effects not started because the budget was full. */
    public long refused() {
        return refused;
    }

    /** Effects stopped early to make room for more important ones. */
    public long evicted() {
        return evicted;
    }
}
