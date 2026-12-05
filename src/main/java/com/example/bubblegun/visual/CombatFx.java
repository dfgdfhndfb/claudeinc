package com.example.bubblegun.visual;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/**
 * Wires up the combat effects: impacts (through a mixin), crits, kills, and their messages to the client (the crit
 * marker and notice cards).
 */
public final class CombatFx {

    private CombatFx() {
    }

    /** Registers the crit marker and notice messages and the kill listener. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(CritMarkerPayload.ID, CritMarkerPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoticePayload.ID, NoticePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ImpactPayload.ID, ImpactPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CombatWavePayload.ID, CombatWavePayload.CODEC);
        KillFx.register();
    }
}
