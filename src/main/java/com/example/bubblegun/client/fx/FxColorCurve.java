package com.example.bubblegun.client.fx;

/**
 * A colour that changes over a life: one {@link FxCurve} per channel (red, green, blue, alpha, each 0..1),
 * keyed at the same times.
 *
 * @param red   red over the life
 * @param green green over the life
 * @param blue  blue over the life
 * @param alpha alpha over the life
 */
public record FxColorCurve(FxCurve red, FxCurve green, FxCurve blue, FxCurve alpha) {

    /** Plain white, fully opaque. */
    public static final FxColorCurve WHITE = constant(0xFFFFFFFF);

    /** A colour that never changes ({@code argb}: 0xAARRGGBB). */
    public static FxColorCurve constant(int argb) {
        return new FxColorCurve(FxCurve.constant(((argb >> 16) & 0xFF) / 255.0f),
                FxCurve.constant(((argb >> 8) & 0xFF) / 255.0f), FxCurve.constant((argb & 0xFF) / 255.0f),
                FxCurve.constant(((argb >>> 24) & 0xFF) / 255.0f));
    }

    /** The colour at {@code t} (0..1), packed as 0xAARRGGBB. */
    public int argbAt(float t) {
        return (channel(alpha.at(t)) << 24) | (channel(red.at(t)) << 16) | (channel(green.at(t)) << 8)
                | channel(blue.at(t));
    }

    private static int channel(float value) {
        return Math.round(Math.max(0.0f, Math.min(1.0f, value)) * 255.0f);
    }
}
