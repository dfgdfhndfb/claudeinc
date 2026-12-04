package com.example.bubblegun.armor;

import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

import java.util.EnumMap;
import java.util.Map;

/**
 * The five summoner armour sets, weakest first. Every piece adds summon damage; from the second set on the
 * chestplate adds minion slots; wearing a whole set gives a set bonus on top.
 *
 * <p>The ids are shared with the textures and data written by {@code tools/generate_armor_assets.py}.
 */
public enum SummonerArmorTier {
    FOAM("foam", new int[] {1, 2, 3, 1}, 15, 0.0f, 5, Items.SLIME_BALL, 0.04, 0, 1, 0.0),
    JELLY("jelly", new int[] {2, 3, 4, 2}, 18, 0.0f, 12, Items.AMETHYST_SHARD, 0.06, 1, 1, 0.0),
    PEARL("pearl", new int[] {2, 5, 6, 2}, 20, 0.0f, 18, Items.PRISMARINE_SHARD, 0.08, 1, 1, 0.10),
    RAINBOW("rainbow", new int[] {3, 6, 8, 3}, 22, 1.0f, 28, Items.DIAMOND, 0.10, 1, 2, 0.0),
    BUBBLE_KING("bubble_king", new int[] {3, 6, 8, 3}, 25, 2.5f, 37, Items.ECHO_SHARD, 0.12, 2, 2, 0.15);

    private final String id;
    /** Defense of boots, leggings, chestplate and helmet, in vanilla order. */
    private final int[] defense;
    private final int enchantability;
    private final float toughness;
    private final int durabilityMultiplier;
    private final Item repairItem;
    private final double pieceSummonDamage;
    private final int chestMinionSlots;
    private final int setMinionSlots;
    private final double setSummonDamage;

    SummonerArmorTier(String id, int[] defense, int enchantability, float toughness, int durabilityMultiplier,
                      Item repairItem, double pieceSummonDamage, int chestMinionSlots, int setMinionSlots,
                      double setSummonDamage) {
        this.id = id;
        this.defense = defense.clone();
        this.enchantability = enchantability;
        this.toughness = toughness;
        this.durabilityMultiplier = durabilityMultiplier;
        this.repairItem = repairItem;
        this.pieceSummonDamage = pieceSummonDamage;
        this.chestMinionSlots = chestMinionSlots;
        this.setMinionSlots = setMinionSlots;
        this.setSummonDamage = setSummonDamage;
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

    public int durabilityMultiplier() {
        return durabilityMultiplier;
    }

    public Item repairItem() {
        return repairItem;
    }

    /** Summon damage every piece adds, as a fraction (0.04 = +4 %). */
    public double pieceSummonDamage() {
        return pieceSummonDamage;
    }

    /** Minion slots the chestplate adds. */
    public int chestMinionSlots() {
        return chestMinionSlots;
    }

    /** Minion slots added for wearing the whole set. */
    public int setMinionSlots() {
        return setMinionSlots;
    }

    /** Summon damage added for wearing the whole set, as a fraction. */
    public double setSummonDamage() {
        return setSummonDamage;
    }

    /** Translation key of the set's name. */
    public String translationKey() {
        return "armor_set.bubblegun." + id;
    }
}
