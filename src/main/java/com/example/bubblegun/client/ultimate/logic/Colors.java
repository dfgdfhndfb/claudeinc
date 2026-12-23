package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.vfx.SpecialShapes;

/**
 * The expansion's colours: its palette (deep ocean blue, turquoise, cyan, pearl white, silver, dark violet, magenta)
 * and the soap film's sheen, plus the colour arithmetic its shapes share. ARGB throughout.
 */
public final class Colors {

    /** Deep ocean blue. */
    public static final int DEEP = 0xFF0E3A7A;
    /** The deepest sea, nearly black-blue. */
    public static final int ABYSSAL_BLUE = 0xFF0A1E4A;
    /** Turquoise. */
    public static final int TURQUOISE = 0xFF40E8D8;
    /** Cyan. */
    public static final int CYAN = 0xFF5ADCEB;
    /** Sky-pale cyan for light on water. */
    public static final int SKY = 0xFF9AF4FF;
    /** Pearl white (foam, highlights). */
    public static final int PEARL = 0xFFF2F6FF;
    /** Silver. */
    public static final int SILVER = 0xFFC4CEDE;
    /** Dark violet. */
    public static final int VIOLET = 0xFF3A1E7A;
    /** Light violet. */
    public static final int LILAC = 0xFFB46BFF;
    /** Magenta. */
    public static final int MAGENTA = 0xFFE04ACF;
    /** The abyss's ink. */
    public static final int INK = 0xFF0A0624;

    /** The soap film's run of colours (thin-film interference: cyan, blue, violet, magenta, pale gold, turquoise). */
    private static final int[] SOAP = {0xFF9AF4FF, 0xFF6A8CFF, 0xFFB49CFF, 0xFFFF8AD8, 0xFFFFE6A0, 0xFF40E8D8};

    private Colors() {
    }

    /** A colour with its alpha times {@code share} (0..1). */
    public static int alpha(int argb, float share) {
        return SpecialShapes.fade(argb, Float.isFinite(share) ? Math.max(0.0f, Math.min(1.0f, share)) : 0.0f);
    }

    /** A colour between two, {@code share} of the way (0..1). */
    public static int mix(int from, int to, float share) {
        return SpecialShapes.mix(from, to, share);
    }

    /** The soap film's colour at {@code phase} (any number; it wraps every 1), fully opaque. */
    public static int soap(double phase) {
        if (!Double.isFinite(phase)) {
            return SOAP[0];
        }
        double wrapped = phase - Math.floor(phase);
        double scaled = wrapped * SOAP.length;
        int index = Math.min(SOAP.length - 1, (int) scaled);
        float within = (float) (scaled - index);
        return mix(SOAP[index], SOAP[(index + 1) % SOAP.length], within);
    }

    /** Water's colour by depth: deep blue at 0, turquoise in the middle, pearl foam at 1. */
    public static int water(float height) {
        float share = Float.isFinite(height) ? Math.max(0.0f, Math.min(1.0f, height)) : 0.0f;
        return share < 0.6f ? mix(DEEP, TURQUOISE, share / 0.6f) : mix(TURQUOISE, PEARL, (share - 0.6f) / 0.4f);
    }

    /** The abyss's liquid by depth: ink at 0, dark violet, a magenta glow at 1. */
    public static int abyss(float height) {
        float share = Float.isFinite(height) ? Math.max(0.0f, Math.min(1.0f, height)) : 0.0f;
        return share < 0.65f ? mix(INK, VIOLET, share / 0.65f) : mix(VIOLET, MAGENTA, (share - 0.65f) / 0.35f);
    }
}
