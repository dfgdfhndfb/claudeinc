package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.visual.WeaponVisuals;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The combat look ({@link WeaponVisuals.Look}) of every ranger weapon: its two colours (from its design: the
 * colour of its energy, then of its trim), so the shared hit, crit and kill effects match it. Mythic and Supreme
 * weapons shimmer with the whole rainbow. {@link WeaponVisuals} asks here for ranger weapons.
 */
public final class RangerLooks {

    private static final Map<String, int[]> COLORS = Map.ofEntries(
            Map.entry("bubblewood_bow", new int[] {0x9FE8FF, 0xC9A26B}),
            Map.entry("serpent_longbow", new int[] {0x40E8D8, 0x2E9C7A}),
            Map.entry("rainbow_recurve", new int[] {0xFF9FE0, 0x9FDCFF}),
            Map.entry("frostfoam_bow", new int[] {0xBFEFFF, 0xC4CEDE}),
            Map.entry("ember_bubble_bow", new int[] {0xFF7A2E, 0xFFC84A}),
            Map.entry("hydra_splitter", new int[] {0x5AF5B0, 0x3A5AE8}),
            Map.entry("abyssal_eclipse_bow", new int[] {0x9A4BE0, 0x40E8D8}),
            Map.entry("celestial_starbow", new int[] {0xFFE38A, 0xFFFFFF}),
            Map.entry("draconic_annihilator", new int[] {0xFF4A2E, 0xFFD45A}),
            Map.entry("bubble_singularity_bow", new int[] {0xFFD45A, 0x2A3A9E}),
            Map.entry("divine_tidebreaker", new int[] {0x3FE6E0, 0x7A4BFF}),
            Map.entry("foam_repeater", new int[] {0xF4F8FC, 0x5ADCEB}),
            Map.entry("twinshot_crossbow", new int[] {0x5ADCEB, 0xFF9632}),
            Map.entry("hydra_crossbow", new int[] {0x5AF5B0, 0x2E7C5A}),
            Map.entry("bubble_harpoon", new int[] {0x8FD8FF, 0x6E7C8C}),
            Map.entry("frostbite_launcher", new int[] {0x9FDCFF, 0x3A5AE8}),
            Map.entry("explosive_foam_crossbow", new int[] {0xFF9632, 0xFFE8BA}),
            Map.entry("chain_reaper", new int[] {0xAA64EB, 0x3C3C4A}),
            Map.entry("phantom_bolt", new int[] {0xC8F0FF, 0x9AB8FF}),
            Map.entry("bubble_beast_launcher", new int[] {0xFFC4D6, 0x5ADCEB}),
            Map.entry("draconic_cataclysm", new int[] {0xFF4A2E, 0xFFD45A}),
            Map.entry("soapshot", new int[] {0x5ADCEB, 0xF4F8FC}),
            Map.entry("bubble_revolver", new int[] {0xC4CEDE, 0x5ADCEB}),
            Map.entry("double_trouble", new int[] {0xFF9632, 0x5ADCEB}),
            Map.entry("foamstorm", new int[] {0xF4F8FC, 0x40E8D8}),
            Map.entry("venom_popper", new int[] {0x7CE05A, 0x9A4BE0}),
            Map.entry("magma_pop", new int[] {0xFF5A2E, 0xFFB03A}),
            Map.entry("portal_pistol", new int[] {0x6A7CFF, 0x9A4BE0}),
            Map.entry("jellyfish_blaster", new int[] {0x8FD8FF, 0xFF9FE0}),
            Map.entry("mimic_maw", new int[] {0xFF6A8A, 0x5ADCEB}),
            Map.entry("sovereign_handcannon", new int[] {0xFFD45A, 0x2A3A9E}),
            Map.entry("bubble_carbine", new int[] {0x5ADCEB, 0xC4CEDE}),
            Map.entry("foamstorm_ar", new int[] {0xF4F8FC, 0x5ADCEB}),
            Map.entry("serpent_assault_rifle", new int[] {0x40E8D8, 0x7CE05A}),
            Map.entry("frostline", new int[] {0xBFEFFF, 0xF4F8FC}),
            Map.entry("emberstorm", new int[] {0xFF7A2E, 0xFFD45A}),
            Map.entry("tri_bubble_rifle", new int[] {0x5ADCEB, 0xFF9FE0}),
            Map.entry("arc_jelly_rifle", new int[] {0xAA64EB, 0x8FD8FF}),
            Map.entry("hivebreaker", new int[] {0xFFC84A, 0x5ADCEB}),
            Map.entry("draconic_assault", new int[] {0xFF4A2E, 0x3C3C4A}),
            Map.entry("chaotic_bubble_rifle", new int[] {0x9A4BE0, 0xFF9FE0}),
            Map.entry("pearlshot", new int[] {0xF4F0FF, 0xC4CEDE}),
            Map.entry("frostbite_sniper", new int[] {0x9FDCFF, 0xF4F8FC}),
            Map.entry("venom_longshot", new int[] {0x7CE05A, 0x9A4BE0}),
            Map.entry("bubble_rail", new int[] {0x5ADCEB, 0xFFFFFF}),
            Map.entry("portal_piercer", new int[] {0x6A7CFF, 0xAA64EB}),
            Map.entry("celestial_longbow_rifle", new int[] {0xFFE38A, 0xFFFFFF}),
            Map.entry("abyssal_executioner", new int[] {0x9A4BE0, 0xB8BCD0}),
            Map.entry("draconic_obliterator", new int[] {0xFF4A2E, 0xFFD45A}),
            Map.entry("timebreaker", new int[] {0xFFD45A, 0x2A3A9E}),
            Map.entry("bubble_singularity_cannon", new int[] {0xFFD45A, 0x9A4BE0}));

    private static final Map<String, WeaponVisuals.Look> LOOKS = buildLooks();

    private RangerLooks() {
    }

    private static Map<String, WeaponVisuals.Look> buildLooks() {
        Map<String, WeaponVisuals.Look> looks = new HashMap<>();
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            int[] colors = COLORS.get(entry.id());
            if (colors == null) {
                throw new IllegalStateException("ranger weapon " + entry.id() + " has no colours in RangerLooks");
            }
            boolean legendary = entry.rarity() == RangerRarity.MYTHIC || entry.rarity() == RangerRarity.SUPREME;
            looks.put(entry.id(), new WeaponVisuals.Look(WeaponVisuals.Family.BUBBLE, colors[0], colors[1],
                    legendary));
        }
        return Map.copyOf(looks);
    }

    /** The look of the ranger weapon with this id (without the namespace), or {@code null} for anything else. */
    @Nullable
    public static WeaponVisuals.Look of(String id) {
        return LOOKS.get(id);
    }
}
