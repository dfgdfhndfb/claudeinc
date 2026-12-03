package com.example.bubblegun.client;

import com.example.bubblegun.ModEffects;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.math.MathHelper;

import java.util.Random;

/**
 * While the local player is covered with soap solution the screen turns blue and foggy
 * and water droplets run down it.
 */
@Environment(EnvType.CLIENT)
public final class SoapScreenOverlay {

    private static final int FADE_IN_TICKS = 6;
    /** The overlay fades out over this many ticks, both before and after the effect ends. */
    private static final int FADE_OUT_TICKS = 30;

    private static final int TINT_RGB = 0x2E8CE6;
    private static final int HAZE_RGB = 0xDCF0FF;
    private static final int DROPLET_RGB = 0xBFE6FF;
    private static final int HIGHLIGHT_RGB = 0xFFFFFF;

    private static final float TINT_ALPHA = 0.26f;
    private static final float HAZE_ALPHA = 0.14f;
    private static final float VIGNETTE_ALPHA = 0.35f;
    private static final float DROPLET_ALPHA = 0.55f;

    private static final int VIGNETTE_STEPS = 12;
    private static final int VIGNETTE_STEP_PIXELS = 6;

    private static final int DROPLET_COUNT = 40;
    private static final float MIN_DROPLET_SIZE = 6.0f;
    private static final float DROPLET_SIZE_RANGE = 14.0f;
    private static final float DROPLET_SLIDE_SHARE = 0.3f;
    private static final float DROPLET_SPEED = 0.01f;
    private static final long DROPLET_SEED = 0xB0B1E5L;

    private static final Droplet[] DROPLETS = createDroplets();

    /** Overlay strength from 0 to 1, smoothed once per client tick. */
    private static float level;
    private static float previousLevel;

    private SoapScreenOverlay() {
    }

    /** One water droplet: relative position, size in pixels and the phase of its slide. */
    private record Droplet(float x, float y, float size, float phase) {
    }

    /** Registers the tick and HUD callbacks; call once on client initialization. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(SoapScreenOverlay::tick);
        HudRenderCallback.EVENT.register(SoapScreenOverlay::render);
    }

    private static Droplet[] createDroplets() {
        Random random = new Random(DROPLET_SEED);
        Droplet[] droplets = new Droplet[DROPLET_COUNT];
        for (int i = 0; i < droplets.length; i++) {
            droplets[i] = new Droplet(
                    random.nextFloat(),
                    random.nextFloat(),
                    MIN_DROPLET_SIZE + random.nextFloat() * DROPLET_SIZE_RANGE,
                    random.nextFloat());
        }
        return droplets;
    }

    private static void tick(MinecraftClient client) {
        previousLevel = level;

        StatusEffectInstance effect = client.player == null ? null : client.player.getStatusEffect(ModEffects.SOAKED);
        float target = effect == null ? 0.0f : Math.min(1.0f, effect.getDuration() / (float) FADE_OUT_TICKS);

        if (level < target) {
            level = Math.min(target, level + 1.0f / FADE_IN_TICKS);
        } else {
            level = Math.max(target, level - 1.0f / FADE_OUT_TICKS);
        }
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        float tickDelta = tickCounter.getTickDelta(false);
        float intensity = MathHelper.lerp(tickDelta, previousLevel, level);
        if (intensity <= 0.001f) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float time = (client.world == null ? 0L : client.world.getTime()) + tickDelta;

        drawFog(context, width, height, intensity, time);
        drawDroplets(context, width, height, intensity, time);
    }

    private static void drawFog(DrawContext context, int width, int height, float intensity, float time) {
        context.fill(0, 0, width, height, argb(TINT_ALPHA * intensity, TINT_RGB));

        float pulse = 0.75f + 0.25f * MathHelper.sin(time * 0.15f);
        context.fill(0, 0, width, height, argb(HAZE_ALPHA * intensity * pulse, HAZE_RGB));

        // Denser fog at the edges of the screen.
        for (int step = 0; step < VIGNETTE_STEPS; step++) {
            float fade = 1.0f - (float) step / VIGNETTE_STEPS;
            int color = argb(VIGNETTE_ALPHA * intensity * fade, TINT_RGB);
            int near = step * VIGNETTE_STEP_PIXELS;
            int far = near + VIGNETTE_STEP_PIXELS;
            context.fill(near, 0, far, height, color);
            context.fill(width - far, 0, width - near, height, color);
            context.fill(0, near, width, far, color);
            context.fill(0, height - far, width, height - near, color);
        }
    }

    private static void drawDroplets(DrawContext context, int width, int height, float intensity, float time) {
        for (Droplet droplet : DROPLETS) {
            // Every droplet appears, slides down a little and fades again, then starts over.
            float cycle = (droplet.phase() + time * DROPLET_SPEED * (0.5f + droplet.phase())) % 1.0f;
            float alpha = DROPLET_ALPHA * intensity * MathHelper.sin(cycle * MathHelper.PI);
            if (alpha <= 0.01f) {
                continue;
            }

            int centerX = Math.round(droplet.x() * width);
            int centerY = Math.round((droplet.y() * (1.0f - DROPLET_SLIDE_SHARE) + cycle * DROPLET_SLIDE_SHARE) * height);
            int size = Math.max(4, Math.round(droplet.size()));
            int half = size / 2;
            int quarter = size / 4;
            int body = argb(alpha, DROPLET_RGB);

            // A pixel-art drop: a plus-shaped blob with a small highlight.
            context.fill(centerX - half, centerY - quarter, centerX + half, centerY + quarter, body);
            context.fill(centerX - quarter, centerY - half, centerX + quarter, centerY + half, body);
            context.fill(centerX - quarter, centerY - half + 1, centerX - quarter + 2, centerY - half + 3,
                    argb(alpha * 1.2f, HIGHLIGHT_RGB));
        }
    }

    private static int argb(float alpha, int rgb) {
        int alphaByte = Math.round(MathHelper.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        return (alphaByte << 24) | (rgb & 0xFFFFFF);
    }
}
