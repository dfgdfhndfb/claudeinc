package com.example.bubblegun.client.slash;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;

/**
 * The clock of the swing effects, in game ticks with the frame's fraction: it runs with the game (stands still
 * while it is paused) and never jumps (unlike the world's time), so effects last as many ticks at any frame rate.
 */
@Environment(EnvType.CLIENT)
public final class SlashClock {

    private static long ticks;

    private SlashClock() {
    }

    /** Starts counting. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null && !client.isPaused()) {
                ticks++;
            }
        });
    }

    /** The time now, in ticks (a double: a float would lose the frame's fraction after a few hours). */
    public static double now() {
        MinecraftClient client = MinecraftClient.getInstance();
        return ticks + client.getRenderTickCounter().getTickDelta(false);
    }
}
