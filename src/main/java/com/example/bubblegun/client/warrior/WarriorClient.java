package com.example.bubblegun.client.warrior;

import com.example.bubblegun.warrior.WarriorAnimationPayload;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorShakePayload;
import com.example.bubblegun.warrior.WarriorStatePayload;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.entity.Entity;

/**
 * Client side of the warrior weapons: the weapon renderers, the entities of their moves, the input, the HUD, the
 * camera shake and the messages from the server.
 */
@Environment(EnvType.CLIENT)
public final class WarriorClient {

    private WarriorClient() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.ABYSSAL_GLAIVE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("abyssal_glaive", 50.0f, 34.0f, 0.12f, new int[] {110, 245, 235},
                        new int[] {190, 150, 255}, 0.3f)));
        EntityRendererRegistry.register(WarriorWeapons.ABYSSAL_CRESCENT, AbyssalCrescentRenderer::new);
        WarriorInput.register();
        WarriorHud.register();
        ClientPlayNetworking.registerGlobalReceiver(WarriorAnimationPayload.ID, (payload, context) -> {
            WarriorMove move = WarriorMove.byIndex(payload.move());
            Entity entity = context.client().world == null ? null
                    : context.client().world.getEntityById(payload.entityId());
            if (move != null && entity != null) {
                WarriorAnimations.play(entity, move, payload.power());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(WarriorStatePayload.ID,
                (payload, context) -> WarriorInput.update(payload));
        ClientPlayNetworking.registerGlobalReceiver(WarriorShakePayload.ID,
                (payload, context) -> WarriorCameraShake.start(payload.strength()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            WarriorAnimations.clear();
            WarriorInput.reset();
            WarriorCameraShake.reset();
        });
    }
}
