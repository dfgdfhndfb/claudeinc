package com.example.bubblegun.client.anim;

/**
 * Easing curves: how a value moves from one keyframe to the next. Each maps progress 0..1 to 0..1 (the back and
 * elastic curves overshoot on the way).
 *
 * <p>{@link #SPLINE} is special: instead of easing each segment on its own, a {@link Track} draws a smooth
 * curve through the neighbouring keyframes too, so the value never changes speed abruptly at a keyframe. It is
 * the default of tracks and the smoothest choice; the others shape single motions (a snap, a bounce).
 *
 * <p>This package uses no Minecraft classes, so the animation preview tool runs the very same code.
 */
public enum Ease {
    /** Constant speed. */
    LINEAR,
    /** Jumps to the next value at the end of the segment. */
    STEP,
    /** Smooth curve through the neighbouring keyframes (handled by {@link Track}). */
    SPLINE,
    SINE_IN,
    SINE_OUT,
    SINE_IN_OUT,
    QUAD_IN,
    QUAD_OUT,
    QUAD_IN_OUT,
    CUBIC_IN,
    CUBIC_OUT,
    CUBIC_IN_OUT,
    /** Smootherstep: starts and stops with zero speed and zero acceleration. */
    SMOOTH,
    /** Pulls back a little before going. */
    BACK_IN,
    /** Overshoots the target a little, then settles. */
    BACK_OUT,
    /** Springs past the target and wobbles into place. */
    ELASTIC_OUT,
    /** Bounces on the target like a dropped ball. */
    BOUNCE_OUT;

    private static final float BACK_OVERSHOOT = 1.70158f;
    private static final float HALF_PI = (float) (Math.PI / 2.0);
    private static final float ELASTIC_PERIOD = (float) (2.0 * Math.PI / 3.0);
    private static final float BOUNCE_STRENGTH = 7.5625f;
    private static final float BOUNCE_SPAN = 2.75f;

    /**
     * Eased progress.
     *
     * @param progress progress through the segment, clamped to 0..1
     * @return eased progress; 0 at the start and 1 at the end (in between it may leave 0..1)
     */
    public float apply(float progress) {
        float t = Math.max(0.0f, Math.min(1.0f, progress));
        return switch (this) {
            case LINEAR, SPLINE -> t;
            case STEP -> t >= 1.0f ? 1.0f : 0.0f;
            case SINE_IN -> 1.0f - (float) Math.cos(t * HALF_PI);
            case SINE_OUT -> (float) Math.sin(t * HALF_PI);
            case SINE_IN_OUT -> 0.5f - 0.5f * (float) Math.cos(t * Math.PI);
            case QUAD_IN -> t * t;
            case QUAD_OUT -> 1.0f - (1.0f - t) * (1.0f - t);
            case QUAD_IN_OUT -> t < 0.5f ? 2.0f * t * t : 1.0f - 2.0f * (1.0f - t) * (1.0f - t);
            case CUBIC_IN -> t * t * t;
            case CUBIC_OUT -> 1.0f - cube(1.0f - t);
            case CUBIC_IN_OUT -> t < 0.5f ? 4.0f * t * t * t : 1.0f - 4.0f * cube(1.0f - t);
            case SMOOTH -> t * t * t * (t * (t * 6.0f - 15.0f) + 10.0f);
            case BACK_IN -> t * t * ((BACK_OVERSHOOT + 1.0f) * t - BACK_OVERSHOOT);
            case BACK_OUT -> {
                float u = t - 1.0f;
                yield 1.0f + u * u * ((BACK_OVERSHOOT + 1.0f) * u + BACK_OVERSHOOT);
            }
            case ELASTIC_OUT -> t <= 0.0f || t >= 1.0f ? t
                    : (float) (Math.pow(2.0, -10.0 * t) * Math.sin((t * 10.0 - 0.75) * ELASTIC_PERIOD)) + 1.0f;
            case BOUNCE_OUT -> bounce(t);
        };
    }

    private static float cube(float value) {
        return value * value * value;
    }

    private static float bounce(float t) {
        if (t < 1.0f / BOUNCE_SPAN) {
            return BOUNCE_STRENGTH * t * t;
        }
        if (t < 2.0f / BOUNCE_SPAN) {
            float u = t - 1.5f / BOUNCE_SPAN;
            return BOUNCE_STRENGTH * u * u + 0.75f;
        }
        if (t < 2.5f / BOUNCE_SPAN) {
            float u = t - 2.25f / BOUNCE_SPAN;
            return BOUNCE_STRENGTH * u * u + 0.9375f;
        }
        float u = t - 2.625f / BOUNCE_SPAN;
        return BOUNCE_STRENGTH * u * u + 0.984375f;
    }
}
