package com.example.bubblegun.mop;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/**
 * Registers the mop's messages and hands the players' actions to {@link MopCombat}.
 */
public final class MopNetworking {

    private MopNetworking() {
    }

    /** Registers the message types and the action receiver. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playC2S().register(MopActionPayload.ID, MopActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MopAnimationPayload.ID, MopAnimationPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MopCooldownPayload.ID, MopCooldownPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MopActionPayload.ID, (payload, context) -> {
            MopAction action = MopAction.byIndex(payload.action());
            if (action != null) {
                MopCombat.handle(context.player(), action);
            }
        });
    }
}
