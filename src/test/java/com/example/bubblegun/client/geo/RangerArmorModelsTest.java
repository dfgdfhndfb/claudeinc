package com.example.bubblegun.client.geo;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ranger sets' models as the game loads them: every piece of every set parses cleanly with its layer config,
 * hangs on the player's body parts, has the anchors effects start from and the parts its animations move; every
 * set's animations are there and move only bones its pieces have; its icons and vanilla layers exist.
 */
class RangerArmorModelsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final List<String> SETS = List.of("bubble_ranger", "serpent_marksman", "frostfoam_ranger",
            "abyssal_sniper", "draconic_ranger", "chaotic_sovereign");
    private static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");
    private static final Set<String> BODY = Set.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");
    private static final List<String> ANIMATIONS = List.of("idle", "move", "aim", "fire", "hurt");

    private static GeoModel load(String set, String piece, List<String> warnings) throws IOException {
        Path geo = ASSETS.resolve("geo/ranger_armor/" + set + "_" + piece + ".geo.json");
        Path layers = ASSETS.resolve("geo/ranger_armor/" + set + "_" + piece + ".layers.json");
        GeoLayerConfig config;
        try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
            config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warnings::add);
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config, warnings::add);
        }
    }

    @Test
    void everyPieceLoadsCleanlyAndHangsOnTheBody() throws IOException {
        for (String set : SETS) {
            for (String piece : PIECES) {
                List<String> warnings = new ArrayList<>();
                GeoModel model = load(set, piece, warnings);
                assertTrue(warnings.isEmpty(), set + " " + piece + ": " + warnings);
                for (GeoBone bone : model.bones()) {
                    if (bone.isRoot()) {
                        assertTrue(BODY.contains(bone.name()), set + " " + piece + " root " + bone.name());
                    }
                }
                assertTrue(Files.exists(ASSETS.resolve("textures/models/armor/ranger/" + set + "_" + piece + ".png")),
                        set + " " + piece + " has a model texture");
                assertTrue(Files.exists(ASSETS.resolve("textures/item/ranger/armor/" + set + "_" + piece + ".png")),
                        set + " " + piece + " has an icon");
            }
            for (int layer = 1; layer <= 2; layer++) {
                assertTrue(Files.exists(ASSETS.resolve("textures/models/armor/" + set + "_layer_" + layer + ".png")),
                        set + " has its vanilla layer " + layer);
            }
        }
    }

    @Test
    void theAnchorsAndPartsAreThere() throws IOException {
        for (String set : SETS) {
            GeoModel helmet = load(set, "helmet", new ArrayList<>());
            assertTrue(helmet.hasBone("visor") && helmet.bone(helmet.boneIndex("visor")).quads().isEmpty(),
                    set + " has the visor anchor");
            assertTrue(helmet.hasBone("lens"), set + " has a sighting lens that lights on aim");
            GeoModel chest = load(set, "chestplate", new ArrayList<>());
            for (String bone : List.of("shield_anchor", "quiver_vent", "strap_front", "plate_pauldron_l_0",
                    "right_arm", "left_arm")) {
                assertTrue(chest.hasBone(bone), set + " chest has " + bone);
            }
            GeoModel leggings = load(set, "leggings", new ArrayList<>());
            assertTrue(leggings.hasBone("pouch_0") && leggings.hasBone("plate_knee_l"), set + " leggings");
            GeoModel boots = load(set, "boots", new ArrayList<>());
            assertTrue(boots.hasBone("sabaton_r") && boots.hasBone("sabaton_l"), set + " boots");
        }
        for (String set : List.of("draconic_ranger", "chaotic_sovereign")) {
            GeoModel chest = load(set, "chestplate", new ArrayList<>());
            assertTrue(chest.hasBone("core") && chest.hasBone("chest_vent"), set + " has a core");
            assertNotNull(chest.bone(chest.boneIndex("orb_core")).sphere(), set + " core is a sphere");
        }
        GeoModel sovereign = load("chaotic_sovereign", "chestplate", new ArrayList<>());
        assertTrue(sovereign.hasBone("ring_0") && sovereign.hasBone("ring_1") && sovereign.hasBone("float_0"),
                "the sovereign's rings and floating crystals");
        assertTrue(load("frostfoam_ranger", "chestplate", new ArrayList<>()).hasBone("cape_2"), "the frost cape");
        assertTrue(load("bubble_ranger", "helmet", new ArrayList<>()).hasBone("hood"), "the bubble ranger's hood");
    }

    @Test
    void animationsMoveOnlyBonesTheSetHas() throws IOException {
        float[] sample = new float[3];
        for (String set : SETS) {
            Set<String> bones = new HashSet<>();
            for (String piece : PIECES) {
                for (GeoBone bone : load(set, piece, new ArrayList<>()).bones()) {
                    bones.add(bone.name());
                }
            }
            Path file = ASSETS.resolve("animations/ranger_armor/" + set + ".animation.json");
            List<String> warnings = new ArrayList<>();
            Map<String, GeoAnimation> animations;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                animations = GeoAnimationParser.parse(file.toString(), reader, warnings::add);
            }
            assertTrue(warnings.isEmpty(), set + ": " + warnings);
            for (String name : ANIMATIONS) {
                GeoAnimation animation = animations.get("animation.ranger_armor." + set + "." + name);
                assertNotNull(animation, set + " " + name);
                assertTrue(!animation.bones().isEmpty(), set + " " + name + " moves something");
                for (BoneAnimation track : animation.bones()) {
                    assertTrue(bones.contains(track.bone()), set + " " + name + " moves a bone it lacks: "
                            + track.bone());
                    if (track.scale() == null) {
                        continue;
                    }
                    for (int step = 0; step <= 40; step++) {
                        track.scale().sample(animation.length() * step / 40.0f, sample);
                        for (float value : sample) {
                            boolean blinks = track.bone().startsWith("eye_");
                            assertTrue(value > (blinks ? 0.1f : 0.5f) && value < 1.7f, animation.name()
                                    + " scales " + track.bone() + " to " + value);
                        }
                    }
                }
            }
        }
    }

    @Test
    void betterSetsAreRicher() throws IOException {
        int first = 0;
        int last = 0;
        for (String piece : PIECES) {
            first += load(SETS.get(0), piece, new ArrayList<>()).boneCount();
            last += load(SETS.get(SETS.size() - 1), piece, new ArrayList<>()).boneCount();
        }
        assertTrue(last > first * 1.5f, "the supreme set has far more parts than the first");
    }
}
