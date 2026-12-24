package com.example.bubblegun.client.fx.render;

/**
 * Keeps glowing effects from washing out the view: a flash at the player's own muzzle, a portal at their shoulder
 * or a blast they stand in would otherwise cover the screen in added light. Pure maths, so it is tested on its own.
 *
 * <p>Two rules. Anything closer to the camera than {@link #NEAR_DISTANCE} shrinks and fades towards it. A
 * sprite that covers more of the view than {@link #MAX_COVER} keeps its size but loses opacity with the square of
 * how much too big it is, so the light it adds to the screen stays about what an effect of the largest allowed size
 * adds.
 */
public final class ScreenGuard {

    /** Closer to the camera than this (blocks), effects shrink and fade towards it. */
    public static final float NEAR_DISTANCE = 2.5f;
    /** The least of its size and opacity an effect keeps right at the camera. */
    public static final float NEAR_KEEP = 0.15f;
    /**
     * The largest half-size over distance a sprite may have at full opacity: about a third of the half height of the
     * screen at the default field of view. Bigger ones keep their size but not their full opacity.
     */
    public static final float MAX_COVER = 0.25f;
    /** The least opacity a sprite keeps however much of the view it covers. */
    public static final float COVER_KEEP = 0.04f;

    private ScreenGuard() {
    }

    /**
     * How much of its size and opacity an effect keeps at a distance from the camera.
     *
     * @param distance distance from the camera, blocks
     * @return a factor in {@code [NEAR_KEEP, 1]}
     */
    public static float near(float distance) {
        if (!(distance > 0.0f)) {
            return NEAR_KEEP;
        }
        return Math.max(NEAR_KEEP, Math.min(1.0f, distance / NEAR_DISTANCE));
    }

    /**
     * How much of its opacity a sprite keeps for how much of the view it covers.
     *
     * @param half     half its size, blocks
     * @param distance distance from the camera, blocks
     * @return a factor in {@code [COVER_KEEP, 1]}
     */
    public static float cover(float half, float distance) {
        if (!(half > 0.0f)) {
            return 1.0f;
        }
        if (!(distance > 0.0f)) {
            return COVER_KEEP;
        }
        float ratio = MAX_COVER * distance / half;
        if (ratio >= 1.0f) {
            return 1.0f;
        }
        return Math.max(COVER_KEEP, ratio * ratio);
    }
}
