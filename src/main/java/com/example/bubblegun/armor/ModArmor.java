package com.example.bubblegun.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModSounds;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Registry of the class armour: one armour material and four pieces per {@link SummonerArmorTier} and per
 * {@link WarriorArmorTier}. The worn textures are {@code textures/models/armor/<tier>_layer_1.png} and
 * {@code _layer_2.png}.
 */
public final class ModArmor {

    private static final ArmorItem.Type[] PIECES = {
        ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS,
    };
    private static final float KNOCKBACK_RESISTANCE = 0.0f;

    private static final List<Item> ALL = new ArrayList<>();
    private static final List<Item> WARRIOR = new ArrayList<>();

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            RegistryEntry<ArmorMaterial> material = registerMaterial(tier.id(), tier.defenseMap(),
                    tier.enchantability(), tier.repairItem(), tier.toughness(), KNOCKBACK_RESISTANCE,
                    ModSounds.ARMOR_EQUIP_FOAM);
            for (ArmorItem.Type type : PIECES) {
                ALL.add(registerPiece(tier.id(), type, new SummonerArmorItem(material, tier, type,
                        new Item.Settings().maxDamage(type.getMaxDamage(tier.durabilityMultiplier())))));
            }
        }
        for (WarriorArmorTier tier : WarriorArmorTier.values()) {
            RegistryEntry<ArmorMaterial> material = registerMaterial(tier.id(), tier.defenseMap(),
                    tier.enchantability(), tier.repairItem(), tier.toughness(), tier.knockbackResistance(),
                    ModSounds.ARMOR_EQUIP_PLATE);
            for (ArmorItem.Type type : PIECES) {
                WARRIOR.add(registerPiece(tier.id(), type, new WarriorArmorItem(material, tier, type,
                        new Item.Settings().maxDamage(type.getMaxDamage(tier.durabilityMultiplier())))));
            }
        }
    }

    private ModArmor() {
    }

    private static Item registerPiece(String setId, ArmorItem.Type type, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(BubbleGunMod.MOD_ID, setId + "_" + type.getName()),
                item);
    }

    private static RegistryEntry<ArmorMaterial> registerMaterial(String setId, Map<ArmorItem.Type, Integer> defense,
                                                                 int enchantability, Item repairItem,
                                                                 float toughness, float knockbackResistance,
                                                                 SoundEvent equipSound) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, setId);
        ArmorMaterial material = new ArmorMaterial(defense, enchantability,
                Registries.SOUND_EVENT.getEntry(equipSound),
                () -> Ingredient.ofItems(repairItem), List.of(new ArmorMaterial.Layer(id)), toughness,
                knockbackResistance);
        return Registry.registerReference(Registries.ARMOR_MATERIAL, id, material);
    }

    /** All summoner armour items, set by set, helmet to boots. */
    public static List<Item> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** All warrior armour items, set by set, helmet to boots. */
    public static List<Item> warrior() {
        return Collections.unmodifiableList(WARRIOR);
    }

    /** Registers the armour (via class loading) and starts the set bonus checks. */
    public static void initialize() {
        SummonerSetBonus.initialize();
        WarriorSetBonus.initialize();
        BubbleGunMod.LOGGER.debug("Registered {} summoner and {} warrior armour pieces", ALL.size(), WARRIOR.size());
    }
}
