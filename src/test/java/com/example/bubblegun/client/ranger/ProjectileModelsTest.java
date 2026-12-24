package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ProjectileModels;
import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerRoster;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** Every projectile shape, critter and modelled field has a model of the designer's set. */
class ProjectileModelsTest {

    /** The models the designer's tool ({@code tools/ranger_weapons/projectiles.py}) makes. */
    private static final Set<String> MODELS = Set.of("foam_arrow", "bolt", "bubble_round", "pearl_round", "harpoon",
            "dragon_bolt", "star", "singularity_core", "portal_ring", "bubble_bee", "foam_hound", "jellyfish",
            "soapworm_head", "soapworm_segment", "mimic", "hydra_head", "bubble_beast", "arsenal_gun",
            "tidebreaker_spear", "gate_lance", "gate_prism_orb", "gate_abyss_sphere", "gate_foam_bomb",
            "gate_homing_bubble", "gate_cluster_bubble", "tide_arrow", "prismatic_tide", "abyssal_pierce",
            "leviathan_head", "leviathan_segment", "leviathan_tail");

    @Test
    void everyShapeHasAModelAndASensibleSize() {
        for (ProjectileVisual visual : ProjectileVisual.values()) {
            ProjectileModels.Look look = ProjectileModels.projectile(visual);
            assertTrue(MODELS.contains(look.model()), visual + " -> " + look.model());
            assertTrue(look.scale() > 0.0f && look.stretch() >= 1.0f, visual + " size");
        }
        assertTrue(ProjectileModels.projectile(ProjectileVisual.GIANT_BUBBLE).scale()
                > ProjectileModels.projectile(ProjectileVisual.MINI_BUBBLE).scale());
    }

    @Test
    void everyCritterHasItsOwnModelAndMovement() {
        Set<String> seen = new HashSet<>();
        for (CritterKind kind : CritterKind.values()) {
            ProjectileModels.Critter critter = ProjectileModels.critter(kind);
            assertTrue(MODELS.contains(critter.model()), kind + " -> " + critter.model());
            assertTrue(seen.add(critter.model()), kind + " has a model of its own");
            assertNotNull(critter.move());
        }
        assertTrue(MODELS.contains(ProjectileModels.WORM_SEGMENT));
    }

    @Test
    void portalsAndSingularitiesAreModelled() {
        for (FieldKind kind : FieldKind.values()) {
            String model = ProjectileModels.field(kind);
            assertTrue(model == null || MODELS.contains(model), kind + " -> " + model);
            assertTrue(ProjectileModels.fieldModelRadius(kind) > 0.0f);
        }
        assertEquals("portal_ring", ProjectileModels.field(FieldKind.PORTAL));
        assertEquals("collapse", ProjectileModels.fieldClosing(FieldKind.SINGULARITY));
    }

    @Test
    void theDesignersModelsTexturesAndAnimationsAreThere() {
        Path assets = Path.of("src/main/resources/assets/bubblegun");
        for (String model : MODELS) {
            assertTrue(Files.isRegularFile(assets.resolve("geo/ranger/projectile/" + model + ".geo.json")), model);
            assertTrue(Files.isRegularFile(assets.resolve("textures/entity/ranger/" + model + ".png")), model);
            assertTrue(Files.isRegularFile(assets.resolve("animations/ranger/projectile/" + model
                    + ".animation.json")), model);
        }
    }

    @Test
    void everyWeaponHasItsOwnShotModelWithItsFlyLoop() throws IOException {
        Path assets = Path.of("src/main/resources/assets/bubblegun");
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            String model = ShotLooks.model(weapon.id());
            assertTrue(Files.isRegularFile(assets.resolve("geo/ranger/projectile/" + model + ".geo.json")), model);
            assertTrue(Files.isRegularFile(assets.resolve("textures/entity/ranger/" + model + ".png")), model);
            Path animation = assets.resolve("animations/ranger/projectile/" + model + ".animation.json");
            assertTrue(Files.isRegularFile(animation), model);
            assertTrue(Files.readString(animation).contains("\"" + ShotLooks.flyAnimation(weapon.id()) + "\""),
                    model + " has the loop the client plays");
            String geo = Files.readString(assets.resolve("geo/ranger/projectile/" + model + ".geo.json"));
            assertTrue(geo.contains("\"tail\"") && geo.contains("\"core\""), model + " has its tail and core");
        }
    }
}
