package com.example.bubblegun.client.anim.motion;

/**
 * Motion of armour capes: they hang a little away from the back and lift the faster the wearer moves (more when
 * sneaking). The lift follows speed with some weight ({@link com.example.bubblegun.client.anim.Follower}), so a
 * cape rises as its wearer speeds up and settles back down when they stop; on the move it flutters, at rest it
 * sways gently.
 */
public final class CapeMotion {

    private static final float REST = 0.1f;
    private static final float PER_SPEED = 1.1f;
    private static final float MAX = 1.2f;
    private static final float SNEAK = 0.4f;
    private static final float SWAY = 0.04f;
    private static final float FLUTTER = 0.07f;
    /** How long the lift takes to follow the speed, in ticks. */
    public static final float FOLLOW_TICKS = 4.0f;

    private CapeMotion() {
    }

    /**
     * How far the cape wants to lift for this motion, radians.
     *
     * @param horizontalSpeed blocks per tick
     * @param limbDistance    walking amount 0..1
     */
    public static float targetLift(float horizontalSpeed, float limbDistance, boolean sneaking) {
        return REST + Math.min(MAX, (horizontalSpeed * 4.0f + limbDistance) * PER_SPEED) + (sneaking ? SNEAK : 0.0f);
    }

    /**
     * The cape's pitch (turning it away from the back) from the smoothed lift.
     *
     * @param lift   the lift after following ({@link #targetLift} through a follower)
     * @param moving walking amount 0..1, which brings in the flutter
     * @param time   the wearer's age in ticks, with the frame's fraction
     */
    public static float pitch(float lift, float moving, float time) {
        float sway = SWAY * (float) Math.sin(time * 0.08f);
        float flutter = FLUTTER * Math.max(0.0f, Math.min(1.0f, moving))
                * (float) (Math.sin(time * 0.9f) * 0.7 + Math.sin(time * 1.7f + 1.3f) * 0.3);
        return lift + sway + flutter;
    }
}
