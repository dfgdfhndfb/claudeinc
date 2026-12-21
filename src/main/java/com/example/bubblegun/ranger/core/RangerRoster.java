package com.example.bubblegun.ranger.core;

import java.util.List;
import java.util.Optional;

/**
 * The fifty ranger weapons: their ids, kinds, rarities and progression stages. This list is the contract every
 * part of the class builds on (items, specs, models, animations, sounds, recipes, icons); add a weapon here first.
 */
public final class RangerRoster {

    /**
     * One weapon.
     *
     * @param id       item id under the mod's namespace, also the name of its model, texture and animation files
     * @param category its kind
     * @param rarity   its rarity
     * @param stage    progression stage 1..5
     * @param order    its place within its category, 1 (first found) to 10 (the category's final weapon); the
     *                 legendary Divine Tidebreaker stands beyond the bows' line as 11
     */
    public record Entry(String id, WeaponCategory category, RangerRarity rarity, int stage, int order) {
    }

    /** Every weapon (fifty, plus the legendary Divine Tidebreaker), by category (bows, crossbows, pistols, rifles, sniper rifles), each in progression order. */
    public static final List<Entry> ALL = List.of(
            new Entry("bubblewood_bow", WeaponCategory.BOW, RangerRarity.COMMON, 1, 1),
            new Entry("serpent_longbow", WeaponCategory.BOW, RangerRarity.UNCOMMON, 1, 2),
            new Entry("rainbow_recurve", WeaponCategory.BOW, RangerRarity.UNCOMMON, 2, 3),
            new Entry("frostfoam_bow", WeaponCategory.BOW, RangerRarity.RARE, 2, 4),
            new Entry("ember_bubble_bow", WeaponCategory.BOW, RangerRarity.RARE, 3, 5),
            new Entry("hydra_splitter", WeaponCategory.BOW, RangerRarity.EPIC, 3, 6),
            new Entry("abyssal_eclipse_bow", WeaponCategory.BOW, RangerRarity.EPIC, 4, 7),
            new Entry("celestial_starbow", WeaponCategory.BOW, RangerRarity.LEGENDARY, 4, 8),
            new Entry("draconic_annihilator", WeaponCategory.BOW, RangerRarity.MYTHIC, 5, 9),
            new Entry("bubble_singularity_bow", WeaponCategory.BOW, RangerRarity.SUPREME, 5, 10),
            new Entry("divine_tidebreaker", WeaponCategory.BOW, RangerRarity.SUPREME, 5, 11),
            new Entry("foam_repeater", WeaponCategory.CROSSBOW, RangerRarity.COMMON, 1, 1),
            new Entry("twinshot_crossbow", WeaponCategory.CROSSBOW, RangerRarity.UNCOMMON, 1, 2),
            new Entry("hydra_crossbow", WeaponCategory.CROSSBOW, RangerRarity.UNCOMMON, 2, 3),
            new Entry("bubble_harpoon", WeaponCategory.CROSSBOW, RangerRarity.RARE, 2, 4),
            new Entry("frostbite_launcher", WeaponCategory.CROSSBOW, RangerRarity.RARE, 3, 5),
            new Entry("explosive_foam_crossbow", WeaponCategory.CROSSBOW, RangerRarity.EPIC, 3, 6),
            new Entry("chain_reaper", WeaponCategory.CROSSBOW, RangerRarity.EPIC, 4, 7),
            new Entry("phantom_bolt", WeaponCategory.CROSSBOW, RangerRarity.LEGENDARY, 4, 8),
            new Entry("bubble_beast_launcher", WeaponCategory.CROSSBOW, RangerRarity.MYTHIC, 5, 9),
            new Entry("draconic_cataclysm", WeaponCategory.CROSSBOW, RangerRarity.SUPREME, 5, 10),
            new Entry("soapshot", WeaponCategory.PISTOL, RangerRarity.COMMON, 1, 1),
            new Entry("bubble_revolver", WeaponCategory.PISTOL, RangerRarity.UNCOMMON, 1, 2),
            new Entry("double_trouble", WeaponCategory.PISTOL, RangerRarity.UNCOMMON, 2, 3),
            new Entry("foamstorm", WeaponCategory.PISTOL, RangerRarity.RARE, 2, 4),
            new Entry("venom_popper", WeaponCategory.PISTOL, RangerRarity.RARE, 3, 5),
            new Entry("magma_pop", WeaponCategory.PISTOL, RangerRarity.EPIC, 3, 6),
            new Entry("portal_pistol", WeaponCategory.PISTOL, RangerRarity.EPIC, 4, 7),
            new Entry("jellyfish_blaster", WeaponCategory.PISTOL, RangerRarity.LEGENDARY, 4, 8),
            new Entry("mimic_maw", WeaponCategory.PISTOL, RangerRarity.MYTHIC, 5, 9),
            new Entry("sovereign_handcannon", WeaponCategory.PISTOL, RangerRarity.SUPREME, 5, 10),
            new Entry("bubble_carbine", WeaponCategory.RIFLE, RangerRarity.COMMON, 1, 1),
            new Entry("foamstorm_ar", WeaponCategory.RIFLE, RangerRarity.UNCOMMON, 1, 2),
            new Entry("serpent_assault_rifle", WeaponCategory.RIFLE, RangerRarity.UNCOMMON, 2, 3),
            new Entry("frostline", WeaponCategory.RIFLE, RangerRarity.RARE, 2, 4),
            new Entry("emberstorm", WeaponCategory.RIFLE, RangerRarity.RARE, 3, 5),
            new Entry("tri_bubble_rifle", WeaponCategory.RIFLE, RangerRarity.EPIC, 3, 6),
            new Entry("arc_jelly_rifle", WeaponCategory.RIFLE, RangerRarity.EPIC, 4, 7),
            new Entry("hivebreaker", WeaponCategory.RIFLE, RangerRarity.LEGENDARY, 4, 8),
            new Entry("draconic_assault", WeaponCategory.RIFLE, RangerRarity.MYTHIC, 5, 9),
            new Entry("chaotic_bubble_rifle", WeaponCategory.RIFLE, RangerRarity.SUPREME, 5, 10),
            new Entry("pearlshot", WeaponCategory.SNIPER, RangerRarity.COMMON, 1, 1),
            new Entry("frostbite_sniper", WeaponCategory.SNIPER, RangerRarity.UNCOMMON, 1, 2),
            new Entry("venom_longshot", WeaponCategory.SNIPER, RangerRarity.UNCOMMON, 2, 3),
            new Entry("bubble_rail", WeaponCategory.SNIPER, RangerRarity.RARE, 2, 4),
            new Entry("portal_piercer", WeaponCategory.SNIPER, RangerRarity.RARE, 3, 5),
            new Entry("celestial_longbow_rifle", WeaponCategory.SNIPER, RangerRarity.EPIC, 3, 6),
            new Entry("abyssal_executioner", WeaponCategory.SNIPER, RangerRarity.EPIC, 4, 7),
            new Entry("draconic_obliterator", WeaponCategory.SNIPER, RangerRarity.LEGENDARY, 4, 8),
            new Entry("timebreaker", WeaponCategory.SNIPER, RangerRarity.MYTHIC, 5, 9),
            new Entry("bubble_singularity_cannon", WeaponCategory.SNIPER, RangerRarity.SUPREME, 5, 10));

    private RangerRoster() {
    }

    /** The weapon with this id. */
    public static Optional<Entry> find(String id) {
        return ALL.stream().filter(entry -> entry.id().equals(id)).findFirst();
    }

    /** The weapons of one category, in progression order. */
    public static List<Entry> of(WeaponCategory category) {
        return ALL.stream().filter(entry -> entry.category() == category).toList();
    }
}
