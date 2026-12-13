package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.ProjectileTraits;

import java.util.Map;

/**
 * Which weapon has which mechanic beyond its traits. Weapons not listed (most of them: their marks, fields,
 * splits, chains and critters are all in their traits) get {@link RangerAbility#NONE}.
 */
public final class RangerAbilities {

    private static final Map<String, RangerAbility> BY_WEAPON = Map.ofEntries(
            Map.entry("bubble_revolver", new CounterAbilities.Revolver()),
            Map.entry("mimic_maw", new CounterAbilities.MimicMaw()),
            Map.entry("hivebreaker", new CounterAbilities.Hivebreaker()),
            Map.entry("frostline", new StreakAbilities.Frostline()),
            Map.entry("emberstorm", new StreakAbilities.Emberstorm()),
            Map.entry("serpent_assault_rifle", new StreakAbilities.SerpentVenom()),
            Map.entry("draconic_assault", new PowerAbilities.DraconicAssault()),
            Map.entry("chaotic_bubble_rifle", new PowerAbilities.ChaoticRifle()),
            // The specials: the weapon's fully charged shot at once.
            Map.entry("draconic_annihilator", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.NONE, 3, 10.0f, 1.0f)),
            Map.entry("bubble_singularity_bow", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.NONE, 1, 0.0f, 1.0f)),
            Map.entry("draconic_cataclysm", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.NONE, 3, 14.0f, 1.0f)),
            Map.entry("sovereign_handcannon", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.NONE, 1, 0.0f, 1.0f)),
            Map.entry("draconic_obliterator", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.builder().pierce(64, 0.0f).build(), 1, 0.0f, 1.5f)),
            Map.entry("bubble_singularity_cannon", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.NONE, 1, 0.0f, 1.0f)));

    private RangerAbilities() {
    }

    /** The mechanic of the weapon with this id. */
    public static RangerAbility of(String weaponId) {
        return BY_WEAPON.getOrDefault(weaponId, RangerAbility.NONE);
    }
}
