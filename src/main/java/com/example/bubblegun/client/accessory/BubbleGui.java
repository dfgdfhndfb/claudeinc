package com.example.bubblegun.client.accessory;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * Pixel-art drawing helpers of the RPG-styled accessory bag window (deep indigo panels, mother-of-pearl
 * outlines, rarity-coloured item frames): the palette, panels with cut
 * corners, 3D slot frames, rarity frames, pixel soap bubbles and the shimmering rainbow line.
 * Colours are ARGB.
 */
@Environment(EnvType.CLIENT)
public final class BubbleGui {

    public static final int DEEP_BLUE = 0xFF161A38;
    public static final int GLASS_BLUE = 0xCC24244E;
    public static final int TURQUOISE = 0xFF71E5E8;
    public static final int ICE_BLUE = 0xFFA8F3FF;
    public static final int PINK = 0xFFF4B5E8;
    public static final int VIOLET = 0xFFBCA8FF;
    /** Mother-of-pearl: panel outlines and accents. */
    public static final int PEARL = 0xFFEDE6F7;
    public static final int OUTLINE = 0xB0E6DDF5;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int SILVER = 0xFFC9D6E3;
    public static final int DIM_TEXT = 0xFF9A9CC4;

    private static final int SLOT_FILL = 0xE00E1028;
    private static final int SLOT_DARK_EDGE = 0xFF070818;
    private static final int SLOT_LIGHT_EDGE = 0xFF56508A;
    private static final int SLOT_INNER_GLOW = 0x30E6DDF5;
    private static final int GLINT = 0xCCFFFFFF;
    private static final int SHADOW = 0x66000000;

    private BubbleGui() {
    }

    /** Seconds since some fixed point, for animations. */
    public static float seconds() {
        return (Util.getMeasuringTimeMs() % 3_600_000L) / 1000.0f;
    }

    /** {@code color} with its alpha multiplied by {@code alpha} (0..1). */
    public static int fade(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * MathHelper.clamp(alpha, 0.0f, 1.0f));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    /** An opaque rainbow colour; {@code phase} runs 0..1 around the hue circle (wraps). */
    public static int rainbow(float phase) {
        float hue = phase - MathHelper.floor(phase);
        return 0xFF000000 | MathHelper.hsvToRgb(hue, 0.35f, 1.0f);
    }

    /**
     * A panel with cut corners: a soft drop shadow, the fill, a light outline and pixel glints in two corners.
     */
    public static void panel(DrawContext context, int x, int y, int width, int height, int fill, int outline) {
        int right = x + width;
        int bottom = y + height;
        context.fill(x + 2, bottom, right, bottom + 2, SHADOW);
        context.fill(right, y + 2, right + 2, bottom + 1, SHADOW);
        // Fill with two-pixel cut corners.
        context.fill(x + 2, y, right - 2, bottom, fill);
        context.fill(x, y + 2, x + 2, bottom - 2, fill);
        context.fill(right - 2, y + 2, right, bottom - 2, fill);
        context.fill(x + 1, y + 1, x + 2, y + 2, fill);
        context.fill(right - 2, y + 1, right - 1, y + 2, fill);
        context.fill(x + 1, bottom - 2, x + 2, bottom - 1, fill);
        context.fill(right - 2, bottom - 2, right - 1, bottom - 1, fill);
        // Outline following the cut.
        context.fill(x + 2, y, right - 2, y + 1, outline);
        context.fill(x + 2, bottom - 1, right - 2, bottom, outline);
        context.fill(x, y + 2, x + 1, bottom - 2, outline);
        context.fill(right - 1, y + 2, right, bottom - 2, outline);
        context.fill(x + 1, y + 1, x + 2, y + 2, outline);
        context.fill(right - 2, y + 1, right - 1, y + 2, outline);
        context.fill(x + 1, bottom - 2, x + 2, bottom - 1, outline);
        context.fill(right - 2, bottom - 2, right - 1, bottom - 1, outline);
        // Glints: top left and bottom right corners.
        context.fill(x + 3, y + 2, x + 6, y + 3, GLINT);
        context.fill(x + 2, y + 3, x + 3, y + 5, GLINT);
        context.fill(right - 4, bottom - 3, right - 3, bottom - 2, fade(GLINT, 0.6f));
    }

    /**
     * A slot frame around the 16x16 item at (x, y): dark inset, bevelled edge (dark top left, light bottom
     * right), a faint turquoise inner glow and a glint.
     */
    public static void slot(DrawContext context, int x, int y) {
        context.fill(x - 1, y - 1, x + 17, y + 17, SLOT_FILL);
        context.fill(x - 1, y - 1, x + 17, y, SLOT_DARK_EDGE);
        context.fill(x - 1, y, x, y + 17, SLOT_DARK_EDGE);
        context.fill(x, y + 16, x + 17, y + 17, SLOT_LIGHT_EDGE);
        context.fill(x + 16, y, x + 17, y + 16, SLOT_LIGHT_EDGE);
        context.drawBorder(x, y, 16, 16, SLOT_INNER_GLOW);
        context.fill(x + 1, y + 1, x + 2, y + 2, fade(GLINT, 0.5f));
    }

    /** A one pixel frame of the given colour right around a slot (over its bevel). */
    public static void slotFrame(DrawContext context, int x, int y, int color) {
        context.drawBorder(x - 1, y - 1, 18, 18, color);
    }

    /** A soft glow ring just outside a slot frame. */
    public static void slotGlow(DrawContext context, int x, int y, int color) {
        context.drawBorder(x - 2, y - 2, 20, 20, color);
    }

    /**
     * Sparkles of a legendary or mythic frame: a few pixels running around the frame and blinking.
     *
     * @param seed keeps neighbouring slots out of step
     */
    public static void sparkles(DrawContext context, int x, int y, int color, float time, int seed) {
        final int perimeter = 4 * 19;
        for (int i = 0; i < 3; i++) {
            float progress = time * 0.35f + i / 3.0f + seed * 0.137f;
            int step = Math.floorMod(Math.round((progress - MathHelper.floor(progress)) * perimeter), perimeter);
            int px;
            int py;
            if (step < 19) {
                px = x - 2 + step;
                py = y - 2;
            } else if (step < 38) {
                px = x + 17;
                py = y - 2 + step - 19;
            } else if (step < 57) {
                px = x + 17 - (step - 38);
                py = y + 17;
            } else {
                px = x - 2;
                py = y + 17 - (step - 57);
            }
            float blink = 0.5f + 0.5f * MathHelper.sin(time * 6.0f + i * 2.1f + seed);
            context.fill(px, py, px + 1, py + 1, fade(color, 0.4f + 0.6f * blink));
            context.fill(px, py, px + 1, py + 1, fade(GLINT, 0.5f * blink));
        }
    }

    /**
     * A pixel soap bubble: a one pixel ring of the given radius tinted around with the rainbow, and a white
     * glint at its upper left.
     */
    public static void bubble(DrawContext context, int centerX, int centerY, int radius, float alpha, float time) {
        if (radius <= 0) {
            return;
        }
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                float distance = MathHelper.sqrt(dx * dx + dy * dy);
                if (Math.abs(distance - radius) < 0.5f) {
                    float angle = (float) MathHelper.atan2(dy, dx) / MathHelper.TAU;
                    int color = rainbow(angle + time * 0.1f);
                    context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1,
                            fade(color, alpha));
                } else if (distance < radius - 0.5f) {
                    context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1,
                            fade(ICE_BLUE, alpha * 0.12f));
                }
            }
        }
        int glint = Math.max(1, radius / 2);
        context.fill(centerX - glint, centerY - glint, centerX - glint + 1, centerY - glint + 1,
                fade(GLINT, alpha));
    }

    /** A horizontal rainbow line with a faint glow under it, shimmering along over time. */
    public static void rainbowLine(DrawContext context, int x, int y, int width, float time) {
        final int segment = 3;
        for (int offset = 0; offset < width; offset += segment) {
            int end = Math.min(width, offset + segment);
            // Fades out towards both ends.
            float edge = Math.min(offset, width - end) / (width * 0.15f);
            float alpha = MathHelper.clamp(edge, 0.15f, 1.0f);
            int color = rainbow(offset / (float) width - time * 0.15f);
            context.fill(x + offset, y, x + end, y + 1, fade(color, alpha));
            context.fill(x + offset, y + 1, x + end, y + 2, fade(color, alpha * 0.3f));
        }
    }

    /** A small key cap with its label inside, as in the control hints; returns its width. */
    public static int keyCap(DrawContext context, TextRenderer font, String key,
                             int x, int y) {
        int width = font.getWidth(key) + 6;
        context.fill(x + 1, y, x + width - 1, y + 10, 0xFF2E2C5E);
        context.fill(x, y + 1, x + width, y + 9, 0xFF2E2C5E);
        context.fill(x + 1, y + 9, x + width - 1, y + 10, 0xFF141332);
        context.fill(x + 1, y, x + width - 1, y + 1, fade(ICE_BLUE, 0.7f));
        context.drawText(font, key, x + 3, y + 1, TEXT, false);
        return width;
    }
}
