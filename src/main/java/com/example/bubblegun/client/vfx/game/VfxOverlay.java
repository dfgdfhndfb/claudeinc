package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.ranger.RangerSpecialVfx;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.List;
import java.util.Locale;

/**
 * The effects profiling overlay ({@code /bubblegun fx overlay}): frame rate, the projectile effects' frame time,
 * what is playing (phases, trails, special attacks, particles, effect instances), the pools (lent and kept) and
 * memory, in the top left corner. Off by default; its numbers are also what {@link #lines()} gives the CI log.
 */
@Environment(EnvType.CLIENT)
public final class VfxOverlay {

    private static final int MARGIN = 4;
    private static final int LINE = 10;
    private static final int TEXT = 0xFFE8F6FF;
    private static final int SHADOW_BOX = 0x90000000;

    private static boolean shown;

    private VfxOverlay() {
    }

    /** Hooks the overlay into the HUD. Call once from the client entrypoint. */
    public static void register() {
        HudRenderCallback.EVENT.register((context, counter) -> {
            if (shown) {
                draw(context);
            }
        });
    }

    /** Shows or hides it; returns whether it is now shown. */
    public static boolean toggle() {
        shown = !shown;
        return shown;
    }

    /** The overlay's lines. */
    public static List<String> lines() {
        MinecraftClient client = MinecraftClient.getInstance();
        VfxDirector director = VfxDirector.get();
        FxEngine engine = FxEngine.get();
        Runtime runtime = Runtime.getRuntime();
        long usedMegabytes = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
        long maxMegabytes = runtime.maxMemory() / (1024L * 1024L);
        return List.of(
                String.format(Locale.ROOT, "fps %d | vfx %.3f ms avg, %.3f ms worst", client.getCurrentFps(),
                        director.performance().averageMillis(), director.performance().worstMillis()),
                String.format(Locale.ROOT, "phases %d | trails %d | specials %d | particles %d/%d | effects %d",
                        director.activeCount(), ProjectileTrailRenderer.get().count(), RangerSpecialVfx.get().count(),
                        engine.pool().size(), engine.pool().capacity(), engine.instanceCount()),
                String.format(Locale.ROOT, "pools: timelines %d lent %d kept, paths %d lent %d kept",
                        director.pool().inUse(), director.pool().free(),
                        ProjectileTrailRenderer.get().paths().inUse(), ProjectileTrailRenderer.get().paths().free()),
                String.format(Locale.ROOT, "budget: refused %d, evicted %d | sounds %d/%d merged/%d dropped",
                        director.performance().refused(), director.performance().evicted(),
                        director.sounds().played(), director.sounds().merged(), director.sounds().dropped()),
                String.format(Locale.ROOT, "memory %d/%d MB | quality %s", usedMegabytes, maxMegabytes,
                        engine.settings().quality().name().toLowerCase(Locale.ROOT)));
    }

    private static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<String> lines = lines();
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, client.textRenderer.getWidth(line));
        }
        context.fill(MARGIN - 2, MARGIN - 2, MARGIN + width + 2, MARGIN + lines.size() * LINE, SHADOW_BOX);
        for (int index = 0; index < lines.size(); index++) {
            context.drawTextWithShadow(client.textRenderer, lines.get(index), MARGIN, MARGIN + index * LINE, TEXT);
        }
    }
}
