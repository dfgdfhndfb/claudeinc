package com.example.bubblegun.client.geo;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * The warrior sets' draconic models as the game loads them: every piece of every set parses cleanly with its layer
 * config, hangs on the player's body parts, has the bones the code and effects use, and every set's animations move
 * only bones its pieces have; better sets are richer.
 */
class WarriorArmorModelsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final List<String> SETS = List.of("foam_squire", "brass_froth", "geyser_guard", "diamond_surge",
            "tsunami_lord");
    private static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");
    private static final Set<String> BODY = Set.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");

    private static GeoModel load(String set, String piece, List<String> warnings) throws IOException {
        Path geo = ASSETS.resolve("geo/warrior/" + set + "_" + piece + ".geo.json");
        Path layers = ASSETS.resolve("geo/warrior/" + set + "_" + piece + ".layers.json");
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
                assertTrue(Files.exists(ASSETS.resolve("textures/models/armor/warrior/" + set + "_" + piece
                        + ".png")), set + " " + piece + " has a texture");
            }
        }
    }

    @Test
    void theBonesTheCodeUsesAreThere() throws IOException {
        for (String set : SETS) {
            GeoModel helmet = load(set, "helmet", new ArrayList<>());
            GeoBone bubble = helmet.bone(helmet.boneIndex("bubble"));
            assertNotNull(bubble.sphere(), set + " helm orb is a sphere");
            assertTrue(helmet.hasBone("horn_l_0") || helmet.hasBone("channel_horn_l_0"), set + " has horns");
            GeoModel chest = load(set, "chestplate", new ArrayList<>());
            assertTrue(chest.hasBone("shield_anchor"), set);
            assertTrue(chest.hasBone("chest_vent"), set);
            assertNotNull(chest.bone(chest.boneIndex("orb_core")).sphere(), set + " reactor is a sphere");
            assertEquals(GeoLayer.CHANNEL, chest.bone(chest.boneIndex("channel_spine")).layer(), set);
            for (GeoBone bone : chest.bones()) {
                if (bone.name().startsWith("membrane_")) {
                    assertEquals(GeoLayer.EMISSIVE, bone.layer(), set + " " + bone.name());
                } else if (bone.name().startsWith("barrier_")) {
                    assertEquals(GeoLayer.IRIDESCENT, bone.layer(), set + " " + bone.name());
                }
            }
        }
    }

    @Test
    void animationsMoveOnlyBonesTheSetHas() throws IOException {
        for (String set : SETS) {
            Set<String> bones = new HashSet<>();
            for (String piece : PIECES) {
                for (GeoBone bone : load(set, piece, new ArrayList<>()).bones()) {
                    bones.add(bone.name());
                }
            }
            Path file = ASSETS.resolve("animations/warrior/" + set + ".animation.json");
            List<String> warnings = new ArrayList<>();
            Map<String, GeoAnimation> animations;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                animations = GeoAnimationParser.parse(file.toString(), reader, warnings::add);
            }
            assertTrue(warnings.isEmpty(), set + ": " + warnings);
            for (String name : List.of("idle", "move", "roar", "hurt")) {
                GeoAnimation animation = animations.get("animation.warrior_" + set + "." + name);
                assertNotNull(animation, set + " " + name);
                for (BoneAnimation track : animation.bones()) {
                    assertTrue(bones.contains(track.bone()), set + " " + name + " moves a bone it lacks: "
                            + track.bone());
                }
            }
        }
    }

    @Test
    void eachSetHasItsOwnSignature() throws IOException {
        GeoModel jelly = load("brass_froth", "chestplate", new ArrayList<>());
        assertTrue(jelly.hasBone("wing_l") && jelly.hasBone("membrane_wing_r"), "the Ascension has energy wings");
        GeoModel pearl = load("geyser_guard", "chestplate", new ArrayList<>());
        assertTrue(pearl.hasBone("vent_l") && pearl.hasBone("float_chest_0"), "the Overload is cracked and vents");
        GeoModel rainbow = load("diamond_surge", "chestplate", new ArrayList<>());
        assertTrue(rainbow.hasBone("orbit_barriers") && rainbow.hasBone("barrier_5"), "the Sentinel's barriers");
        assertTrue(load("diamond_surge", "helmet", new ArrayList<>()).hasBone("crown"), "the Sentinel's crown");
        GeoModel king = load("tsunami_lord", "chestplate", new ArrayList<>());
        assertTrue(king.hasBone("orbit_a") && king.hasBone("orb_wing_l_0"), "the Primordial's orbits and wings");
        assertTrue(load("tsunami_lord", "helmet", new ArrayList<>()).hasBone("tendril_0_0"), "skull tendrils");
    }

    @Test
    void betterSetsAreRicher() throws IOException {
        int previous = 0;
        for (String set : SETS) {
            int bones = 0;
            for (String piece : PIECES) {
                bones += load(set, piece, new ArrayList<>()).boneCount();
            }
            assertTrue(bones > previous, set + " has more parts than the set before");
            previous = bones;
        }
    }

    @Test
    void noAnimationShrinksOrBlowsUpABone() throws IOException {
        float[] sample = new float[3];
        for (String set : SETS) {
            Path file = ASSETS.resolve("animations/warrior/" + set + ".animation.json");
            Map<String, GeoAnimation> animations;
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                animations = GeoAnimationParser.parse(file.toString(), reader, warning -> { });
            }
            for (GeoAnimation animation : animations.values()) {
                for (BoneAnimation track : animation.bones()) {
                    if (track.scale() == null) {
                        continue;
                    }
                    for (int step = 0; step <= 40; step++) {
                        track.scale().sample(animation.length() * step / 40.0f, sample);
                        for (float value : sample) {
                            assertTrue(value > 0.5f && value < 1.7f, animation.name() + " scales "
                                    + track.bone() + " to " + value + " (scale keys are absolute: 1 is full size)");
                        }
                    }
                }
            }
        }
    }
}
