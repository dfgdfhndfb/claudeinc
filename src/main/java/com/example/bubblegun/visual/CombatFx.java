package com.example.bubblegun.visual;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Wires up the combat effects: impacts (through a mixin), crits, kills and their message to the client. */
public final class CombatFx {

    private CombatFx() {
    }

    /** Registers the crit marker message and the kill listener. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(CritMarkerPayload.ID, CritMarkerPayload.CODEC);
        KillFx.register();
    }
}
