package com.example.bubblegun.client.tide;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * The client side of the tide weapons (the Tidal Breaker hammer and the Divine Tidebreaker bow): their layered
 * water effects and their sounds. {@link #register()} hooks everything up once from the client entrypoint.
 */
@Environment(EnvType.CLIENT)
public final class TideClient {

    private TideClient() {
    }

    /** Hooks the tide weapons' client side up. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(client -> TideAudio.newTick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(TideAudio::clear));
        TidalBreakerVfx.register();
        TideBowVfx.register();
    }
}
