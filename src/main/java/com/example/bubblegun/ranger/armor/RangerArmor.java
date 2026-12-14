package com.example.bubblegun.ranger.armor;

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

/**
 * Registry of the ranger armour: one armour material and four pieces per {@link RangerArmorTier}.
 */
public final class RangerArmor {

    private static final ArmorItem.Type[] PIECES = {
        ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS,
    };
    private static final float KNOCKBACK_RESISTANCE = 0.0f;

    /** Every piece, set by set, helmet to boots. */
    public static final List<Item> ALL;

    static {
        List<Item> pieces = new ArrayList<>();
        for (RangerArmorTier tier : RangerArmorTier.values()) {
            RegistryEntry<ArmorMaterial> material = registerMaterial(tier);
            for (ArmorItem.Type type : PIECES) {
                Item piece = new RangerArmorItem(material, tier, type,
                        new Item.Settings().maxDamage(type.getMaxDamage(tier.durabilityMultiplier())));
                pieces.add(Registry.register(Registries.ITEM,
                        Identifier.of(BubbleGunMod.MOD_ID, tier.id() + "_" + type.getName()), piece));
            }
        }
        ALL = Collections.unmodifiableList(pieces);
    }

    private RangerArmor() {
    }

    private static RegistryEntry<ArmorMaterial> registerMaterial(RangerArmorTier tier) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, tier.id());
        SoundEvent equipSound = tier.heavy() ? ModSounds.ARMOR_EQUIP_PLATE : ModSounds.ARMOR_EQUIP_FOAM;
        ArmorMaterial material = new ArmorMaterial(tier.defenseMap(), tier.enchantability(),
                Registries.SOUND_EVENT.getEntry(equipSound),
                () -> Ingredient.ofItems(tier.repairItem()), List.of(new ArmorMaterial.Layer(id)), tier.toughness(),
                KNOCKBACK_RESISTANCE);
        return Registry.registerReference(Registries.ARMOR_MATERIAL, id, material);
    }

    /** Registers the armour (via class loading) and starts the set bonus checks. */
    public static void initialize() {
        RangerSetBonus.initialize();
        BubbleGunMod.LOGGER.debug("Registered {} ranger armour pieces", ALL.size());
    }
}
