package com.example.bubblegun.ranger;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Keeps one temporary (never saved) attribute modifier of a player at a wanted value: ranger set bonuses and the
 * slowdown while aiming or drawing.
 */
public final class RangerModifiers {

    private RangerModifiers() {
    }

    /**
     * Makes the modifier with this id have {@code value}; 0 removes it. Compares with what the player has right now,
     * so a respawned player (with fresh attributes) gets it back on the next call.
     */
    public static void set(PlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id, double value,
                           EntityAttributeModifier.Operation operation) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) {
            return;
        }
        EntityAttributeModifier current = instance.getModifier(id);
        double currentValue = current == null ? 0.0 : current.value();
        if (current != null && currentValue == value) {
            return;
        }
        if (current == null && value == 0.0) {
            return;
        }
        instance.removeModifier(id);
        if (value != 0.0) {
            instance.addTemporaryModifier(new EntityAttributeModifier(id, value, operation));
        }
    }
}
