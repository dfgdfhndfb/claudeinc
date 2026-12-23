package com.example.bubblegun.warrior;

import com.example.bubblegun.warrior.tide.TidalBreakerPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Registers the warrior weapons' messages and hands the players' actions to {@link WarriorCombat}. */
public final class WarriorNetworking {

    private WarriorNetworking() {
    }

    /** Registers the message types and the action receiver. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playC2S().register(WarriorActionPayload.ID, WarriorActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WarriorAnimationPayload.ID, WarriorAnimationPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WarriorStatePayload.ID, WarriorStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WarriorShakePayload.ID, WarriorShakePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TidalBreakerPayload.ID, TidalBreakerPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WarriorActionPayload.ID, (payload, context) -> {
            WarriorAction action = WarriorAction.byIndex(payload.action());
            if (action != null) {
                WarriorCombat.handle(context.player(), action, WarriorMove.byIndex(payload.move()));
            }
        });
    }
}
