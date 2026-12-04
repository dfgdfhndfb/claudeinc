package com.example.bubblegun.armor;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry of the summoner armour: one armour material and four pieces per {@link SummonerArmorTier}.
 * The worn textures are {@code textures/models/armor/<tier>_layer_1.png} and {@code _layer_2.png}.
 */
public final class ModArmor {

    private static final ArmorItem.Type[] PIECES = {
        ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS,
    };
    private static final float KNOCKBACK_RESISTANCE = 0.0f;

    private static final List<Item> ALL = new ArrayList<>();

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            RegistryEntry<ArmorMaterial> material = registerMaterial(tier);
            for (ArmorItem.Type type : PIECES) {
                Item item = Registry.register(Registries.ITEM,
                        Identifier.of(BubbleGunMod.MOD_ID, tier.id() + "_" + type.getName()),
                        new SummonerArmorItem(material, tier, type, new Item.Settings()
                                .maxDamage(type.getMaxDamage(tier.durabilityMultiplier()))));
                ALL.add(item);
            }
        }
    }

    private ModArmor() {
    }

    private static RegistryEntry<ArmorMaterial> registerMaterial(SummonerArmorTier tier) {
        Identifier id = Identifier.of(BubbleGunMod.MOD_ID, tier.id());
        ArmorMaterial material = new ArmorMaterial(tier.defenseMap(), tier.enchantability(),
                SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, () -> Ingredient.ofItems(tier.repairItem()),
                List.of(new ArmorMaterial.Layer(id)), tier.toughness(), KNOCKBACK_RESISTANCE);
        return Registry.registerReference(Registries.ARMOR_MATERIAL, id, material);
    }

    /** All summoner armour items, set by set, helmet to boots. */
    public static List<Item> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** Registers the armour (via class loading) and starts the set bonus checks. */
    public static void initialize() {
        SummonerSetBonus.initialize();
        BubbleGunMod.LOGGER.debug("Registered {} summoner armour pieces", ALL.size());
    }
}
