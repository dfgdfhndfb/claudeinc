package com.example.bubblegun.client.anim;

/**
 * What a pose value moves on a part: a rotation (radians, applied like Minecraft model parts: roll, then yaw,
 * then pitch), an offset of the part's pivot (model pixels, 1/16 block) or a scale factor.
 */
public enum Channel {
    PITCH(0.0f),
    YAW(0.0f),
    ROLL(0.0f),
    X(0.0f),
    Y(0.0f),
    Z(0.0f),
    SCALE_X(1.0f),
    SCALE_Y(1.0f),
    SCALE_Z(1.0f);

    /** Number of channels per part. */
    public static final int COUNT = values().length;

    private final float rest;

    Channel(float rest) {
        this.rest = rest;
    }

    /** The value of a part at rest: 0 for rotations and offsets, 1 for scales. */
    public float rest() {
        return rest;
    }
}
