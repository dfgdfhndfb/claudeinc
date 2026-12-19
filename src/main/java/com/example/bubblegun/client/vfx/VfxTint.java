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
