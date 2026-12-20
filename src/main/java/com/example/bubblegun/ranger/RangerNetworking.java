package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.ImpactKind;
import com.example.bubblegun.ranger.core.RangerAction;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.net.RangerEventPayload;
import com.example.bubblegun.ranger.net.RangerImpactPayload;
import com.example.bubblegun.ranger.net.RangerInputPayload;
import com.example.bubblegun.ranger.net.RangerSpecialPayload;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The ranger's messages: registers the five payload types and hands players' inputs to {@link RangerCombat};
 * sends weapon events to the players who can see the shooter. Only the shooter's own state goes to the shooter
 * alone; events go to the players tracking them, and to the shooter too only when they could not have predicted
 * it ({@link RangerEvent#corrective()}). Projectile impacts go to the players who can see the projectile;
 * special attack stages to everyone who can see the shooter, the shooter too.
 */
public final class RangerNetworking {

    private RangerNetworking() {
    }

    /** Registers the payload types and the input receiver. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playC2S().register(RangerInputPayload.ID, RangerInputPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerStatePayload.ID, RangerStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerEventPayload.ID, RangerEventPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerImpactPayload.ID, RangerImpactPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RangerSpecialPayload.ID, RangerSpecialPayload.CODEC);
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

    /**
     * Sends a weapon event to everyone who can see the shooter and to the shooter too, marked as not predicted
     * ({@link RangerEventPayload#UNPREDICTED}): the effects showcase firing for a player.
     */
    public static void eventToAll(ServerPlayerEntity shooter, Item weapon, RangerEvent event, float power) {
        RangerEventPayload payload = new RangerEventPayload(shooter.getId(), Registries.ITEM.getRawId(weapon),
                event.ordinal(), power, RangerEventPayload.UNPREDICTED);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(shooter)) {
            if (viewer != shooter) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
        ServerPlayNetworking.send(shooter, payload);
    }

    /** Sends a weapon event of the weapon with id {@code weaponId}; nothing if there is no such weapon. */
    public static void event(ServerPlayerEntity shooter, String weaponId, RangerEvent event, float power,
                             int variant) {
        RangerWeaponItem weapon = RangerItems.weapon(weaponId);
        if (weapon != null) {
            event(shooter, weapon, event, power, variant);
        }
    }

    /**
     * Tells the players who can see a projectile what it just did, so they play that part of its look.
     *
     * @param direction its flight, or the surface's normal for a ricochet
     * @param target    the creature struck, or null
     * @param flags     {@link RangerImpactPayload#EXPLODED} and {@link RangerImpactPayload#SPLIT} combined
     */
    public static void impact(Entity projectile, ImpactKind kind, Vec3d at, Vec3d direction,
                              @Nullable LivingEntity target, int flags) {
        float size = target == null ? 0.0f : Math.max(target.getWidth(), target.getHeight());
        RangerImpactPayload payload = new RangerImpactPayload(projectile.getId(), kind.ordinal(), at.x, at.y, at.z,
                (float) direction.x, (float) direction.y, (float) direction.z, target == null ? -1 : target.getId(),
                size, flags);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(projectile)) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }

    /** Sends a stage of a special attack to everyone who can see the shooter, the shooter included. */
    public static void special(ServerPlayerEntity shooter, RangerSpecialPayload payload) {
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(shooter)) {
            if (viewer != shooter) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
        ServerPlayNetworking.send(shooter, payload);
    }

    /** Sends the shooter their own state. */
    public static void state(ServerPlayerEntity shooter, RangerStatePayload state) {
        ServerPlayNetworking.send(shooter, state);
    }
}
