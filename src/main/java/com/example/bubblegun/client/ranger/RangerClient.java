package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.GeoItemRenderer;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.entity.RangerEntities;
import com.example.bubblegun.ranger.net.RangerEventPayload;
import com.example.bubblegun.ranger.net.RangerImpactPayload;
import com.example.bubblegun.ranger.net.RangerSpecialPayload;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * Client side of the ranger class: the weapons drawn with their models everywhere (third person, inventory,
 * ground) and in first person, the projectiles, fields and critters with their models and effects, the input and
 * its prediction, the view's aim and recoil, the HUD and the scope, tooltips, and the server's events and state.
 * Effects, sounds and animations of what the weapons do are played from {@link RangerEvent}s: the local player's from
 * prediction, everyone else's from {@link RangerEventPayload}.
 */
@Environment(EnvType.CLIENT)
public final class RangerClient {

    private static final RangerWeaponAnimator ANIMATOR = new RangerWeaponAnimator();

    private RangerClient() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        registerItemRenderers();
        EntityRendererRegistry.register(RangerEntities.PROJECTILE, RangerProjectileRenderer::new);
        EntityRendererRegistry.register(RangerEntities.FIELD, RangerFieldRenderer::new);
        EntityRendererRegistry.register(RangerEntities.CRITTER, RangerCritterRenderer::new);
        // The sea dragon is drawn by its attack's effects (RangerSpecialVfx) along its path, not as a model.
        EntityRendererRegistry.register(RangerEntities.LEVIATHAN, EmptyEntityRenderer::new);
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> RangerEntityFx.onLoad(entity));
        ClientEntityEvents.ENTITY_UNLOAD.register(RangerEntityFx::onUnload);
        RangerInput.register();
        RangerTooltips.register();
        ClientTickEvents.END_CLIENT_TICK.register(RangerClient::tick);
        HudRenderCallback.EVENT.register((context, counter) -> {
            RangerScope.render(context, counter);
            RangerHud.render(context, counter);
        });
        ClientPlayNetworking.registerGlobalReceiver(RangerStatePayload.ID,
                (payload, context) -> RangerInput.update(payload));
        ClientPlayNetworking.registerGlobalReceiver(RangerEventPayload.ID,
                (payload, context) -> onEvent(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(RangerImpactPayload.ID,
                (payload, context) -> RangerProjectileVfx.onImpact(context.client(), payload));
        ClientPlayNetworking.registerGlobalReceiver(RangerSpecialPayload.ID,
                (payload, context) -> RangerSpecialVfx.get().onStage(context.client(), payload));
        RangerSpecialVfx.register();
        TidebreakerBlast.register();
        TidebreakerDrawFx.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    /** Draws every ranger weapon of the roster with its model, wherever an item is shown. */
    private static void registerItemRenderers() {
        int missing = 0;
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            Item item = Registries.ITEM.get(Identifier.of(BubbleGunMod.MOD_ID, entry.id()));
            if (item == Items.AIR) {
                missing++;
                continue;
            }
            BuiltinItemRendererRegistry.INSTANCE.register(item, new GeoItemRenderer(RangerModels.model(entry.id()),
                    RangerModels.texture(entry.id()), null, ANIMATOR));
        }
        if (missing > 0) {
            BubbleGunMod.LOGGER.warn("Ranger: {} of {} weapons are not registered as items; they are not drawn",
                    missing, RangerRoster.ALL.size());
        }
    }

    private static void tick(MinecraftClient client) {
        RangerInput.tick(client);
        RangerView.tick(client);
        RangerAnimations.tick(client);
        RangerAudio.tick(client);
        RangerFx.tick(client);
        RangerShotLooks.tick(client);
        RangerEntityFx.tick(client);
        if (client.world == null || client.isPaused()) {
            return;
        }
        ClientPlayerEntity local = client.player;
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player == local) {
                continue;
            }
            RangerHeld.Weapon weapon = RangerHeld.held(player);
            if (weapon != null) {
                RangerFx.updateCharge(player, weapon, RangerAnimations.chargeProgress(player, 0.0f));
            }
        }
    }

    /** An event of some player's weapon from the server. */
    private static void onEvent(MinecraftClient client, RangerEventPayload payload) {
        RangerEvent event = RangerEvent.byIndex(payload.event());
        Entity shooter = client.world == null ? null : client.world.getEntityById(payload.shooter());
        RangerHeld.Weapon weapon = RangerHeld.byRawId(payload.weapon());
        if (event == null || shooter == null || weapon == null) {
            return;
        }
        float power = Float.isFinite(payload.power()) ? Math.max(0.0f, Math.min(1.0f, payload.power())) : 1.0f;
        ClientPlayerEntity player = client.player;
        if (shooter == player && payload.variant() != RangerEventPayload.UNPREDICTED) {
            if (RangerHeld.held(player) == weapon) {
                RangerInput.corrective(player, weapon, event, power, payload.variant());
            }
            return;
        }
        RangerAnimations.record(shooter, weapon, event, power, Math.max(0, payload.variant()),
                weapon.spec().reloadTicks());
        RangerAudio.play(shooter, weapon, event, power);
        RangerFx.play(shooter, weapon, event, power);
    }

    private static void reset() {
        RangerInput.reset();
        RangerView.reset();
        RangerAnimations.clear();
        RangerAudio.clear();
        RangerFx.clear();
        RangerEntityFx.clear();
        RangerShotLooks.clear();
    }
}
