package com.example.bubblegun.armor;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Keeps one temporary attribute modifier of a player at a wanted value, for set bonuses.
 */
final class TemporaryModifiers {

    private TemporaryModifiers() {
    }

    /**
     * Makes the modifier with the given id have {@code value}; a value of 0 removes it. Compares with what the
     * player has right now, so a respawned player (with fresh attributes) gets the bonus back on the next check.
     */
    static void set(PlayerEntity player, RegistryEntry<EntityAttribute> attribute, Identifier id, double value,
                    EntityAttributeModifier.Operation operation) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) {
            return;
        }
        EntityAttributeModifier current = instance.getModifier(id);
        double currentValue = current == null ? 0.0 : current.value();
        if (currentValue == value) {
            return;
        }
        instance.removeModifier(id);
        if (value != 0.0) {
            instance.addTemporaryModifier(new EntityAttributeModifier(id, value, operation));
        }
    }
}
