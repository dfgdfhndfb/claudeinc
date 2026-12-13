package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.RangerAction;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.net.RangerEventPayload;
import com.example.bubblegun.ranger.net.RangerInputPayload;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The ranger's messages: registers the three payload types and hands players' inputs to {@link RangerCombat};
 * sends weapon events to the players who can see the shooter. Only the shooter's own state goes to the shooter
 * alone; events go to the players tracking them, and to the shooter too only when they could not have predicted
 * it ({@link RangerEvent#corrective()}).
 */
public final class RangerNetworking {

    private RangerNetworking() {
    }

    /** Registers the payload types and the input receiver. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playC2S().register(RangerInputPayload.ID, RangerInputPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerStatePayload.ID, RangerStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerEventPayload.ID, RangerEventPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RangerInputPayload.ID, (payload, context) -> {
            RangerAction action = RangerAction.byIndex(payload.action());
            if (action != null) {
                RangerCombat.handle(context.player(), action, payload.value());
            }
        });
    }

    /** Sends a weapon event of the shooter's weapon {@code weapon}. */
    public static void event(ServerPlayerEntity shooter, Item weapon, RangerEvent event, float power, int variant) {
        RangerEventPayload payload = new RangerEventPayload(shooter.getId(), Registries.ITEM.getRawId(weapon),
                event.ordinal(), power, variant);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(shooter)) {
            if (viewer != shooter) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
        if (event.corrective()) {
            ServerPlayNetworking.send(shooter, payload);
        }
    }

    /** Sends a weapon event of the weapon with id {@code weaponId}; nothing if there is no such weapon. */
    public static void event(ServerPlayerEntity shooter, String weaponId, RangerEvent event, float power,
                             int variant) {
        RangerWeaponItem weapon = RangerItems.weapon(weaponId);
        if (weapon != null) {
            event(shooter, weapon, event, power, variant);
        }
    }

    /** Sends the shooter their own state. */
    public static void state(ServerPlayerEntity shooter, RangerStatePayload state) {
        ServerPlayNetworking.send(shooter, state);
    }
}
