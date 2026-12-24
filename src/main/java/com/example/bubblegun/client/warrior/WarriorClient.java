package com.example.bubblegun.client.warrior;

import com.example.bubblegun.warrior.WarriorAnimationPayload;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorShakePayload;
import com.example.bubblegun.warrior.WarriorStatePayload;
import com.example.bubblegun.warrior.weapon.ChainBladeEntity;
import com.example.bubblegun.warrior.weapon.ChakramEntity;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Client side of the warrior weapons: the weapon renderers, the entities of their moves, the input, the HUD, the
 * camera shake and the messages from the server.
 */
@Environment(EnvType.CLIENT)
public final class WarriorClient {

    /** How far around a player to look for their weapon parts in flight. */
    private static final double AWAY_RANGE = 48.0;

    private WarriorClient() {
    }

    /** Whether a player's chakram of one hand is in flight (so that hand is empty). */
    private static boolean chakramAway(LivingEntity holder, boolean offHand) {
        return holder instanceof PlayerEntity player
                && (ChakramEntity.away(player.getWorld(), player, AWAY_RANGE) & (offHand ? 2 : 1)) != 0;
    }

    /** Where the chainblade's blade sits on the handle at rest, in pixels from the grip. */
    private static final float CHAIN_DOCK_Z = 12.0f;

    /** Whether a player's chainblade is out on its chain (so the hand holds only the handle). */
    private static boolean chainAway(LivingEntity holder, boolean offHand) {
        return holder instanceof PlayerEntity player && ChainBladeEntity.away(player.getWorld(), player, AWAY_RANGE);
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.ABYSSAL_GLAIVE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("abyssal_glaive", 50.0f, 34.0f, 0.3f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.DRAGON_SLAYER, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("dragon_slayer", 52.0f, 8.5f, 0.27f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.CATACLYSM_MAUL, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("cataclysm_maul", 36.0f, 30.5f, 0.34f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TITANBREAKER_AXE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("titanbreaker_axe", 32.0f, 26.5f, 0.36f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TWIN_ABYSS_BLADES, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("twin_abyss_blades", 24.0f, 6.0f, 0.55f),
                new WarriorWeaponRenderer.Look("twin_abyss_blades_off", 20.0f, 6.0f, 0.55f)));
        // Gauntlets are worn: the knuckles lead (1.5 pixels past the grip), the cuff runs back along the forearm.
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.BUBBLEBREAKER_GAUNTLETS, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("bubblebreaker_gauntlets", 2.0f, -2.0f, 0.75f, -3.5f),
                new WarriorWeaponRenderer.Look("bubblebreaker_gauntlets_off", 2.0f, -2.0f, 0.75f, -3.5f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.ROYAL_CHAKRAMS, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("royal_chakrams", 11.5f, 4.5f, 0.85f, 4.5f),
                new WarriorWeaponRenderer.Look("royal_chakrams_off", 11.5f, 4.5f, 0.85f, 4.5f))
                .whenAway(WarriorClient::chakramAway, null));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.SERPENT_CHAINBLADE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("serpent_chainblade", 33.0f, -6.0f, 0.42f, 15.0f))
                .whenAway(WarriorClient::chainAway,
                        new WarriorWeaponRenderer.Look("serpent_chainblade_handle", 10.0f, -6.0f, 0.9f, 0.5f))
                // At rest the blade sits docked on the handle, the chain wound away: a sickle, not a dangling rope.
                .restingAs(new WarriorWeaponRenderer.Look("serpent_chainblade_handle", CHAIN_DOCK_Z + 3.0f, -6.0f,
                        0.9f, 0.5f), "serpent_chainblade_head", CHAIN_DOCK_Z));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.ECLIPSE_SCYTHE, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("eclipse_scythe", 38.0f, 33.0f, 0.32f, 13.0f)));
        // Held by the middle: the model runs as far behind the grip as ahead of it.
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.QUADRUPLE_REAPER, new WarriorWeaponRenderer(
                new WarriorWeaponRenderer.Look("quadruple_reaper", 34.0f, 25.0f, 0.24f, 0.0f)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.WORLDSPLITTER_GREATBLADE,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("worldsplitter_greatblade", 53.0f, 28.0f,
                        0.27f, 22.0f)));
        // The hammer is drawn with its detailed model (its head animated, its Ocean Pressure gauge on the shaft);
        // the box model of the same name is its silhouette for ghosts and the slash anchors.
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TIDEBOUND_ARC,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("tidebound_arc", 48.0f, 21.0f,
                        0.34f, 17.0f)).detailed((holder, stack, matrices, consumers, light, tickDelta) ->
                        WarriorModels.drawArc(stack, matrices, consumers, light,
                                net.minecraft.client.render.OverlayTexture.DEFAULT_UV, tickDelta)));
        BuiltinItemRendererRegistry.INSTANCE.register(WarriorWeapons.TIDAL_BREAKER,
                new WarriorWeaponRenderer(new WarriorWeaponRenderer.Look("tidal_breaker", 45.0f, 36.5f, 0.27f, 18.0f))
                        .detailed(new TidalBreakerVisuals()));
        EntityRendererRegistry.register(WarriorWeapons.HARVEST_WISP, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(WarriorWeapons.RIFT, RiftRenderer::new);
        EntityRendererRegistry.register(WarriorWeapons.CHAKRAM, ChakramRenderer::new);
        EntityRendererRegistry.register(WarriorWeapons.CHAIN_BLADE, ChainBladeRenderer::new);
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
        TideStageReceiver.listen(TidalBreakerVisuals::onPayload);
        ClientTickEvents.END_CLIENT_TICK.register(TidalBreakerVisuals::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            WarriorAnimations.clear();
            TidalBreakerVisuals.reset();
            WarriorInput.reset();
            WarriorCameraShake.reset();
        });
    }
}
