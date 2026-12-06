package com.example.bubblegun.client.geo;

/**
 * One keyframe: when it is, the value arriving at it ({@code pre}) and leaving it ({@code post}, the same unless
 * the file gives both, which makes a jump), and how the way to the next keyframe is worked out. Values are already
 * in the game's model space (radians, model pixels with y down, scale factors).
 *
 * @param time          seconds from the animation's start
 * @param pre           the value arriving at it, three numbers
 * @param post          the value leaving it, three numbers
 * @param interpolation how the values between this keyframe and the next are found
 */
public record Keyframe(float time, float[] pre, float[] post, Interpolation interpolation) {

    /**
     * @throws IllegalArgumentException if the time is not finite or a value is not three finite numbers
     */
    public Keyframe {
        if (!Float.isFinite(time) || pre.length != 3 || post.length != 3) {
            throw new IllegalArgumentException("a keyframe needs a finite time and three numbers each side");
        }
        for (int axis = 0; axis < 3; axis++) {
            if (!Float.isFinite(pre[axis]) || !Float.isFinite(post[axis])) {
                throw new IllegalArgumentException("a keyframe's values must be finite");
            }
        }
        pre = pre.clone();
        post = post.clone();
    }

    /** The value arriving at it (a copy). */
    @Override
    public float[] pre() {
        return pre.clone();
    }

    /** The value leaving it (a copy). */
    @Override
    public float[] post() {
        return post.clone();
    }

    /** The value arriving at it, axis 0..2. */
    public float pre(int axis) {
        return pre[axis];
    }

    /** The value leaving it, axis 0..2. */
    public float post(int axis) {
        return post[axis];
    }
}
