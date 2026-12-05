package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WeaponSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * The warrior weapons and the entities their moves create.
 */
public final class WarriorWeapons {

    public static final Item ABYSSAL_GLAIVE = register(new WarriorWeaponItem(AbyssalGlaive.SPEC, new AbyssalGlaive(),
            WeaponSounds.register(AbyssalGlaive.SPEC.id()), Rarity.RARE, 16));

    /** The warrior weapons, in progression order, for the creative tab. */
    public static final List<Item> ALL = List.of(ABYSSAL_GLAIVE);

    public static final EntityType<AbyssalCrescentEntity> ABYSSAL_CRESCENT = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(BubbleGunMod.MOD_ID, "abyssal_crescent"),
            EntityType.Builder.<AbyssalCrescentEntity>create(AbyssalCrescentEntity::new, SpawnGroup.MISC)
                    .dimensions(0.5f, 0.5f)
                    .maxTrackingRange(6)
                    .trackingTickInterval(1)
                    .build("abyssal_crescent"));

    private WarriorWeapons() {
    }

    private static Item register(WarriorWeaponItem weapon) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, weapon.spec().id()), weapon);
    }

    /** Registers the weapons and entities (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered {} warrior weapons", ALL.size());
    }
}
