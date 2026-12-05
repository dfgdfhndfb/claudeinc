package com.example.bubblegun.client.visual;

import com.example.bubblegun.visual.CritMarkerPayload;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.math.MathHelper;

/**
 * The crit marker: four short diagonal strokes around the crosshair in the weapon's colour that spring outwards
 * and fade when the player lands a critical hit, white-hot for the first moment. Shown only with the crosshair
 * (first person, HUD visible); without UI animations the strokes stay put and just fade.
 */
@Environment(EnvType.CLIENT)
public final class CritMarkerHud {

    private static final long LIFE_NANOS = 450_000_000L;
    private static final float HOT_SHARE = 0.25f;
    private static final int START_GAP = 4;
    private static final int SPRING = 5;
    private static final int STROKE = 4;
    private static final int WHITE = 0xFFFFFF;

    private static long shownAt = -1L;
    private static int color = WHITE;

    private CritMarkerHud() {
    }

    /** Listens for crits and draws the marker. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CritMarkerPayload.ID, (payload, context) -> {
            shownAt = System.nanoTime();
            color = payload.color() & 0xFFFFFF;
        });
        HudRenderCallback.EVENT.register(CritMarkerHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        if (shownAt < 0L) {
            return;
        }
        long elapsed = System.nanoTime() - shownAt;
        if (elapsed > LIFE_NANOS) {
            shownAt = -1L;
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden || !client.options.getPerspective().isFirstPerson()) {
            return;
        }
        float progress = elapsed / (float) LIFE_NANOS;
        float eased = 1.0f - (1.0f - progress) * (1.0f - progress);
        int gap = START_GAP + (VisualConfig.get().uiAnimations() ? Math.round(SPRING * eased) : SPRING / 2);
        int alpha = Math.round(255 * MathHelper.clamp(1.0f - progress * progress, 0.0f, 1.0f));
        int rgb = progress < HOT_SHARE ? WHITE : color;
        int argb = alpha << 24 | rgb;
        int shadow = (alpha / 2) << 24;
        int centerX = context.getScaledWindowWidth() / 2;
        int centerY = context.getScaledWindowHeight() / 2;
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                for (int i = 0; i < STROKE; i++) {
                    int x = centerX + dx * (gap + i);
                    int y = centerY + dy * (gap + i);
                    context.fill(x, y + 1, x + 1, y + 2, shadow);
                    context.fill(x, y, x + 1, y + 1, argb);
                }
            }
        }
    }
}
