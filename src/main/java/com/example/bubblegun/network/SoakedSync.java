package com.example.bubblegun.network;

import com.example.bubblegun.ModEffects;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Tells nearby players which creatures are covered with soap solution, so their clients can draw the soap film.
 */
public final class SoakedSync {

    /** While soaped, the remaining time is re-sent this often, which also reaches players who come close later. */
    public static final int BROADCAST_INTERVAL_TICKS = 10;

    private SoakedSync() {
    }

    /** Registers the message type. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(SoakedPayload.ID, SoakedPayload.CODEC);
    }

    /**
     * Sends the remaining soak time of {@code entity} to every player who can see it, and to the entity itself
     * if it is a player. Does nothing on the client.
     */
    public static void broadcast(LivingEntity entity) {
        if (entity.getWorld().isClient()) {
            return;
        }
        StatusEffectInstance soak = entity.getStatusEffect(ModEffects.SOAKED);
        SoakedPayload payload = new SoakedPayload(entity.getId(), soak == null ? 0 : Math.max(0, soak.getDuration()));
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(entity)) {
            ServerPlayNetworking.send(viewer, payload);
        }
        if (entity instanceof ServerPlayerEntity self) {
            ServerPlayNetworking.send(self, payload);
        }
    }
}
