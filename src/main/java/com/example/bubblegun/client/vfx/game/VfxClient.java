package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.fx.render.FxRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;

/**
 * Starts the projectile VFX framework (docs/ranger/VFX.md): loads profiles with the client's resources, draws
 * trails with the effects engine, advances playing phases and trails every frame before the engine draws, and
 * stops them all when the player leaves a world.
 */
@Environment(EnvType.CLIENT)
public final class VfxClient {

    private VfxClient() {
    }

    /** Sets everything up. Call once from the client entrypoint, after the effects engine. */
    public static void register() {
        VfxResources.register();
        FxRenderer.addGeometry(ProjectileTrailRenderer.get());
        VfxOverlay.register();
        WorldRenderEvents.START.register(context -> VfxDirector.get().frame(MinecraftClient.getInstance(),
                context.tickCounter().getTickDelta(true)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(
                () -> VfxDirector.get().clear()));
    }
}
