package com.example.bubblegun.client;

import com.example.bubblegun.network.SoakedPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/**
 * Remembers, on the client, which entities are covered with soap solution and until when,
 * from the {@link SoakedPayload} messages the server sends.
 */
@Environment(EnvType.CLIENT)
public final class SoapCoatTracker {

    /** The film fades away over the last second of the effect. */
    private static final float FADE_TICKS = 20.0f;

    /** Entity network id -> client tick at which the soap is gone. */
    private static final Map<Integer, Long> SOAKED_UNTIL = new HashMap<>();
    private static long clientTicks;

    private SoapCoatTracker() {
    }

    /** Starts listening for soak messages. Call once from the client entrypoint. */
    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(SoakedPayload.ID, (payload, context) -> mark(payload));
        ClientTickEvents.END_CLIENT_TICK.register(SoapCoatTracker::onClientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SOAKED_UNTIL.clear());
    }

    private static void mark(SoakedPayload payload) {
        if (payload.remainingTicks() == 0) {
            SOAKED_UNTIL.remove(payload.entityId());
        } else {
            SOAKED_UNTIL.put(payload.entityId(), clientTicks + payload.remainingTicks());
        }
    }

    private static void onClientTick(MinecraftClient client) {
        clientTicks++;
        if (client.world == null) {
            SOAKED_UNTIL.clear();
            return;
        }
        SOAKED_UNTIL.values().removeIf(until -> until <= clientTicks);
    }

    /**
     * How strongly the soap film shows on {@code entity}: 1 while soaped, fading to 0 over the last second,
     * 0 when it is not soaped.
     *
     * @param tickDelta progress through the current tick, 0 to 1
     */
    public static float strength(Entity entity, float tickDelta) {
        Long until = SOAKED_UNTIL.get(entity.getId());
        if (until == null) {
            return 0.0f;
        }
        float remaining = until - clientTicks - tickDelta;
        return Math.max(0.0f, Math.min(1.0f, remaining / FADE_TICKS));
    }
}
