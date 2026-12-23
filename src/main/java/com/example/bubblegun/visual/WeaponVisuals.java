package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.RangerLooks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The look of every weapon of the mod in combat: its family (how its hits, trails and kills look) and its two
 * colours. The colours follow the weapon's own model and trail so its sparks match what it is made of. Shared by
 * the server (impacts, crits, kills, summons) and the client (trails, equipping).
 */
public final class WeaponVisuals {

    /** How a weapon's effects look. */
    public enum Family {
        /** Edged weapons: thin streaks and sparks. */
        BLADE,
        /** Crushing weapons: rings of force and puffs. */
        BLUNT,
        /** Staffs and summoning items: motes and runes. */
        MAGIC,
        /** Bubble shooters and blowers: bubbles. */
        BUBBLE,
        /** Soap and foam weapons: flakes and droplets. */
        FOAM
    }

    /**
     * One weapon's look.
     *
     * @param family    how its effects look
     * @param accent    its main colour (0xRRGGBB)
     * @param secondary its second colour, for variety
     * @param legendary whether it is a legendary weapon (its effects shimmer with the whole rainbow)
     */
    public record Look(Family family, int accent, int secondary, boolean legendary) {

        /** The look of an ordinary (not legendary) weapon. */
        public Look(Family family, int accent, int secondary) {
            this(family, accent, secondary, false);
        }
    }

    private static final Map<String, Look> BY_ID = Map.ofEntries(
            // Tools of the bubble and soap arsenal.
            Map.entry("bubble_gun", new Look(Family.BUBBLE, VisualPalette.BUBBLE_ENERGY, VisualPalette.PASTEL_PINK)),
            Map.entry("bubble_blower", new Look(Family.BUBBLE, VisualPalette.PASTEL_SKY, VisualPalette.PASTEL_PINK)),
            Map.entry("soap_grenade", new Look(Family.FOAM, VisualPalette.PASTEL_MINT, VisualPalette.FOAM_WHITE)),
            Map.entry("bubble_mop", new Look(Family.FOAM, VisualPalette.TURQUOISE, VisualPalette.FOAM_WHITE)),
            // Summoning items.
            Map.entry("jellyfish_staff", new Look(Family.MAGIC, 0x8FE8FF, 0xFF9FE0)),
            Map.entry("slug_bell", new Look(Family.MAGIC, VisualPalette.PASTEL_MINT, 0xC8F08C)),
            Map.entry("bubble_wand", new Look(Family.MAGIC, VisualPalette.BUBBLE_ENERGY, VisualPalette.PASTEL_SKY)),
            Map.entry("foam_bell", new Look(Family.MAGIC, VisualPalette.FOAM_WHITE, VisualPalette.PASTEL_CREAM)),
            Map.entry("jellyfish_lantern", new Look(Family.MAGIC, 0x8FF0FF, 0xFFB0E8)),
            Map.entry("bubble_hive", new Look(Family.MAGIC, 0xFFC84A, VisualPalette.PASTEL_CREAM)),
            Map.entry("crystal_soap_orb", new Look(Family.MAGIC, 0xB48CFF, 0x9FE8FF)),
            Map.entry("foam_cauldron", new Look(Family.MAGIC, VisualPalette.PASTEL_MINT, 0x9CE07A)),
            Map.entry("rainbow_marionette", new Look(Family.MAGIC, VisualPalette.PASTEL_PINK,
                    VisualPalette.PASTEL_SKY)),
            Map.entry("storm_bubble_staff", new Look(Family.MAGIC, 0x7FA8FF, 0xE8F4FF)),
            Map.entry("abyssal_bubble_egg", new Look(Family.MAGIC, 0x5A46C8, VisualPalette.TURQUOISE)),
            Map.entry("celestial_soap_core", new Look(Family.MAGIC, VisualPalette.DIVINE_GOLD, 0xFFF4D0)),
            // Warrior weapons: the colours of their trails.
            Map.entry("abyssal_glaive", new Look(Family.BLADE, 0x6EF5EB, 0xBE96FF)),
            Map.entry("dragon_slayer", new Look(Family.BLADE, 0x78C8FF, 0x285ADC)),
            Map.entry("cataclysm_maul", new Look(Family.BLUNT, 0xE1A0FF, 0x6E32C8)),
            Map.entry("titanbreaker_axe", new Look(Family.BLADE, 0xFFC86E, 0xE6461E)),
            Map.entry("twin_abyss_blades", new Look(Family.BLADE, 0x5AF5E6, 0x4664F0)),
            Map.entry("bubblebreaker_gauntlets", new Look(Family.BLUNT, 0xAAF0FF, 0xE16EFF)),
            Map.entry("royal_chakrams", new Look(Family.BLADE, 0xFFD76E, 0x46EBDC)),
            Map.entry("serpent_chainblade", new Look(Family.BLADE, 0xAA64EB, 0x46EBDC)),
            Map.entry("eclipse_scythe", new Look(Family.BLADE, 0xAA64EB, 0x46EBDC)),
            Map.entry("quadruple_reaper", new Look(Family.BLADE, 0xE8285A, 0xFFC878)),
            Map.entry("worldsplitter_greatblade", new Look(Family.BLADE, 0xFFF5FF, 0xFF78DC, true)),
            Map.entry("tidal_breaker", new Look(Family.BLUNT, 0x3FD8FF, 0x1E5AC8, true)));

    private WeaponVisuals() {
    }

    /** The look of an item, or {@code null} if it is not one of the mod's weapons. */
    @Nullable
    public static Look of(Item item) {
        Identifier id = Registries.ITEM.getId(item);
        if (!BubbleGunMod.MOD_ID.equals(id.getNamespace())) {
            return null;
        }
        Look look = BY_ID.get(id.getPath());
        // The fifty ranger weapons keep their colours with the class (RangerLooks).
        return look != null ? look : RangerLooks.of(id.getPath());
    }

    /** The look of a stack's item, or {@code null} if it is empty or not one of the mod's weapons. */
    @Nullable
    public static Look of(ItemStack stack) {
        return stack.isEmpty() ? null : of(stack.getItem());
    }
}
