package com.example.bubblegun.client.geo;

/** What a keyframe track moves on a bone. */
public enum GeoChannel {
    /** Turns the bone about its pivot (degrees in the file, radians once read). */
    ROTATION,
    /** Moves the bone (model pixels). */
    POSITION,
    /** Scales the bone about its pivot (1 = its own size). */
    SCALE
}
