package com.example.bubblegun.client.geo;

import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.google.gson.JsonObject;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ranger's weapons (fifty and the Divine Tidebreaker) and their projectiles as the game loads them: every
 * model parses cleanly with its layer config, has the anchors the code reads and the mechanisms its animations
 * move, is the size the design gives its category, and every weapon's animations are there, move only bones it has
 * and keep sane scales.
 */
class RangerWeaponModelsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final List<String> ALWAYS = List.of("idle", "equip", "unequip", "fire", "reload", "inspect",
            "critical");
    private static final List<String> PROJECTILES = List.of("foam_arrow", "bolt", "bubble_round", "pearl_round",
            "harpoon", "dragon_bolt", "star", "bubble_bee", "foam_hound", "jellyfish", "soapworm_head",
            "soapworm_segment", "mimic", "hydra_head", "bubble_beast", "arsenal_gun", "singularity_core",
            "portal_ring", "tidebreaker_spear", "gate_lance", "gate_prism_orb", "gate_abyss_sphere", "gate_foam_bomb",
            "gate_homing_bubble", "gate_cluster_bubble", "tide_arrow", "prismatic_tide", "abyssal_pierce",
            "leviathan_head", "leviathan_segment", "leviathan_tail");
    /**
     * Bones whose scale shows or hides them (0 is hidden): bolts and arrows, magazines swapped on a reload, rounds,
     * lamps, eyes (they blink shut), the serpent's arc, the glow of a bowstring that lights as it is drawn, and the
     * Divine Tidebreaker's draw stages ({@code stage_*}) and Leviathan structure ({@code unfold_*}).
     */
    private static final List<String> SHOWN_BY_SCALE = List.of("arrow", "magazine", "mag_round_", "charge_",
            "mode_light_", "eye_", "arc", "glow_string", "stage_", "unfold_");

    private static GeoModel load(String folder, String name, List<String> warnings) throws IOException {
        Path geo = ASSETS.resolve("geo/" + folder + name + ".geo.json");
        Path layers = ASSETS.resolve("geo/" + folder + name + ".layers.json");
        GeoLayerConfig config;
        try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
            config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warnings::add);
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config, warnings::add);
        }
    }

    private static Map<String, GeoAnimation> animations(String path, List<String> warnings) throws IOException {
        Path file = ASSETS.resolve("animations/" + path + ".animation.json");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return GeoAnimationParser.parse(file.toString(), reader, warnings::add);
        }
    }

    /** The model's extent along an axis (0 x, 1 y, 2 z), model pixels, from its bones' pivots and baked quads. */
    private static float extent(GeoModel model, int axis) {
        float low = Float.POSITIVE_INFINITY;
        float high = Float.NEGATIVE_INFINITY;
        for (GeoBone bone : model.bones()) {
            float pivot = axis == 0 ? bone.pivotX() : axis == 1 ? bone.pivotY() : bone.pivotZ();
            for (GeoQuad quad : bone.quads()) {
                for (int corner = 0; corner < 4; corner++) {
                    float value = pivot + quad.position(corner, axis);
                    low = Math.min(low, value);
                    high = Math.max(high, value);
                }
            }
        }
        return high - low;
    }

    @Test
    void everyWeaponLoadsCleanlyWithItsTextureAndItemModel() throws IOException {
        assertEquals(51, RangerRoster.ALL.size(), "fifty weapons and the Divine Tidebreaker");
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            List<String> warnings = new ArrayList<>();
            GeoModel model = load("ranger/", entry.id(), warnings);
            assertTrue(warnings.isEmpty(), entry.id() + ": " + warnings);
            assertTrue(model.boneCount() > 10, entry.id() + " is more than a handful of parts");
            assertTrue(Files.exists(ASSETS.resolve("textures/item/ranger/" + entry.id() + ".png")),
                    entry.id() + " has a texture");
            Path item = ASSETS.resolve("models/item/" + entry.id() + ".json");
            JsonObject json;
            try (Reader reader = Files.newBufferedReader(item, StandardCharsets.UTF_8)) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            }
            assertEquals("minecraft:builtin/entity", json.get("parent").getAsString(), entry.id());
            JsonObject display = json.getAsJsonObject("display");
            for (String place : List.of("gui", "ground", "fixed", "thirdperson_righthand", "thirdperson_lefthand",
                    "firstperson_righthand", "firstperson_lefthand")) {
                assertTrue(display.has(place), entry.id() + " says how it is shown in " + place);
                float scale = display.getAsJsonObject(place).getAsJsonArray("scale").get(0).getAsFloat();
                assertTrue(scale > 0.1f && scale <= 4.0f, entry.id() + " " + place + " scale " + scale);
            }
        }
    }

    @Test
    void anchorsAndMechanismsAreThere() throws IOException {
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            GeoModel model = load("ranger/", entry.id(), new ArrayList<>());
            String id = entry.id();
            for (String anchor : List.of("grip_r", "grip_l", "muzzle")) {
                assertTrue(model.hasBone(anchor), id + " has the " + anchor + " anchor");
                assertTrue(model.bone(model.boneIndex(anchor)).quads().isEmpty(), id + " " + anchor + " is empty");
            }
            GeoBone grip = model.bone(model.boneIndex("grip_r"));
            assertEquals(0.0f, grip.pivotX(), 1e-4f, id + " grip at the origin");
            assertEquals(24.0f, grip.pivotY(), 1e-4f, id + " grip at the origin");
            assertEquals(0.0f, grip.pivotZ(), 1e-4f, id + " grip at the origin");
            WeaponCategory category = entry.category();
            switch (category) {
                case BOW -> {
                    for (String bone : List.of("string", "string_top", "string_bottom", "limb_top", "limb_bottom",
                            "arrow")) {
                        assertTrue(model.hasBone(bone), id + " has " + bone);
                    }
                    assertEquals(model.boneIndex("string"), model.bone(model.boneIndex("grip_l")).parent(),
                            id + ": the drawing hand rides the string");
                }
                case CROSSBOW -> {
                    for (String bone : List.of("string", "string_l", "string_r", "limb_l", "limb_r", "arrow",
                            "latch", "trigger")) {
                        assertTrue(model.hasBone(bone), id + " has " + bone);
                    }
                }
                case PISTOL, RIFLE, SNIPER -> {
                    assertTrue(model.hasBone("eject"), id + " has the eject anchor");
                    assertTrue(model.hasBone("trigger"), id + " has a trigger");
                    assertTrue(model.hasBone("slide") || model.hasBone("bolt") || model.hasBone("cylinder")
                            || model.hasBone("breech"), id + " has a slide, bolt, cylinder or breech");
                    if (category != WeaponCategory.PISTOL || !id.equals("bubble_revolver")) {
                        assertTrue(model.hasBone("magazine") || model.hasBone("breech"), id + " has a magazine");
                    }
                }
            }
            if (category == WeaponCategory.SNIPER) {
                assertTrue(model.hasBone("scope") && model.hasBone("lens") && model.hasBone("scope_eye"),
                        id + " has its optic");
            }
            // Gun muzzles lie ahead of the grip (-z), along the barrel.
            if (category != WeaponCategory.BOW) {
                assertTrue(model.bone(model.boneIndex("muzzle")).pivotZ() < -5.0f, id + " muzzle ahead");
            }
        }
        GeoModel revolver = load("ranger/", "bubble_revolver", new ArrayList<>());
        assertTrue(revolver.hasBone("cylinder") && revolver.hasBone("hammer") && revolver.hasBone("crane"));
        GeoModel mimic = load("ranger/", "mimic_maw", new ArrayList<>());
        assertTrue(mimic.hasBone("jaw") && mimic.hasBone("eye_0"), "the mimic has a jaw and eyes");
        GeoModel jelly = load("ranger/", "jellyfish_blaster", new ArrayList<>());
        assertTrue(jelly.hasBone("tentacle_0_2"), "the jellyfish blaster has tentacles");
        GeoModel portal = load("ranger/", "portal_pistol", new ArrayList<>());
        assertNotNull(portal.bone(portal.boneIndex("orb_core_portal")).sphere(), "the portal centre is a sphere");
        assertEquals(GeoLayer.CHANNEL, portal.bone(portal.boneIndex("channel_ring_0")).layer());
    }

    @Test
    void sizesFollowTheDesign() throws IOException {
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            GeoModel model = load("ranger/", entry.id(), new ArrayList<>());
            float length = switch (entry.category()) {
                case BOW -> extent(model, 1);
                default -> extent(model, 2);
            };
            float[] range = switch (entry.category()) {
                case PISTOL -> new float[] {9.0f, 14.0f};
                case RIFLE -> new float[] {24.0f, 32.0f};
                case SNIPER -> new float[] {32.0f, 44.0f};
                case BOW -> new float[] {22.0f, 34.0f};
                case CROSSBOW -> new float[] {18.0f, 28.0f};
            };
            // Quads are measured without their bones' turns, so allow a pixel either way.
            assertTrue(length >= range[0] - 1.0f && length <= range[1] + 1.0f,
                    entry.id() + " is " + length + " pixels long");
        }
    }

    @Test
    void everyWeaponHasItsAnimationsMovingOnlyItsBones() throws IOException {
        float[] sample = new float[3];
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            String id = entry.id();
            Set<String> bones = new HashSet<>();
            for (GeoBone bone : load("ranger/", id, new ArrayList<>()).bones()) {
                bones.add(bone.name());
            }
            List<String> warnings = new ArrayList<>();
            Map<String, GeoAnimation> animations = animations("ranger/" + id, warnings);
            assertTrue(warnings.isEmpty(), id + ": " + warnings);
            List<String> required = new ArrayList<>(ALWAYS);
            required.add(entry.category() == WeaponCategory.BOW ? "draw" : "empty");
            if (entry.category() == WeaponCategory.CROSSBOW) {
                required.add("cock");
            } else if (entry.category() != WeaponCategory.BOW) {
                required.add("reload_empty");
                required.add("jam");
            }
            for (String name : required) {
                assertNotNull(animations.get("animation.ranger." + id + "." + name), id + " has " + name);
            }
            GeoAnimation draw = animations.get("animation.ranger." + id + ".draw");
            if (draw != null) {
                assertEquals(1.0f, draw.length(), 1e-4f, id + " draw is scrolled by the draw, 0..1");
            }
            GeoAnimation charge = animations.get("animation.ranger." + id + ".charge");
            if (charge != null) {
                assertEquals(1.0f, charge.length(), 1e-4f, id + " charge is scrolled by the charge, 0..1");
            }
            for (GeoAnimation animation : animations.values()) {
                assertTrue(animation.name().startsWith("animation.ranger." + id + "."), animation.name());
                for (BoneAnimation track : animation.bones()) {
                    assertTrue(bones.contains(track.bone()), animation.name() + " moves a bone the model lacks: "
                            + track.bone());
                    if (track.scale() == null) {
                        continue;
                    }
                    boolean shownByScale = SHOWN_BY_SCALE.stream().anyMatch(track.bone()::startsWith);
                    for (int step = 0; step <= 40; step++) {
                        track.scale().sample(animation.length() * step / 40.0f, sample);
                        for (float value : sample) {
                            assertTrue(value >= -0.01f && value < 1.8f, animation.name() + " scales "
                                    + track.bone() + " to " + value);
                            assertTrue(shownByScale || value > 0.3f, animation.name() + " shrinks "
                                    + track.bone() + " to " + value + " (only bolts, rounds and lamps vanish)");
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyWeaponHasItsOwnShot() throws IOException {
        float[] sample = new float[3];
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            String id = entry.id();
            List<String> warnings = new ArrayList<>();
            GeoModel model = load("ranger/projectile/shot/", id, warnings);
            assertTrue(warnings.isEmpty(), "shot " + id + ": " + warnings);
            for (String anchor : List.of("tail", "core")) {
                assertTrue(model.hasBone(anchor) && model.bone(model.boneIndex(anchor)).quads().isEmpty(),
                        "shot " + id + " has the empty " + anchor + " anchor");
            }
            assertTrue(model.bone(model.boneIndex("tail")).pivotZ() > 0.0f, "shot " + id + " trails behind (+z)");
            assertTrue(Files.exists(ASSETS.resolve("textures/entity/ranger/shot/" + id + ".png")),
                    "shot " + id + " has a texture");
            float length = extent(model, 2);
            float[] range = switch (entry.category()) {
                case BOW -> new float[] {8.0f, 15.0f};
                case CROSSBOW -> new float[] {5.0f, 15.0f};
                case PISTOL, RIFLE -> new float[] {2.0f, 7.0f};
                case SNIPER -> new float[] {5.0f, 10.0f};
            };
            assertTrue(length >= range[0] - 0.5f && length <= range[1] + 0.5f,
                    "shot " + id + " is " + length + " pixels long");
            Map<String, GeoAnimation> animations = animations("ranger/projectile/shot/" + id, warnings);
            assertTrue(warnings.isEmpty(), "shot " + id + ": " + warnings);
            GeoAnimation fly = animations.get("animation.ranger.shot." + id + ".fly");
            assertNotNull(fly, "shot " + id + " flies");
            assertTrue(AnimationController.missingBones(model, fly).isEmpty(), "shot " + id + " moves its own bones");
            for (BoneAnimation track : fly.bones()) {
                if (track.scale() != null) {
                    for (int step = 0; step <= 20; step++) {
                        track.scale().sample(fly.length() * step / 20.0f, sample);
                        for (float value : sample) {
                            assertTrue(value > 0.1f && value < 1.6f, fly.name() + " scales " + track.bone());
                        }
                    }
                }
            }
        }
        // The higher the rarity, the richer the shot: the supreme ones have rings and a core sphere.
        GeoModel first = load("ranger/projectile/shot/", "bubblewood_bow", new ArrayList<>());
        GeoModel last = load("ranger/projectile/shot/", "bubble_singularity_bow", new ArrayList<>());
        assertTrue(last.boneCount() > first.boneCount() * 2, "the supreme arrow is far richer than the first");
        assertTrue(last.hasBone("ring_0") && last.hasBone("float_0"), "the supreme arrow has rings and floats");
        assertNotNull(last.bone(last.boneIndex("orb_core_singularity")).sphere(), "its core is a sphere");
    }

    @Test
    void theTidebreakerThreadsItsArrowThroughItsCoreAndShuddersAtFullDraw() throws IOException {
        GeoModel model = load("ranger/", "divine_tidebreaker", new ArrayList<>());
        GeoBone core = model.bone(model.boneIndex("core"));
        GeoBone muzzle = model.bone(model.boneIndex("muzzle"));
        assertNotNull(model.bone(model.boneIndex("orb_core_abyss")).sphere(), "the abyssal heart is a sphere");
        assertNotNull(model.bone(model.boneIndex("orb_abyss_shell")).sphere(), "the core's shell is a bubble");
        assertEquals(muzzle.pivotY(), core.pivotY(), 1e-4f, "the core sits on the arrow's line");
        assertTrue(muzzle.pivotZ() < core.pivotZ(), "shots leave from the front of the core");
        for (String part : List.of("arrow_shaft", "arrow_head", "arrow_fletch", "arrow_spiral")) {
            assertEquals(model.boneIndex("arrow"), model.bone(model.boneIndex(part)).parent(),
                    part + " is part of the nocked arrow");
        }
        Map<String, GeoAnimation> animations = animations("ranger/divine_tidebreaker", new ArrayList<>());
        GeoAnimation hold = animations.get("animation.ranger.divine_tidebreaker.draw_hold");
        assertNotNull(hold, "the Tidebreaker has its full-draw loop");
        assertEquals(LoopMode.LOOP, hold.loop());
        float[] start = new float[3];
        float[] end = new float[3];
        float circle = (float) (Math.PI * 2.0);
        for (BoneAnimation track : hold.bones()) {
            KeyframeTrack[] channels = {track.rotation(), track.position(), track.scale()};
            for (int index = 0; index < channels.length; index++) {
                if (channels[index] == null) {
                    continue;
                }
                channels[index].sample(0.0f, start);
                channels[index].sample(hold.length(), end);
                for (int axis = 0; axis < 3; axis++) {
                    float gap = Math.abs(start[axis] - end[axis]);
                    if (index == 0) {
                        // Rotations are radians; a turn of whole circles loops as seamlessly as none.
                        gap %= circle;
                        gap = Math.min(gap, circle - gap);
                    }
                    assertTrue(gap < 1e-3f, "draw_hold " + track.bone() + " loops without a jump");
                }
            }
        }
        GeoModel spear = load("ranger/projectile/", "tidebreaker_spear", new ArrayList<>());
        GeoModel arrow = load("ranger/projectile/", "foam_arrow", new ArrayList<>());
        assertTrue(extent(spear, 2) > extent(arrow, 2) * 0.8f && extent(spear, 0) > extent(arrow, 0) * 2.0f,
                "the spear is far bulkier than an arrow before its own scale of two");
    }

    /** The scale (x) a track of an animation gives a bone at a time, or 1 if the animation does not scale it. */
    private static float scaleAt(GeoAnimation animation, String bone, float seconds) {
        float[] sample = new float[3];
        for (BoneAnimation track : animation.bones()) {
            if (track.bone().equals(bone) && track.scale() != null) {
                track.scale().sample(seconds, sample);
                return sample[0];
            }
        }
        return 1.0f;
    }

    /** The first moment (of 100 steps) an animation shows a bone at least half grown, or NaN if it never does. */
    private static float shownFrom(GeoAnimation animation, String bone) {
        for (int step = 0; step <= 100; step++) {
            float seconds = animation.length() * step / 100.0f;
            if (scaleAt(animation, bone, seconds) >= 0.5f) {
                return seconds;
            }
        }
        return Float.NaN;
    }

    @Test
    void theTidebreakersDrawStagesAppearInOrderAndItsSpecialUnfolds() throws IOException {
        GeoModel model = load("ranger/", "divine_tidebreaker", new ArrayList<>());
        Map<String, GeoAnimation> animations = animations("ranger/divine_tidebreaker", new ArrayList<>());
        GeoAnimation draw = animations.get("animation.ranger.divine_tidebreaker.draw");
        assertNotNull(draw, "the Tidebreaker has its draw");
        List<String> stages = List.of("stage_drops", "stage_bubbles_top", "stage_threads_top", "stage_rings",
                "stage_segments_top", "stage_membrane_top");
        float before = -1.0f;
        for (String stage : stages) {
            assertTrue(model.hasBone(stage), "the bow has " + stage);
            assertTrue(scaleAt(draw, stage, 0.0f) < 0.01f, stage + " is hidden at rest");
            float shown = shownFrom(draw, stage);
            assertTrue(shown > before, stage + " appears after the stage before it (at " + shown + " s)");
            before = shown;
        }
        for (String stage : stages.subList(1, stages.size())) {
            assertTrue(scaleAt(draw, stage, draw.length()) > 0.9f, stage + " is shown at full draw");
        }
        assertTrue(scaleAt(draw, "stage_drops", draw.length()) < 0.1f, "the drops have gathered into the core");
        assertEquals(model.boneIndex("string_top"), model.bone(model.boneIndex("stage_threads_top")).parent(),
                "the threads bend with the string");
        GeoAnimation special = animations.get("animation.ranger.divine_tidebreaker.special");
        assertNotNull(special, "the Tidebreaker has its Leviathan Tide");
        for (String part : List.of("unfold_petals", "unfold_jaw_top", "unfold_jaw_bottom")) {
            assertTrue(model.hasBone(part), "the bow has " + part);
            assertTrue(scaleAt(special, part, 0.0f) < 0.01f, part + " is folded away at the start");
            assertTrue(scaleAt(special, part, special.length() * 0.5f) > 0.9f, part + " opens through the special");
        }
    }

    @Test
    void theGatesWeaponsEachHaveTheirOwnSilhouette() throws IOException {
        Map<String, float[]> sizes = new LinkedHashMap<>();
        for (String name : List.of("gate_lance", "gate_prism_orb", "gate_abyss_sphere", "gate_foam_bomb",
                "gate_homing_bubble", "gate_cluster_bubble")) {
            List<String> warnings = new ArrayList<>();
            GeoModel model = load("ranger/projectile/", name, warnings);
            assertTrue(warnings.isEmpty(), name + ": " + warnings);
            float[] size = {extent(model, 0), extent(model, 1), extent(model, 2)};
            float spheres = 0.0f;
            for (GeoBone bone : model.bones()) {
                if (bone.sphere() != null) {
                    spheres = Math.max(spheres, 2.0f * bone.sphere().radius());
                }
            }
            for (int axis = 0; axis < 3; axis++) {
                size[axis] = Math.max(size[axis], spheres);
                assertTrue(size[axis] > 2.0f && size[axis] < 20.0f, name + " is " + size[axis] + " pixels across");
            }
            Map<String, GeoAnimation> animations = animations("ranger/projectile/" + name, warnings);
            GeoAnimation fly = animations.get("animation.ranger.projectile." + name + ".fly");
            assertNotNull(fly, name + " flies");
            assertEquals(LoopMode.LOOP, fly.loop(), name + " fly loops");
            sizes.put(name, size);
        }
        float[] lance = sizes.get("gate_lance");
        assertTrue(lance[2] > 3.0f * Math.max(lance[0], lance[1]), "the lance is long and thin");
        float[] homing = sizes.get("gate_homing_bubble");
        assertTrue(homing[2] > 1.8f * homing[0], "the homing bubble trails its tail");
        for (String round : List.of("gate_prism_orb", "gate_abyss_sphere", "gate_foam_bomb", "gate_cluster_bubble")) {
            float[] size = sizes.get(round);
            assertTrue(size[2] < 1.4f * Math.max(size[0], size[1]), round + " is round");
        }
        assertTrue(sizes.get("gate_prism_orb")[0] > sizes.get("gate_abyss_sphere")[0],
                "the prismatic orb is the largest sphere");
    }

    @Test
    void projectilesAndCreaturesLoadAndMove() throws IOException {
        for (String name : PROJECTILES) {
            List<String> warnings = new ArrayList<>();
            GeoModel model = load("ranger/projectile/", name, warnings);
            assertTrue(warnings.isEmpty(), name + ": " + warnings);
            Map<String, GeoAnimation> animations = animations("ranger/projectile/" + name, warnings);
            assertTrue(warnings.isEmpty(), name + ": " + warnings);
            assertTrue(!animations.isEmpty(), name + " has animations");
            for (GeoAnimation animation : animations.values()) {
                assertTrue(AnimationController.missingBones(model, animation).isEmpty(),
                        animation.name() + " moves bones " + name + " lacks");
            }
        }
    }
}
