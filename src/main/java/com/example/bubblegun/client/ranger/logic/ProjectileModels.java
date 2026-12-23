package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import org.jetbrains.annotations.Nullable;

/**
 * Which model draws each ranger projectile, critter and field (the model designer's
 * {@code geo/ranger/projectile/<name>.geo.json}, texture {@code textures/entity/ranger/<name>.png}, animations
 * {@code animation.ranger.projectile.<name>.<anim>}), how it is sized and which animations it plays.
 * Projectiles are modelled flying towards -z with their centre at the origin; critters stand on the ground facing
 * -z.
 */
public final class ProjectileModels {

    /**
     * How a projectile's shape is drawn.
     *
     * @param model   the model's name
     * @param scale   size against the model as made
     * @param stretch extra length along the flight (a rail bubble's streak), 1 for none
     */
    public record Look(String model, float scale, float stretch) {
    }

    /**
     * How a critter is drawn and moves.
     *
     * @param model  the model's name
     * @param move   the looping animation while it gets around
     * @param attack the animation of its attack, or null
     * @param leap   the animation of a leap, or null
     * @param burst  the animation played before it pops, or null
     */
    public record Critter(String model, String move, @Nullable String attack, @Nullable String leap,
                          @Nullable String burst) {
    }

    /** The trailing body segments of a soap worm, and the model of each. */
    public static final int WORM_SEGMENTS = 4;
    public static final String WORM_SEGMENT = "soapworm_segment";
    /** Every projectile's looping animation. */
    public static final String FLY = "fly";

    private ProjectileModels() {
    }

    /** The look of a projectile shape. */
    public static Look projectile(ProjectileVisual visual) {
        return switch (visual) {
            case ARROW -> new Look("foam_arrow", 1.0f, 1.0f);
            case BOLT -> new Look("bolt", 1.0f, 1.0f);
            case FOAM_BOLT -> new Look("bolt", 0.7f, 1.0f);
            case BUBBLE -> new Look("bubble_round", 1.0f, 1.0f);
            case MINI_BUBBLE -> new Look("bubble_round", 0.5f, 1.0f);
            case GIANT_BUBBLE -> new Look("bubble_round", 3.0f, 1.0f);
            case PEARL -> new Look("pearl_round", 1.0f, 1.0f);
            case HARPOON -> new Look("harpoon", 1.0f, 1.0f);
            case DRAGON_BOLT -> new Look("dragon_bolt", 1.0f, 1.0f);
            case RAIL_BUBBLE -> new Look("bubble_round", 0.8f, 4.0f);
            case STAR -> new Look("star", 1.0f, 1.0f);
            case SINGULARITY_ORB -> new Look("singularity_core", 1.0f, 1.0f);
            case FOAM_GLOB -> new Look("bubble_round", 1.3f, 1.0f);
            case TIDEBREAKER_SPEAR -> new Look("tidebreaker_spear", 1.0f, 1.0f);
            case BUBBLE_LANCE -> new Look("gate_lance", 1.0f, 1.0f);
            case PRISMATIC_ORB -> new Look("gate_prism_orb", 1.0f, 1.0f);
            case ABYSSAL_SPHERE -> new Look("gate_abyss_sphere", 1.0f, 1.0f);
            case FOAM_BOMB -> new Look("gate_foam_bomb", 1.0f, 1.0f);
            case HOMING_BUBBLE -> new Look("gate_homing_bubble", 1.0f, 1.0f);
            case CLUSTER_BUBBLE -> new Look("gate_cluster_bubble", 1.0f, 1.0f);
            case TIDE_ARROW -> new Look("tide_arrow", 1.0f, 1.0f);
            case PRISMATIC_TIDE -> new Look("prismatic_tide", 1.0f, 1.0f);
            case ABYSSAL_PIERCE -> new Look("abyssal_pierce", 1.0f, 1.0f);
        };
    }

    /** How a critter is drawn. */
    public static Critter critter(CritterKind kind) {
        return switch (kind) {
            case BEE -> new Critter("bubble_bee", "fly", "sting", null, null);
            case HOUND -> new Critter("foam_hound", "run", null, "jump", "burst");
            case JELLYFISH -> new Critter("jellyfish", "fly", "sting", null, null);
            case WORM -> new Critter("soapworm_head", "crawl", "bite", null, null);
            case MIMIC -> new Critter("mimic", "hop", "bite", null, null);
            case HYDRA_HEAD -> new Critter("hydra_head", "fly", "bite", null, null);
            case BUBBLE_BEAST -> new Critter("bubble_beast", "run", null, "jump", "burst");
            case ARSENAL_GUN -> new Critter("arsenal_gun", "fly", "fire", null, null);
        };
    }

    /**
     * The model a field shows besides its effects, or null for fields drawn by their effects alone.
     *
     * @return the model's name; it is sized to the field's radius against {@link #fieldModelRadius}
     */
    @Nullable
    public static String field(FieldKind kind) {
        return switch (kind) {
            case PORTAL -> "portal_ring";
            case SINGULARITY -> "singularity_core";
            default -> null;
        };
    }

    /** The radius, blocks, a field's model has as made (it is scaled to the field's radius). */
    public static float fieldModelRadius(FieldKind kind) {
        return kind == FieldKind.SINGULARITY ? 3.0f : FieldKind.PORTAL.radius();
    }

    /** The animation a field's model opens with, or null. */
    @Nullable
    public static String fieldOpening(FieldKind kind) {
        return kind == FieldKind.PORTAL ? "open" : null;
    }

    /** The animation a field's model plays as it ends, or null. */
    @Nullable
    public static String fieldClosing(FieldKind kind) {
        return kind == FieldKind.SINGULARITY ? "collapse" : null;
    }
}
