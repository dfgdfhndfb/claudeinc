package com.example.bubblegun.armor;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

import java.util.EnumMap;
import java.util.Map;

/**
 * The five warrior armour sets, weakest first: heavy foam-knight plate. Every piece adds melee damage and
 * knockback resistance; wearing a whole set adds more damage and attack speed on top (see
 * {@link WarriorSetBonus}). Warrior armour also empowers the Bubble Mop Spear, more for better sets (see
 * {@link com.example.bubblegun.mop.MopFury}).
 *
 * <p>The ids are shared with the assets written by {@code tools/generate_warrior_armor.py} (items, recipes, the
 * flat layers) and {@code tools/warrior_armor} (the draconic Bedrock models drawn in game, their animations and
 * effects; see {@code client.armor.WarriorArmorGeo}).
 */
public enum WarriorArmorTier {
    FOAM_SQUIRE("foam_squire", new int[] {2, 5, 6, 2}, 9, 0.0f, 0.0f, 15, Items.IRON_INGOT, 0.03, 0.05, 0.0,
            0.3f),
    BRASS_FROTH("brass_froth", new int[] {2, 5, 7, 2}, 12, 0.5f, 0.025f, 20, Items.COPPER_INGOT, 0.04, 0.08, 0.05,
            0.45f),
    GEYSER_GUARD("geyser_guard", new int[] {3, 6, 7, 3}, 15, 1.0f, 0.05f, 25, Items.GOLD_INGOT, 0.05, 0.10, 0.08,
            0.6f),
    DIAMOND_SURGE("diamond_surge", new int[] {3, 6, 8, 3}, 10, 2.0f, 0.05f, 33, Items.DIAMOND, 0.06, 0.12, 0.10,
            0.8f),
    TSUNAMI_LORD("tsunami_lord", new int[] {3, 6, 8, 3}, 15, 3.0f, 0.1f, 37, Items.NETHERITE_INGOT, 0.08, 0.15,
            0.15, 1.0f);

    private final String id;
    /** Defense of boots, leggings, chestplate and helmet, in vanilla order. */
    private final int[] defense;
    private final int enchantability;
    private final float toughness;
    private final float knockbackResistance;
    private final int durabilityMultiplier;
    private final Item repairItem;
    private final double pieceAttackDamage;
    private final double setAttackDamage;
    private final double setAttackSpeed;
    private final float mopFury;

    WarriorArmorTier(String id, int[] defense, int enchantability, float toughness, float knockbackResistance,
                     int durabilityMultiplier, Item repairItem, double pieceAttackDamage, double setAttackDamage,
                     double setAttackSpeed, float mopFury) {
        this.id = id;
        this.defense = defense.clone();
        this.enchantability = enchantability;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
        this.durabilityMultiplier = durabilityMultiplier;
        this.repairItem = repairItem;
        this.pieceAttackDamage = pieceAttackDamage;
        this.setAttackDamage = setAttackDamage;
        this.setAttackSpeed = setAttackSpeed;
        this.mopFury = mopFury;
    }

    public String id() {
        return id;
    }

    /** Defense per armour piece, for the armour material. */
    public Map<ArmorItem.Type, Integer> defenseMap() {
        Map<ArmorItem.Type, Integer> map = new EnumMap<>(ArmorItem.Type.class);
        map.put(ArmorItem.Type.BOOTS, defense[0]);
        map.put(ArmorItem.Type.LEGGINGS, defense[1]);
        map.put(ArmorItem.Type.CHESTPLATE, defense[2]);
        map.put(ArmorItem.Type.HELMET, defense[3]);
        map.put(ArmorItem.Type.BODY, defense[2]);
        return map;
    }

    public int enchantability() {
        return enchantability;
    }

    public float toughness() {
        return toughness;
    }

    /** Knockback resistance of every piece (vanilla scale: 0.1 = 10 %). */
    public float knockbackResistance() {
        return knockbackResistance;
    }

    public int durabilityMultiplier() {
        return durabilityMultiplier;
    }

    public Item repairItem() {
        return repairItem;
    }

    /** Melee damage every piece adds, as a fraction of the total (0.03 = +3 %). */
    public double pieceAttackDamage() {
        return pieceAttackDamage;
    }

    /** Melee damage added for wearing the whole set, as a fraction of the total. */
    public double setAttackDamage() {
        return setAttackDamage;
    }

    /** Attack speed added for wearing the whole set, as a fraction. */
    public double setAttackSpeed() {
        return setAttackSpeed;
    }

    /** How strongly four pieces of this set empower the mop (see {@link com.example.bubblegun.mop.MopFury}). */
    public float mopFury() {
        return mopFury;
    }

    /** Translation key of the set's name. */
    public String translationKey() {
        return "armor_set.bubblegun." + id;
    }
}
