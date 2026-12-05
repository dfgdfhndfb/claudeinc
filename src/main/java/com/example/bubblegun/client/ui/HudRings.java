package com.example.bubblegun.client.ui;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * The one look of every cooldown and charge indicator of the mod's HUDs: a pixel ring on a soft dark disc that
 * fills clockwise from the top, with a glint on top once full; when a cooldown comes back, the ring pings (a
 * brighter ring springs out and fades). Charges are a bare arc round the crosshair.
 */
@Environment(EnvType.CLIENT)
public final class HudRings {

    private static final int EMPTY_COLOR = 0x6624244E;
    private static final int DISC_COLOR = 0x55101020;
    private static final int GLINT_COLOR = 0xFFFFFFFF;
    private static final long PING_MS = 320L;
    private static final int PING_REACH = 4;

    /** When each ring last became full, by its key, while its ping still shows. */
    private static final Map<String, Long> PINGED_AT = new HashMap<>();
    /** Whether each ring was full last frame, by its key. */
    private static final Map<String, Boolean> WAS_FULL = new HashMap<>();

    private HudRings() {
    }

    /**
     * A cooldown ring.
     *
     * @param key   names the ring, so it pings when it fills (each indicator its own key)
     * @param fill  0 (just used) to 1 (ready)
     * @param color the ring's colour (ARGB)
     */
    public static void cooldown(DrawContext context, String key, int centerX, int centerY, int radius, float fill,
                                int color) {
        float filled = MathHelper.clamp(fill, 0.0f, 1.0f);
        disc(context, centerX, centerY, radius - 1);
        pixelRing(context, centerX, centerY, radius, 1.5f, filled, color, EMPTY_COLOR);
        boolean full = filled >= 1.0f;
        if (full) {
            context.fill(centerX - 1, centerY - radius + 1, centerX, centerY - radius + 2, GLINT_COLOR);
        }
        Boolean before = WAS_FULL.put(key, full);
        long now = Util.getMeasuringTimeMs();
        if (full && Boolean.FALSE.equals(before)) {
            UiSounds.play(ModSounds.UI_READY, 1.0f);
            if (VisualConfig.get().uiAnimations()) {
                PINGED_AT.put(key, now);
            }
        }
        Long pinged = PINGED_AT.get(key);
        if (pinged != null) {
            float progress = (now - pinged) / (float) PING_MS;
            if (progress >= 1.0f) {
                PINGED_AT.remove(key);
            } else {
                float eased = 1.0f - (1.0f - progress) * (1.0f - progress);
                int reach = radius + Math.round(PING_REACH * eased);
                pixelRing(context, centerX, centerY, reach, 0.5f, 1.0f, BubbleGui.fade(GLINT_COLOR,
                        0.8f * (1.0f - progress)), 0);
            }
        }
    }

    /** A charge: only the filled part of a thin ring, white once full. */
    public static void charge(DrawContext context, int centerX, int centerY, int radius, float fill, int color) {
        int shown = fill >= 1.0f ? GLINT_COLOR : color;
        pixelRing(context, centerX, centerY, radius, 0.5f, MathHelper.clamp(fill, 0.0f, 1.0f), shown, 0);
    }

    /** A soft dark disc behind a ring, so it reads on any background. */
    private static void disc(DrawContext context, int centerX, int centerY, int radius) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.floor(Math.sqrt(radius * radius - dy * dy + 0.25));
            context.fill(centerX - half, centerY + dy, centerX + half + 1, centerY + dy + 1, DISC_COLOR);
        }
    }

    /**
     * The pixels of a ring {@code radius} across (and {@code thickness} inwards) that fill clockwise from the top.
     *
     * @param emptyColor the colour of the unfilled part; 0 leaves it out
     */
    private static void pixelRing(DrawContext context, int centerX, int centerY, int radius, float thickness,
                                  float fill, int color, int emptyColor) {
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                float distance = MathHelper.sqrt(dx * dx + dy * dy);
                if (distance > radius + 0.5f || distance < radius - thickness) {
                    continue;
                }
                float angle = (float) (Math.atan2(dx, -dy) / MathHelper.TAU);
                if (angle < 0.0f) {
                    angle += 1.0f;
                }
                int pixel = angle <= fill ? color : emptyColor;
                if (pixel != 0) {
                    context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, pixel);
                }
            }
        }
    }
}
