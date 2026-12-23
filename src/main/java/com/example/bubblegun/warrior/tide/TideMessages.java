package com.example.bubblegun.warrior.tide;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Sends the Tidal Breaker's {@link TideStage} messages: one per moment, to the wielder and those tracking them. */
public final class TideMessages {

    private static final Vec3d UP = new Vec3d(0.0, 1.0, 0.0);

    private TideMessages() {
    }

    /** Tells the wielder and everyone tracking them about a moment. */
    public static void send(ServerPlayerEntity player, TideStage stage, Vec3d at, Vec3d direction, int level,
                            float value, int seed) {
        ServerPlayNetworking.send(player, payload(player, stage, at, direction, level, value, seed));
        toTrackers(player, stage, at, direction, level, value, seed);
    }

    /** Tells everyone tracking the wielder (not the wielder) about a moment. */
    public static void toTrackers(ServerPlayerEntity player, TideStage stage, Vec3d at, Vec3d direction, int level,
                                  float value, int seed) {
        TidalBreakerPayload payload = payload(player, stage, at, direction, level, value, seed);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    /** As {@link #send}, pointing up. */
    public static void send(ServerPlayerEntity player, TideStage stage, Vec3d at, int level, float value) {
        send(player, stage, at, UP, level, value, 0);
    }

    /** Tells only the wielder (their own cooldowns). */
    public static void toWielder(ServerPlayerEntity player, TideStage stage, int level, float value) {
        ServerPlayNetworking.send(player, payload(player, stage, player.getPos(), UP, level, value, 0));
    }

    private static TidalBreakerPayload payload(ServerPlayerEntity player, TideStage stage, Vec3d at,
                                               Vec3d direction, int level, float value, int seed) {
        return new TidalBreakerPayload(player.getId(), stage.ordinal(), at.x, at.y, at.z, (float) direction.x,
                (float) direction.y, (float) direction.z, level, value, seed);
    }
}
