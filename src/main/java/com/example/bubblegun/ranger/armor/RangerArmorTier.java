package com.example.bubblegun.ranger.armor;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ranger.RangerItems;
import com.example.bubblegun.summoner.SummonerMaterials;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The six ranger armour sets, weakest first. Every piece adds ranged damage and ammunition efficiency; wearing a
 * whole set adds the set's own bonuses ({@link RangerSetBonus}): attribute bonuses as temporary modifiers, and the
 * rest (stronger elements, marks, cooldowns, extra bubbles) read by the ranger combat code.
 *
 * <p>Item ids are {@code <set>_helmet}, {@code _chestplate}, {@code _leggings}, {@code _boots}; worn textures
 * {@code textures/models/armor/<set>_layer_1.png} and {@code _layer_2.png}.
 */
public enum RangerArmorTier {
    /** Light starting gear: a little ranged damage and a quicker draw. */
    BUBBLE_RANGER(1, new int[] {1, 3, 4, 1}, 12, 0.0f, 12, () -> SummonerMaterials.BUBBLE_CRYSTAL, false,
            0.02, 0.0, List.of(bonus(ModAttributes.RANGED_DAMAGE, 0.05), bonus(ModAttributes.DRAW_SPEED, 0.15)),
            0, 0, 0.0f, 0.0f, 1.0f, false),
    /** Venom stronger, aim steadier, marked targets hurt more. */
    SERPENT_MARKSMAN(2, new int[] {2, 4, 5, 2}, 14, 0.0f, 18, () -> RangerItems.SERPENT_FANG, false,
            0.03, 0.02, List.of(bonus(ModAttributes.ACCURACY, 0.25)),
            0, 1, 0.10f, 0.0f, 1.0f, false),
    /** Frost stronger and longer, special attacks recover sooner. */
    FROSTFOAM_RANGER(3, new int[] {2, 5, 6, 2}, 15, 1.0f, 24, () -> RangerItems.FROST_CORE, false,
            0.04, 0.025, List.of(),
            1, 0, 0.0f, 0.0f, 0.8f, false),
    /** More critical hits, deeper piercing, heavier charged shots. */
    ABYSSAL_SNIPER(4, new int[] {3, 5, 7, 3}, 16, 2.0f, 30, () -> SummonerMaterials.ABYSSAL_GEL, false,
            0.05, 0.03, List.of(bonus(ModAttributes.RANGED_CRIT_CHANCE, 0.08),
                    bonus(ModAttributes.PROJECTILE_PENETRATION, 1.0), bonus(ModAttributes.CHARGED_SHOT_DAMAGE, 0.15)),
            0, 0, 0.0f, 0.0f, 1.0f, false),
    /** More ranged damage, stronger elements, more energy for charged shots. */
    DRACONIC_RANGER(5, new int[] {3, 6, 8, 3}, 15, 3.0f, 37, () -> SummonerMaterials.DRAGON_SCALE, true,
            0.06, 0.035, List.of(bonus(ModAttributes.RANGED_DAMAGE, 0.12),
                    bonus(ModAttributes.CHARGED_SHOT_DAMAGE, 0.10), bonus(ModAttributes.DRAW_SPEED, 0.10)),
            0, 0, 0.0f, 0.15f, 1.0f, false),
    /** The final set: more damage, quicker reloads, stronger special charges, and bubbles of its own. */
    CHAOTIC_SOVEREIGN(5, new int[] {3, 6, 8, 3}, 18, 3.0f, 40, () -> RangerItems.BUBBLE_SINGULARITY_CORE, true,
            0.07, 0.04, List.of(bonus(ModAttributes.RANGED_DAMAGE, 0.15), bonus(ModAttributes.RELOAD_SPEED, 0.25),
                    bonus(ModAttributes.SPECIAL_AMMO_DAMAGE, 0.20)),
            0, 0, 0.0f, 0.0f, 1.0f, true);

    /**
     * An attribute bonus of a whole set, added to the attribute's value.
     *
     * @param attribute which attribute
     * @param amount    how much
     */
    public record AttributeBonus(RegistryEntry<EntityAttribute> attribute, double amount) {
    }

    private final int stage;
    /** Defense of boots, leggings, chestplate and helmet, in vanilla order. */
    private final int[] defense;
    private final int enchantability;
    private final float toughness;
    private final int durabilityMultiplier;
    private final Supplier<Item> repairItem;
    private final boolean heavy;
    private final double pieceRangedDamage;
    private final double pieceAmmoEfficiency;
    private final List<AttributeBonus> setBonuses;
    private final int frostLevel;
    private final int venomLevel;
    private final float markedBonus;
    private final float elementalBonus;
    private final float specialCooldownScale;
    private final boolean extraBubbles;

    RangerArmorTier(int stage, int[] defense, int enchantability, float toughness, int durabilityMultiplier,
                    Supplier<Item> repairItem, boolean heavy, double pieceRangedDamage, double pieceAmmoEfficiency,
                    List<AttributeBonus> setBonuses, int frostLevel, int venomLevel, float markedBonus,
                    float elementalBonus, float specialCooldownScale, boolean extraBubbles) {
        this.stage = stage;
        this.defense = defense.clone();
        this.enchantability = enchantability;
        this.toughness = toughness;
        this.durabilityMultiplier = durabilityMultiplier;
        this.repairItem = repairItem;
        this.heavy = heavy;
        this.pieceRangedDamage = pieceRangedDamage;
        this.pieceAmmoEfficiency = pieceAmmoEfficiency;
        this.setBonuses = setBonuses;
        this.frostLevel = frostLevel;
        this.venomLevel = venomLevel;
        this.markedBonus = markedBonus;
        this.elementalBonus = elementalBonus;
        this.specialCooldownScale = specialCooldownScale;
        this.extraBubbles = extraBubbles;
    }

    private static AttributeBonus bonus(RegistryEntry<EntityAttribute> attribute, double amount) {
        return new AttributeBonus(attribute, amount);
    }

    /** The set's id ({@code bubble_ranger}...), the prefix of its item ids and textures. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Progression stage 1..5. */
    public int stage() {
        return stage;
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

    /** The material that repairs it at an anvil. */
    public Item repairItem() {
        return repairItem.get();
    }

    /** Whether it is heavy plate (equip sound) rather than light foam gear. */
    public boolean heavy() {
        return heavy;
    }

    /** Ranged damage every piece adds (0.02 = +2 %). */
    public double pieceRangedDamage() {
        return pieceRangedDamage;
    }

    /** Ammunition efficiency every piece adds (0.02 = 2 % chance to save a round). */
    public double pieceAmmoEfficiency() {
        return pieceAmmoEfficiency;
    }

    /** Attribute bonuses of the whole set. */
    public List<AttributeBonus> setBonuses() {
        return setBonuses;
    }

    /** Levels added to frost effects (slowness) of the wearer's shots; frost also lasts half as long again. */
    public int frostLevel() {
        return frostLevel;
    }

    /** Levels added to the soap venom of the wearer's shots. */
    public int venomLevel() {
        return venomLevel;
    }

    /** Extra damage of the wearer's shots on marked creatures (0.1 = +10 %). */
    public float markedBonus() {
        return markedBonus;
    }

    /** Extra damage of the wearer's elemental shots (0.15 = +15 %). */
    public float elementalBonus() {
        return elementalBonus;
    }

    /** Multiplier of the wearer's special attack cooldowns. */
    public float specialCooldownScale() {
        return specialCooldownScale;
    }

    /** Whether the set now and then fires homing bubbles of its own while the wearer fights. */
    public boolean extraBubbles() {
        return extraBubbles;
    }

    /** Translation key of the set's name. */
    public String translationKey() {
        return "armor_set.bubblegun." + id();
    }
}
