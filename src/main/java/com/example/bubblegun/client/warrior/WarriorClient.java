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
import net.minecraft.client.render.entity.EmptyEntityRenderer;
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
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.DRAGON_SLAYER, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("dragon_slayer", 52.0f, 8.5f, 0.28f, new int[] {120, 200, 255},
                        new int[] {40, 90, 220}, 0.27f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.CATACLYSM_MAUL, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("cataclysm_maul", 36.0f, 30.5f, 0.24f, new int[] {225, 160, 255},
                        new int[] {110, 50, 200}, 0.34f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TITANBREAKER_AXE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("titanbreaker_axe", 32.0f, 26.5f, 0.22f, new int[] {255, 200, 110},
                        new int[] {230, 70, 30}, 0.36f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TWIN_ABYSS_BLADES, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("twin_abyss_blades", 24.0f, 6.0f, 0.1f, new int[] {90, 245, 230},
                        new int[] {70, 100, 240}, 0.55f),
                new WarriorWeaponRenderer.Look("twin_abyss_blades_off", 20.0f, 6.0f, 0.1f, new int[] {120, 150, 255},
                        new int[] {90, 245, 230}, 0.55f)));
        // Gauntlets are worn: the knuckles lead (1.5 pixels past the grip), the cuff runs back along the forearm.
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.BUBBLEBREAKER_GAUNTLETS, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("bubblebreaker_gauntlets", 2.0f, -2.0f, 0.12f,
                        new int[] {170, 240, 255}, new int[] {225, 110, 255}, 0.75f, -3.5f),
                new WarriorWeaponRenderer.Look("bubblebreaker_gauntlets_off", 2.0f, -2.0f, 0.12f,
                        new int[] {225, 110, 255}, new int[] {170, 240, 255}, 0.75f, -3.5f)));
        EntityRendererRegistry.register(WarriorWeapons.ABYSSAL_CRESCENT, AbyssalCrescentRenderer::new);
        // Shockwaves are drawn entirely by their particles.
        EntityRendererRegistry.register(WarriorWeapons.SHOCKWAVE, EmptyEntityRenderer::new);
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
