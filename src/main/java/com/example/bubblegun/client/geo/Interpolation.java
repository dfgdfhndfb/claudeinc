package com.example.bubblegun.client.geo;

import java.util.Locale;

/** How the values between two keyframes are worked out (Blockbench's {@code lerp_mode}). */
public enum Interpolation {
    /** A straight line from one keyframe to the next. */
    LINEAR,
    /** A smooth curve through the keyframes on either side as well (Catmull-Rom). */
    CATMULLROM,
    /** The keyframe's value held until the next one. */
    STEP;

    /**
     * The mode named in a file ({@code linear}, {@code catmullrom} or {@code step}).
     *
     * @throws IllegalArgumentException for any other name
     */
    public static Interpolation byName(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "linear" -> LINEAR;
            case "catmullrom" -> CATMULLROM;
            case "step" -> STEP;
            default -> throw new IllegalArgumentException("unknown lerp_mode \"" + name
                    + "\" (expected linear, catmullrom or step)");
        };
    }
}
