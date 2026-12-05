package com.example.bubblegun.client.ui;

import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * Opening and closing of the mod's windows: a veil in the window's own colour lies over the window (items and
 * all) and melts away as it opens, and gathers again for a moment before it closes, so the window materialises
 * and dissolves instead of popping. The window draws the veil last, above its items; it asks
 * {@link #requestClose()} when it is told to close and closes for real once {@link #readyToClose()}. Without UI
 * animations nothing is drawn and windows close at once.
 */
@Environment(EnvType.CLIENT)
public final class WindowAnimation {

    private static final long OPEN_MS = 220L;
    private static final long CLOSE_MS = 130L;
    /** Depth of the veil: above slot items and their counts. */
    private static final float VEIL_Z = 300.0f;

    private long openedAt = -1L;
    private long closingAt = -1L;

    /**
     * The window was told to close.
     *
     * @return whether it should close right now (no animation, or asked twice); otherwise it closes once
     *         {@link #readyToClose()}
     */
    public boolean requestClose() {
        if (!VisualConfig.get().uiAnimations() || closingAt >= 0L) {
            return true;
        }
        closingAt = Util.getMeasuringTimeMs();
        return false;
    }

    /** Whether the closing veil has gathered and the window can go. */
    public boolean readyToClose() {
        return closingAt >= 0L && Util.getMeasuringTimeMs() - closingAt >= CLOSE_MS;
    }

    /** Whether the window is closing (it should ignore clicks meanwhile). */
    public boolean closing() {
        return closingAt >= 0L;
    }

    /**
     * Draws the veil over the window, in the window's local coordinates.
     *
     * @param color the window's fill colour (ARGB; its alpha is replaced)
     */
    public void drawVeil(DrawContext context, int width, int height, int color) {
        if (!VisualConfig.get().uiAnimations()) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        if (openedAt < 0L) {
            openedAt = now;
        }
        float veil;
        if (closingAt >= 0L) {
            veil = MathHelper.clamp((now - closingAt) / (float) CLOSE_MS, 0.0f, 1.0f);
        } else {
            float progress = MathHelper.clamp((now - openedAt) / (float) OPEN_MS, 0.0f, 1.0f);
            veil = (1.0f - progress) * (1.0f - progress);
        }
        if (veil <= 0.0f) {
            return;
        }
        context.getMatrices().push();
        context.getMatrices().translate(0.0f, 0.0f, VEIL_Z);
        context.fill(0, 0, width, height, BubbleGui.fade(0xFF000000 | color, veil));
        context.getMatrices().pop();
    }
}
