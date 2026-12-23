package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.warrior.weapon.TidalBreaker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Landing waves: a player holding the Tidal Breaker who lands after a fall of {@link TideRules#LANDING_MIN_FALL}
 * blocks or more with Ocean Pressure sends a small wave out round their feet. Watches the fall of the players
 * holding the hammer only (the fall distance is reset the tick they land, so last tick's is kept), at most one wave
 * every {@link #MIN_GAP_TICKS}.
 */
final class TideLandings {

    /** The least time between two landing waves of one player, ticks. */
    private static final int MIN_GAP_TICKS = 20;

    /** One player's fall: whether they stood on the ground last tick, how far they had fallen, the last wave. */
    private static final class Fall {
        boolean onGround = true;
        float distance;
        int lastWave = Integer.MIN_VALUE / 2;
    }

    private static final Map<UUID, Fall> FALLS = new HashMap<>();

    private TideLandings() {
    }

    static void tick(MinecraftServer server) {
        int now = server.getTicks();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!TidalBreaker.is(player.getMainHandStack()) || player.isSpectator() || !player.isAlive()) {
                FALLS.remove(player.getUuid());
                continue;
            }
            Fall fall = FALLS.computeIfAbsent(player.getUuid(), id -> new Fall());
            boolean onGround = player.isOnGround();
            if (onGround && !fall.onGround && now - fall.lastWave >= MIN_GAP_TICKS
                    && TideRules.landingWave(fall.distance, TidePressure.held(player))) {
                fall.lastWave = now;
                TidalBreaker.landingWave(player, fall.distance);
            }
            fall.onGround = onGround;
            fall.distance = onGround ? 0.0f : player.fallDistance;
        }
    }

    static void forget(UUID player) {
        FALLS.remove(player);
    }

    static void clear() {
        FALLS.clear();
    }
}
