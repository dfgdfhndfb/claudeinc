package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.render.FxCompat;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.fx.render.FxShaders;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;

/**
 * Starts the effects engine: its settings, shaders, effect files, drawing, demo hooks and command, and frees its
 * video memory when the game closes.
 */
@Environment(EnvType.CLIENT)
public final class FxClient {

    private static final FxRenderer RENDERER = new FxRenderer();

    private FxClient() {
    }

    /** Sets everything up. Call once from the client entrypoint. */
    public static void register() {
        FxEngine.get().setSettings(FxConfig.load());
        FxShaders.register();
        FxResources.register();
        FxHooks.register();
        FxCommand.register();
        WorldRenderEvents.START.register(context -> {
            FxAnchors.nextFrame();
            RENDERER.startFrame(FxEngine.get().settings(), FxEngine.get().clock());
        });
        WorldRenderEvents.LAST.register(FxClient::render);
        WorldRenderEvents.END.register(context -> RENDERER.endFrame());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            FxEngine.get().clear();
            RENDERER.release();
        }));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> RENDERER.release());
        BubbleGunMod.LOGGER.info("Bubble Gun effects: ready ({})", FxCompat.describe());
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        FxEngine engine = FxEngine.get();
        engine.frame(client, context.camera().getPos());
        RENDERER.render(context.camera(), engine.pool(), engine.instances(), engine.settings(), engine.clock(),
                engine.aberration(), engine.vignette());
    }

    /** A line for the stats command: whether post-processing runs, and if not, why. */
    public static String postProcessingState() {
        if (FxCompat.shaderPackActive()) {
            return "off (shader pack: stand-ins)";
        }
        if (!FxShaders.postReady()) {
            return "off (shaders not loaded)";
        }
        if (RENDERER.postBroken()) {
            return "off (driver refused; see log)";
        }
        return "on";
    }
}
