package com.example.bubblegun.client.vfx;

import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * A colour as a profile names it: one of its palette's keys ({@code core}, {@code shell}, {@code accent},
 * {@code glow} or its own), a fixed colour, or white.
 *
 * @param key  the palette key, or null for a fixed colour
 * @param argb the fixed colour (used when there is no key or the palette lacks it)
 */
public record VfxTint(@Nullable String key, int argb) {

    /** White: no tint. */
    public static final VfxTint WHITE = new VfxTint(null, 0xFFFFFFFF);
    /** The key of the rainbow: a hue running round with time (or along a trail). */
    public static final String RAINBOW = "rainbow";
    /** How many times a second the rainbow goes round. */
    public static final double RAINBOW_TURNS = 0.6;

    /** Whether it is the rainbow. */
    public boolean rainbow() {
        return RAINBOW.equals(key);
    }

    /** The colour in a palette at a moment: the rainbow's hue for that moment, or the palette's colour. */
    public int resolve(Map<String, Integer> palette, double time) {
        if (rainbow() && !palette.containsKey(RAINBOW)) {
            return SpecialShapes.rainbow(time * RAINBOW_TURNS);
        }
        return resolve(palette);
    }

    /** The colour in a palette. */
    public int resolve(Map<String, Integer> palette) {
        if (key != null) {
            Integer colour = palette.get(key);
            if (colour != null) {
                return colour;
            }
        }
        return argb;
    }
}
