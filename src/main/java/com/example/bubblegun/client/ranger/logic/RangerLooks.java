package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * How the ranger's weapons and shots look in effects: each weapon's two colours (its glow and its second colour,
 * from its look in DESIGN.md section 2; the muzzle, charge and HUD effects are tinted with them), and which BubbleFX
 * style a projectile's trail and hit take from its shape, element and ammunition (the effect files written by
 * {@code tools/ranger_fx.py}).
 */
public final class RangerLooks {

    /**
     * A weapon's colours, 0xRRGGBB.
     *
     * @param accent    its glow (muzzle flashes, charge, trail tint)
     * @param secondary its second colour (sparks, the HUD's highlights)
     */
    public record Colors(int accent, int secondary) {
    }

    /** Colours of an id not in the table (soap blue on foam white). */
    public static final Colors DEFAULT = new Colors(0x7FE6F5, 0xE4F4FF);

    private static final Map<String, Colors> COLORS = Map.ofEntries(
            Map.entry("bubblewood_bow", new Colors(0x9FE8FF, 0xC89060)),
            Map.entry("serpent_longbow", new Colors(0x40E8C8, 0x1E8A6A)),
            Map.entry("rainbow_recurve", new Colors(0xFF9FE0, 0x7FA8FF)),
            Map.entry("frostfoam_bow", new Colors(0x9FDCFF, 0xE8F4FF)),
            Map.entry("ember_bubble_bow", new Colors(0xFF7A2E, 0xFFD45A)),
            Map.entry("hydra_splitter", new Colors(0x6AF0B0, 0x3A8AE8)),
            Map.entry("abyssal_eclipse_bow", new Colors(0x9A4BE0, 0x40E8D8)),
            Map.entry("celestial_starbow", new Colors(0xFFE38A, 0xFFFFFF)),
            Map.entry("draconic_annihilator", new Colors(0xFF4A2A, 0xFFD45A)),
            Map.entry("bubble_singularity_bow", new Colors(0xB48CFF, 0xFFD45A)),
            Map.entry("foam_repeater", new Colors(0xE4F4FF, 0x9FE8FF)),
            Map.entry("twinshot_crossbow", new Colors(0x7FD8FF, 0xFFB46A)),
            Map.entry("hydra_crossbow", new Colors(0x6AF0B0, 0x2A9A7A)),
            Map.entry("bubble_harpoon", new Colors(0x5ADCEB, 0xC4CEDE)),
            Map.entry("frostbite_launcher", new Colors(0x7FB8FF, 0xE8F4FF)),
            Map.entry("explosive_foam_crossbow", new Colors(0xFFA040, 0xFFE8C0)),
            Map.entry("chain_reaper", new Colors(0xB070FF, 0x4A1E90)),
            Map.entry("phantom_bolt", new Colors(0xB8D0FF, 0xF4FAFF)),
            Map.entry("bubble_beast_launcher", new Colors(0xFF8AD8, 0x7FE6F5)),
            Map.entry("draconic_cataclysm", new Colors(0xFF3A2A, 0xFFD45A)),
            Map.entry("soapshot", new Colors(0x7FE6F5, 0xE4F4FF)),
            Map.entry("bubble_revolver", new Colors(0x9FE8FF, 0xC4CEDE)),
            Map.entry("double_trouble", new Colors(0xFF9A3A, 0x5AB8FF)),
            Map.entry("foamstorm", new Colors(0xE4F4FF, 0x7FE6F5)),
            Map.entry("venom_popper", new Colors(0x8AE84A, 0xA060E8)),
            Map.entry("magma_pop", new Colors(0xFF5A1E, 0xFFC040)),
            Map.entry("portal_pistol", new Colors(0x5A7AFF, 0xB070FF)),
            Map.entry("jellyfish_blaster", new Colors(0x8FD8FF, 0xFF9FE0)),
            Map.entry("mimic_maw", new Colors(0xFF6A8A, 0x7FE6F5)),
            Map.entry("sovereign_handcannon", new Colors(0xFFD45A, 0xFF9FE0)),
            Map.entry("bubble_carbine", new Colors(0x5ADCEB, 0xE4F4FF)),
            Map.entry("foamstorm_ar", new Colors(0xE4F4FF, 0x5ADCEB)),
            Map.entry("serpent_assault_rifle", new Colors(0x40E8C8, 0x8AE84A)),
            Map.entry("frostline", new Colors(0x9FDCFF, 0xFFFFFF)),
            Map.entry("emberstorm", new Colors(0xFF7A2E, 0xFFD45A)),
            Map.entry("tri_bubble_rifle", new Colors(0x7FE6F5, 0xFF9FE0)),
            Map.entry("arc_jelly_rifle", new Colors(0xA88CFF, 0x8FD8FF)),
            Map.entry("hivebreaker", new Colors(0xFFC84A, 0x7FE6F5)),
            Map.entry("draconic_assault", new Colors(0xFF4A2A, 0xFFB13B)),
            Map.entry("chaotic_bubble_rifle", new Colors(0xB46CFF, 0xFF9FE0)),
            Map.entry("pearlshot", new Colors(0xF4ECFF, 0xB8A8E0)),
            Map.entry("frostbite_sniper", new Colors(0x9FDCFF, 0xE8F4FF)),
            Map.entry("venom_longshot", new Colors(0x8AE84A, 0x9A4BE0)),
            Map.entry("bubble_rail", new Colors(0x9FF4FF, 0x3A6AF0)),
            Map.entry("portal_piercer", new Colors(0x5A7AFF, 0xC08CFF)),
            Map.entry("celestial_longbow_rifle", new Colors(0xFFE38A, 0xFFFFFF)),
            Map.entry("abyssal_executioner", new Colors(0x9A4BE0, 0xC4CEDE)),
            Map.entry("draconic_obliterator", new Colors(0xFF4A2A, 0xFFD45A)),
            Map.entry("timebreaker", new Colors(0xFFD45A, 0x3A5AE8)),
            Map.entry("bubble_singularity_cannon", new Colors(0xB48CFF, 0xFFD45A)));

    /** The trail and hit style of special ammunition that has its own look, by ammunition id. */
    private static final Map<String, String> AMMO_STYLES = Map.ofEntries(
            Map.entry("frost_bubble_ammo", "frost"),
            Map.entry("ember_bubble_ammo", "ember"),
            Map.entry("venom_bubble_ammo", "venom"),
            Map.entry("electric_bubble_ammo", "electric"),
            Map.entry("abyssal_ammo", "abyssal"),
            Map.entry("celestial_ammo", "celestial"),
            Map.entry("homing_bubble_ammo", "homing"),
            Map.entry("explosive_bubble_ammo", "explosive"),
            Map.entry("sticky_bubble_ammo", "sticky"),
            Map.entry("gravity_bubble_ammo", "gravity"),
            Map.entry("rainbow_ammo", "rainbow"),
            Map.entry("phantom_ammo", "phantom"),
            Map.entry("chain_lightning_ammo", "electric"),
            Map.entry("hydra_burst_ammo", "homing"),
            Map.entry("bubble_arsenal_ammo", "rainbow"));

    private RangerLooks() {
    }

    /** A weapon's colours ({@link #DEFAULT} for an unknown id). */
    public static Colors colors(String weaponId) {
        return COLORS.getOrDefault(weaponId, DEFAULT);
    }

    /** Whether a weapon has its own colours in the table. */
    public static boolean known(String weaponId) {
        return COLORS.containsKey(weaponId);
    }

    /** The muzzle effect of a kind of weapon ({@code muzzle_<category>} under {@code fx/ranger/}). */
    public static String muzzleEffect(WeaponCategory category) {
        return "muzzle_" + category.id();
    }

    /**
     * The trail and hit style of a projectile: its ammunition's own look if it has one, else its element's on a
     * plain shape, else its shape's.
     *
     * @param ammoId the id of its special ammunition, or null for a basic round
     */
    public static String style(ProjectileVisual visual, Element element, @Nullable String ammoId) {
        if (ammoId != null) {
            String ammo = AMMO_STYLES.get(ammoId);
            if (ammo != null) {
                return ammo;
            }
        }
        String shape = switch (visual) {
            case ARROW -> "foam";
            case BOLT, FOAM_BOLT -> "bolt";
            case BUBBLE, MINI_BUBBLE -> "bubble";
            case GIANT_BUBBLE -> "rainbow";
            case PEARL -> "pearl";
            case HARPOON -> "chain";
            case DRAGON_BOLT -> "draconic";
            case RAIL_BUBBLE -> "rail";
            case STAR -> "celestial";
            case SINGULARITY_ORB -> "singularity";
            case FOAM_GLOB -> "explosive";
        };
        boolean plain = switch (visual) {
            case ARROW, BOLT, FOAM_BOLT, BUBBLE, MINI_BUBBLE, PEARL -> true;
            default -> false;
        };
        if (!plain) {
            return shape;
        }
        return switch (element) {
            case NONE -> shape;
            case FROST -> "frost";
            case EMBER -> "ember";
            case VENOM -> "venom";
            case ELECTRIC -> "electric";
            case ABYSSAL -> "abyssal";
            case CELESTIAL -> "celestial";
            case RAINBOW -> "rainbow";
        };
    }

    /** The looping effect of a field ({@code field_<kind>} under {@code fx/ranger/}). */
    public static String fieldEffect(FieldKind kind) {
        return "field_" + switch (kind) {
            case FROST_ZONE -> "frost";
            case VENOM_CLOUD -> "venom";
            case RIFT -> "rift";
            case PORTAL -> "portal";
            case SINGULARITY -> "singularity";
            case TIME_MARK -> "time";
            case EMBER_BURST -> "ember";
            case PULSE_BUBBLE -> "foam_bomb";
        };
    }

    /** Which charge stage effect (1..3) shows at a charge of 0..1, or 0 for none yet. */
    public static int chargeStage(float charge) {
        if (!(charge > 0.05f)) {
            return 0;
        }
        if (charge < 0.4f) {
            return 1;
        }
        return charge < 0.8f ? 2 : 3;
    }

    /** {@code rgb} with full alpha, for effect tints. */
    public static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
