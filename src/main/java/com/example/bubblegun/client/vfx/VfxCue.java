package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxQuality;
import org.jetbrains.annotations.Nullable;

/**
 * One moment of a phase: at {@code at} seconds into it, play an effect and/or a sound, optionally again every
 * {@code repeatEvery} seconds, {@code repeatTimes} times in all.
 *
 * @param at          seconds from the start of the phase (0 or more)
 * @param fx          the BubbleFX effect to play ({@code bubblegun:ranger/hit_x}), or null for none
 * @param sound       the sound to play ({@code bubblegun:ranger.x.impact}), or null for none
 * @param volume      the sound's volume
 * @param pitch       the sound's pitch
 * @param scale       the effect's size
 * @param strength    the effect's screen effects (shake, flash, ripple)
 * @param tint        the effect's tint: a palette key, a colour, or white
 * @param follow      what the effect stays with
 * @param repeatEvery seconds between repeats (unused when it plays once)
 * @param repeatTimes how many times it plays in all, 1 or more
 * @param scaleBy     what else sizes it
 * @param minQuality  the lowest quality setting it plays at
 */
public record VfxCue(float at, @Nullable String fx, @Nullable String sound, float volume, float pitch, float scale,
                     float strength, VfxTint tint, Follow follow, float repeatEvery, int repeatTimes,
                     ScaleBy scaleBy, FxQuality minQuality) {

    /** What a cue's effect stays with. */
    public enum Follow {
        /** Where it started. */
        NONE,
        /** The flying projectile (or the point it was at when it ended). */
        PROJECTILE,
        /** The weapon's muzzle or arrow rest. */
        MUZZLE,
        /** The creature struck. */
        TARGET
    }

    /** What sizes a cue beyond its own scale. */
    public enum ScaleBy {
        NONE,
        /** How far the weapon is drawn or charged, 0..1. */
        CHARGE,
        /** The shot's power (a full charge, a special's variant). */
        POWER,
        /** The struck creature's size, kept within bounds so a big target is not hidden. */
        TARGET_SIZE
    }

    /** Clamps what a profile may say into what plays safely. */
    public VfxCue {
        at = finite(at, 0.0f, 0.0f, VfxTimeline.MAX_PHASE_SECONDS);
        volume = finite(volume, 1.0f, 0.0f, 4.0f);
        pitch = finite(pitch, 1.0f, 0.5f, 2.0f);
        scale = finite(scale, 1.0f, 0.0f, 16.0f);
        strength = finite(strength, 1.0f, 0.0f, 4.0f);
        repeatTimes = Math.max(1, Math.min(VfxTimeline.MAX_REPEATS, repeatTimes));
        repeatEvery = repeatTimes > 1 ? finite(repeatEvery, VfxTimeline.MIN_REPEAT, VfxTimeline.MIN_REPEAT,
                VfxTimeline.MAX_PHASE_SECONDS) : 0.0f;
    }

    /** When its {@code occurrence}-th play (from 0) is due, seconds into the phase. */
    public float timeOf(int occurrence) {
        return at + repeatEvery * occurrence;
    }

    /** When its last play is due, seconds into the phase. */
    public float end() {
        return timeOf(repeatTimes - 1);
    }

    /** Whether it plays at this quality setting. */
    public boolean playsAt(FxQuality quality) {
        return quality.ordinal() >= minQuality.ordinal();
    }

    private static float finite(float value, float fallback, float min, float max) {
        float sure = Float.isFinite(value) ? value : fallback;
        return Math.max(min, Math.min(max, sure));
    }
}
