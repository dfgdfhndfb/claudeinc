package com.example.bubblegun.client.warrior;

import com.example.bubblegun.warrior.tide.TidalBreakerPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one client receiver of the Tidal Breaker's stage messages ({@link TidalBreakerPayload}), passing each to
 * everyone listening: the hammer's model and animations ({@link TidalBreakerVisuals}), its effects and sounds.
 * Fabric keeps a single global receiver per payload, so every part of the client that needs these messages listens
 * here rather than registering its own (a second registration would be refused and never hear anything).
 */
@Environment(EnvType.CLIENT)
public final class TideStageReceiver {

    /** Something that wants the hammer's stage messages; called on the client thread. */
    @FunctionalInterface
    public interface Listener {

        /** One stage message, as the server sent it. */
        void onStage(MinecraftClient client, TidalBreakerPayload payload);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static boolean registered;

    private TideStageReceiver() {
    }

    /** Adds a listener, registering the receiver with the first one. Call during client start-up. */
    public static synchronized void listen(Listener listener) {
        LISTENERS.add(listener);
        if (!registered) {
            registered = true;
            ClientPlayNetworking.registerGlobalReceiver(TidalBreakerPayload.ID, TideStageReceiver::dispatch);
        }
    }

    private static void dispatch(TidalBreakerPayload payload, ClientPlayNetworking.Context context) {
        MinecraftClient client = context.client();
        for (Listener listener : LISTENERS) {
            listener.onStage(client, payload);
        }
    }
}
