package com.example.bubblegun.accessory;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Makes accessories work: twice a second, the attribute modifiers of every accessory worn in the equipment slots
 * of the first accessory bag a player carries are applied to the player (whatever vanilla equipment slot the
 * modifiers name), and the ones of accessories taken off are removed again.
 */
public final class AccessoryEffects {

    private static final int CHECK_INTERVAL_TICKS = 10;

    /** Modifier ids applied per player, with their attribute, so they can be removed later. */
    private static final Map<UUID, Map<Identifier, RegistryEntry<EntityAttribute>>> APPLIED = new HashMap<>();

    private AccessoryEffects() {
    }

    /** Starts the checks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(AccessoryEffects::onServerTick);
    }

    /** A modifier one accessory wants on the player. */
    private record Wanted(RegistryEntry<EntityAttribute> attribute, EntityAttributeModifier modifier) {
    }

    private static void onServerTick(MinecraftServer server) {
        if (server.getTicks() % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        APPLIED.keySet().removeIf(id -> server.getPlayerManager().getPlayer(id) == null);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            update(player);
        }
    }

    private static void update(PlayerEntity player) {
        Map<Identifier, Wanted> wanted = wantedModifiers(player);
        Map<Identifier, RegistryEntry<EntityAttribute>> applied =
                APPLIED.computeIfAbsent(player.getUuid(), id -> new HashMap<>());

        applied.entrySet().removeIf(entry -> {
            if (wanted.containsKey(entry.getKey())) {
                return false;
            }
            EntityAttributeInstance instance = player.getAttributeInstance(entry.getValue());
            if (instance != null) {
                instance.removeModifier(entry.getKey());
            }
            return true;
        });
        for (Map.Entry<Identifier, Wanted> entry : wanted.entrySet()) {
            EntityAttributeInstance instance = player.getAttributeInstance(entry.getValue().attribute());
            if (instance == null) {
                continue;
            }
            EntityAttributeModifier current = instance.getModifier(entry.getKey());
            if (current == null || !current.equals(entry.getValue().modifier())) {
                instance.removeModifier(entry.getKey());
                instance.addTemporaryModifier(entry.getValue().modifier());
            }
            applied.put(entry.getKey(), entry.getValue().attribute());
        }
    }

    /** Modifiers of the accessories worn in the first bag the player carries, keyed by a per-slot id. */
    private static Map<Identifier, Wanted> wantedModifiers(PlayerEntity player) {
        Map<Identifier, Wanted> wanted = new HashMap<>();
        ItemStack bag = firstBag(player.getInventory());
        if (bag.isEmpty()) {
            return wanted;
        }
        List<ItemStack> worn = AccessoryBagItem.equipped(bag);
        for (int slot = 0; slot < worn.size(); slot++) {
            ItemStack accessory = worn.get(slot);
            if (accessory.isEmpty()) {
                continue;
            }
            AttributeModifiersComponent modifiers = accessory.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                    AttributeModifiersComponent.DEFAULT);
            if (modifiers.modifiers().isEmpty()) {
                modifiers = accessory.getItem().getAttributeModifiers();
            }
            for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
                EntityAttributeModifier original = entry.modifier();
                Identifier id = Identifier.of(BubbleGunMod.MOD_ID, "accessory/" + slot + "/"
                        + original.id().getNamespace() + "/" + original.id().getPath());
                wanted.put(id, new Wanted(entry.attribute(),
                        new EntityAttributeModifier(id, original.value(), original.operation())));
            }
        }
        return wanted;
    }

    /** The accessories the player wears in the first bag they carry; empty if they carry none. */
    public static List<ItemStack> worn(PlayerEntity player) {
        ItemStack bag = firstBag(player.getInventory());
        if (bag.isEmpty()) {
            return List.of();
        }
        return AccessoryBagItem.equipped(bag).stream().filter(stack -> !stack.isEmpty()).toList();
    }

    /** Whether the player wears an accessory of this item in their accessory bag. */
    public static boolean isWorn(PlayerEntity player, Item accessory) {
        return worn(player).stream().anyMatch(stack -> stack.isOf(accessory));
    }

    private static ItemStack firstBag(PlayerInventory inventory) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() instanceof AccessoryBagItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
