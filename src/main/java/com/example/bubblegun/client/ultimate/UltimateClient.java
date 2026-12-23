package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.client.ultimate.expansion.ExpansionVfx;
import com.example.bubblegun.ultimate.entity.UltimateEntities;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import com.example.bubblegun.ultimate.net.UltimateStatePayload;
import com.example.bubblegun.ultimate.net.UltimateSwarmPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;

/**
 * The client side of the ultimates: settings, keys, the choice screen, the hud indicator, the cutscene and the
 * effects. {@link #register()} hooks everything up once from the client entrypoint.
 */
@Environment(EnvType.CLIENT)
public final class UltimateClient {

    /** The server asked for the choice screen; it opens as soon as no other screen is up. */
    private static boolean menuWanted;
    private static boolean menuFirstTime;
    private static long clientTicks;

    private UltimateClient() {
    }

    /** Hooks the ultimates' client side up. Call once from the client entrypoint. */
    public static void register() {
        UltimateClientConfig.load();
        UltimateInput.register();
        UltimateClientCommand.register();
        UltimateVfx.register();
        EntityRendererRegistry.register(UltimateEntities.CASCADE_BUBBLE, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(UltimateEntities.ABYSS_HAND, AbyssHandRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getTranslucent(), ModBlocks.HARDENED_BUBBLE,
                ModBlocks.WET_SOAP);
        ClientPlayNetworking.registerGlobalReceiver(UltimateStatePayload.ID, (payload, context) -> {
            UltimateClientState.accept(payload, clientTicks);
            if (payload.openMenu()) {
                menuWanted = true;
                menuFirstTime = payload.kind() < 0;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(UltimateStagePayload.ID,
                (payload, context) -> UltimateVfx.get().onStage(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(UltimateSwarmPayload.ID,
                (payload, context) -> UltimateVfx.get().onSwarm(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(UltimatePlanPayload.ID,
                (payload, context) -> ExpansionVfx.get().onPlan(context.client(), payload));
        ClientTickEvents.END_CLIENT_TICK.register(UltimateClient::tick);
        HudRenderCallback.EVENT.register(UltimateHud::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            UltimateClientState.clear();
            UltimateCutscene.get().stop();
            menuWanted = false;
        }));
    }

    private static void tick(MinecraftClient client) {
        clientTicks++;
        UltimateCutscene.get().tick(client);
        UltimateInput.tick(client);
        if (menuWanted && client.player != null && client.currentScreen == null && client.getOverlay() == null) {
            menuWanted = false;
            openMenu(client, menuFirstTime);
        }
    }

    /** Opens the choice screen. */
    public static void openMenu(MinecraftClient client, boolean firstTime) {
        client.setScreen(new UltimateSelectScreen(firstTime));
    }

    /** The client's tick count (for cooldown countdowns between server messages). */
    public static long ticks() {
        return clientTicks;
    }
}
