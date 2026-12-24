package com.example.bubblegun.ranger.ability;

import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;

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
            // The cinematic specials (docs/ranger/VFX.md section 6).
            Map.entry("draconic_annihilator", new CinematicSpecial(SpecialKind.PHOENIX_FUGA)),
            Map.entry("bubble_singularity_bow", new CinematicSpecial(SpecialKind.PURPLE_COLLAPSE)),
            Map.entry("draconic_cataclysm", new CinematicSpecial(SpecialKind.BUBBLE_ARMAGEDDON)),
            Map.entry("sovereign_handcannon", new CinematicSpecial(SpecialKind.GATE_OF_BUBBLES)),
            Map.entry("bubble_singularity_cannon", new CinematicSpecial(SpecialKind.INFINITY_BUBBLE)),
            // Leviathan Tide at full draw, and the hooks other systems may change its arrows through.
            Map.entry("divine_tidebreaker", new TidebreakerAbility()),
            // The weapon's fully charged shot at once, piercing everything in its way.
            Map.entry("draconic_obliterator", new PowerAbilities.ChargedSpecial(
                    ProjectileTraits.builder().pierce(64, 0.0f).build(), 1, 0.0f, 1.5f)));

    private RangerAbilities() {
    }

    /** The mechanic of the weapon with this id. */
    public static RangerAbility of(String weaponId) {
        return BY_WEAPON.getOrDefault(weaponId, RangerAbility.NONE);
    }
}
