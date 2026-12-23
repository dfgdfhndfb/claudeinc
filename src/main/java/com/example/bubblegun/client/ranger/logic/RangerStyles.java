package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.ScopeType;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Which textures the scopes use, and which BubbleFX effects ranger shots use (the files written by
 * {@code tools/ranger_fx.py}) beyond each weapon's own ({@link ShotLooks}): the trail and hit style a projectile
 * takes from its shape, element and ammunition, the second layer its element or ammunition adds over its weapon's,
 * each field's looping effect and the stage of a charge. The weapons' colours, which tint these, are the server's
 * {@code ranger.RangerLooks} (shared with the combat effects through {@code WeaponVisuals}).
 */
public final class RangerStyles {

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

    private RangerStyles() {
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
            case TIDEBREAKER_SPEAR -> "tidal";
            case BUBBLE_LANCE -> "gate_lance";
            case PRISMATIC_ORB -> "gate_prism";
            case ABYSSAL_SPHERE -> "gate_abyss";
            case FOAM_BOMB -> "gate_foam";
            case HOMING_BUBBLE -> "gate_homing";
            case CLUSTER_BUBBLE -> "gate_cluster";
            case TIDE_ARROW -> "tide_arrow";
            case PRISMATIC_TIDE -> "prismatic_tide";
            case ABYSSAL_PIERCE -> "abyssal_pierce";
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

    /**
     * The element or ammunition layer a projectile's trail and hit carry over its weapon's own: its special
     * ammunition's look if that has one, else its element's, else none (a plain round shows only its weapon).
     *
     * @param ammoId the id of its special ammunition, or null for a basic round
     */
    @Nullable
    public static String layer(Element element, @Nullable String ammoId) {
        if (ammoId != null) {
            String ammo = AMMO_STYLES.get(ammoId);
            if (ammo != null) {
                return ammo;
            }
        }
        return switch (element) {
            case NONE -> null;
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

    /**
     * The reticle texture of a scope ({@code scope_<name>} under {@code textures/gui/ranger/}, named as in
     * docs/ranger/LOOK.md section 7), or null for sights that are not scopes.
     */
    @Nullable
    public static String scopeTexture(ScopeType scope) {
        return switch (scope) {
            case NONE, IRON -> null;
            case SIMPLE -> "scope_simple";
            case CRYSTAL -> "scope_crystal";
            case ORGANIC -> "scope_organic";
            case ENERGY -> "scope_energy";
            case DUAL -> "scope_double";
            case STELLAR -> "scope_star";
            case ABYSS -> "scope_abyss";
            case DRACONIC -> "scope_dragon";
            case CLOCKWORK -> "scope_clock";
            case SINGULARITY -> "scope_singularity";
        };
    }

    /** {@code rgb} with full alpha, for effect tints. */
    public static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
