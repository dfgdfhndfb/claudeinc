package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.anim.motion.warrior.TidalBreakerHead;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.tide.TideRules;
import com.example.bubblegun.warrior.weapon.WarriorSpecs;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Tidal Breaker's detailed model as the game loads it ({@code tools/tide_weapons/hammer.py}): it parses
 * cleanly with its layers and texture, its head sits where the swing anchors put it (the tide face on +y, the crest
 * on -y), every move's animation runs exactly as long as the server's move, the loops close, and the Ocean
 * Pressure gauge shows one ring per stack.
 */
class TidalBreakerModelTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final String NAME = "tidal_breaker";
    /** The game's model space has y down with the ground at 24; the weapon's space keeps the file's y. */
    private static final float GROUND = 24.0f;
    private static final float TICKS_PER_SECOND = 20.0f;

    private static GeoModel model(List<String> warnings) throws IOException {
        Path geo = ASSETS.resolve("geo/" + TidalBreakerHead.MODEL + ".geo.json");
        Path layers = ASSETS.resolve("geo/" + TidalBreakerHead.MODEL + ".layers.json");
        GeoLayerConfig config;
        try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
            config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warnings::add);
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config, warnings::add);
        }
    }

    private static Map<String, GeoAnimation> animations(List<String> warnings) throws IOException {
        Path file = ASSETS.resolve("animations/" + TidalBreakerHead.MODEL + ".animation.json");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return GeoAnimationParser.parse(file.toString(), reader, warnings::add);
        }
    }

    private static JsonObject json(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static GeoBone bone(GeoModel model, String name) {
        assertTrue(model.hasBone(name), "the hammer has " + name);
        return model.bone(model.boneIndex(name));
    }

    /** A bone's pivot in the weapon's space (y up, grip at the origin), pixels. */
    private static float weaponY(GeoBone bone) {
        return GROUND - bone.pivotY();
    }

    private static GeoAnimation animation(Map<String, GeoAnimation> animations, String name) {
        GeoAnimation animation = animations.get(TidalBreakerHead.animation(name));
        assertNotNull(animation, "the hammer has its " + name + " animation");
        return animation;
    }

    private static float seconds(WarriorWeaponSpec spec, WarriorMove move) {
        WarriorWeaponSpec.MoveTiming timing = spec.timing(move);
        assertNotNull(timing, move + " is one of the hammer's moves");
        return timing.duration() / TICKS_PER_SECOND;
    }

    @Test
    void theModelLoadsWithItsLayersTextureAndItemModel() throws IOException {
        List<String> warnings = new ArrayList<>();
        GeoModel model = model(warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertTrue(Files.isRegularFile(ASSETS.resolve(TidalBreakerHead.TEXTURE)), "the hammer has its texture");
        JsonObject item = json(ASSETS.resolve("models/item/" + NAME + ".json"));
        assertEquals("minecraft:builtin/entity", item.get("parent").getAsString(), "drawn by its item renderer");
        for (String view : List.of("firstperson_righthand", "thirdperson_righthand", "gui", "ground", "fixed")) {
            assertTrue(item.getAsJsonObject("display").has(view), "the item model places the hammer in " + view);
        }
        assertTrue(Files.isRegularFile(ASSETS.resolve("item_models/" + NAME + ".json")),
                "its box silhouette (ghosts, anchors) is there");
        assertNotNull(bone(model, "orb_core_tide").sphere(), "the Abyssal Tide Core is a sphere");
        assertNotNull(bone(model, "orb_tide_shell").sphere(), "the core's shell is a bubble");
        assertEquals(GeoLayer.TRANSLUCENT, bone(model, "liquid_tide").layer(), "the tide face's water is see-through");
        assertEquals(GeoLayer.CHANNEL, bone(model, "channel_tide").layer(), "the veins glow");
        assertTrue(!model.hasBone("orbit"), "the old detached orbit bone is absent");
        for (String part : List.of("core", "tide", "crest")) {
            assertEquals(model.boneIndex("head"), bone(model, part).parent(), part + " hangs from the head");
        }
        for (int ring = 0; ring < TidalBreakerHead.MAX_PRESSURE; ring++) {
            assertTrue(model.hasBone("pressure_" + ring), "the gauge has ring " + ring);
        }
    }

    @Test
    void theHeadSitsWhereTheSwingAnchorsPutIt() throws IOException {
        GeoModel model = model(new ArrayList<>());
        JsonObject anchors = json(ASSETS.resolve("item_models/blade_anchors.json")).getAsJsonObject(NAME);
        assertNotNull(anchors, "the hammer has its swing anchors");
        JsonArray trail = anchors.getAsJsonArray("blades").get(0).getAsJsonObject().getAsJsonArray("trail");
        boolean throughCore = false;
        GeoBone core = bone(model, "core");
        for (int index = 0; index < trail.size(); index++) {
            float z = trail.get(index).getAsJsonArray().get(2).getAsFloat();
            throughCore |= Math.abs(z - core.pivotZ()) < 1.0e-3f;
        }
        assertTrue(throughCore, "the swing's trail runs through the core");
        assertEquals(0.0f, weaponY(core), 1.0e-3f, "the core sits on the shaft's line");
        float tip = Math.abs(anchors.getAsJsonArray("blade_tip").get(2).getAsFloat());
        assertTrue(tip > -core.pivotZ() && tip < -core.pivotZ() + 10.0f, "the tip is just past the core");
        float tideFaceY = weaponY(bone(model, "face"));
        assertTrue(tideFaceY > 4.0f && tideFaceY < 5.5f,
                "the tide face is attached to the head's +y surface, not floating beyond it");
        assertTrue(!model.hasBone("film_head"), "the head has one outer shell, not a duplicate full-size film shell");
        assertTrue(weaponY(bone(model, "crest")) < 0.0f, "the crest strikes along -y");
        JsonArray edges = anchors.getAsJsonArray("blades").get(0).getAsJsonObject().getAsJsonArray("edges");
        float faceEdge = edges.get(0).getAsJsonObject().getAsJsonArray("points").get(0).getAsJsonArray().get(1)
                .getAsFloat();
        float crestEdge = edges.get(1).getAsJsonObject().getAsJsonArray("points").get(0).getAsJsonArray().get(1)
                .getAsFloat();
        assertTrue(faceEdge > 0.0f && crestEdge < 0.0f, "the anchors' edges are on the same sides as the model's");
    }

    @Test
    void everyMoveHasItsAnimationAsLongAsTheServersMove() throws IOException {
        List<String> warnings = new ArrayList<>();
        Map<String, GeoAnimation> animations = animations(warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        GeoModel model = model(new ArrayList<>());
        WarriorWeaponSpec spec = WarriorSpecs.TIDAL_BREAKER;
        for (WarriorMove move : List.of(WarriorMove.EQUIP, WarriorMove.COMBO_1, WarriorMove.COMBO_2,
                WarriorMove.COMBO_3, WarriorMove.COMBO_4, WarriorMove.AIR, WarriorMove.CHARGED,
                WarriorMove.SPECIAL)) {
            GeoAnimation animation = animation(animations, TidalBreakerHead.forMove(move, false));
            assertEquals(seconds(spec, move), animation.length(), 1.0e-4f, move + " runs as long as the server's");
            assertEquals(LoopMode.HOLD_ON_LAST_FRAME, animation.loop(), move + " holds its last frame");
        }
        GeoAnimation ultimate = animation(animations, TidalBreakerHead.forMove(WarriorMove.CHARGE, true));
        assertEquals((TideRules.WORLD_RAISE_TICKS + TideRules.WORLD_RECOVERY_TICKS) / TICKS_PER_SECOND,
                ultimate.length(), 1.0e-4f, "World Tidebreaker runs through the raise, the slam and the recovery");
        assertEquals(1.0f, animation(animations, TidalBreakerHead.CHARGE).length(), 1.0e-4f,
                "the charge is scrubbed by the charge reached, 0..1");
        assertEquals(TidalBreakerHead.MAX_PRESSURE, animation(animations, TidalBreakerHead.PRESSURE).length(),
                1.0e-4f, "the gauge is scrubbed by the stacks, a second a stack");
        for (GeoAnimation animation : animations.values()) {
            assertTrue(AnimationController.missingBones(model, animation).isEmpty(),
                    animation.name() + " moves only the hammer's bones");
        }
        float[] start = new float[3];
        float[] end = new float[3];
        float circle = (float) (Math.PI * 2.0);
        for (String loop : List.of(TidalBreakerHead.IDLE, TidalBreakerHead.SPRINT)) {
            GeoAnimation animation = animation(animations, loop);
            assertEquals(LoopMode.LOOP, animation.loop(), loop + " loops");
            for (BoneAnimation track : animation.bones()) {
                KeyframeTrack[] channels = {track.rotation(), track.position(), track.scale()};
                for (int channel = 0; channel < channels.length; channel++) {
                    if (channels[channel] == null) {
                        continue;
                    }
                    channels[channel].sample(0.0f, start);
                    channels[channel].sample(animation.length(), end);
                    for (int axis = 0; axis < 3; axis++) {
                        float gap = Math.abs(start[axis] - end[axis]);
                        if (channel == 0) {
                            gap %= circle;
                            gap = Math.min(gap, circle - gap);
                        }
                        assertTrue(gap < 1.0e-3f, loop + " " + track.bone() + " loops without a jump");
                    }
                }
            }
        }
    }

    @Test
    void theGaugeShowsOneRingPerStack() throws IOException {
        GeoAnimation pressure = animation(animations(new ArrayList<>()), TidalBreakerHead.PRESSURE);
        float[] scale = new float[3];
        for (int stacks = 0; stacks <= TidalBreakerHead.MAX_PRESSURE; stacks++) {
            for (int ring = 0; ring < TidalBreakerHead.MAX_PRESSURE; ring++) {
                KeyframeTrack track = null;
                for (BoneAnimation bone : pressure.bones()) {
                    if (bone.bone().equals("pressure_" + ring)) {
                        track = bone.scale();
                    }
                }
                assertNotNull(track, "the gauge scales ring " + ring);
                track.sample(stacks, scale);
                if (ring < stacks) {
                    assertEquals(1.0f, scale[0], 1.0e-3f, stacks + " stacks show ring " + ring);
                } else {
                    assertTrue(scale[0] < 0.01f, stacks + " stacks hide ring " + ring);
                }
            }
        }
    }

    @Test
    void theHeadPicksItsAnimationAndEasesThePressure() {
        assertEquals("swing", TidalBreakerHead.forMove(WarriorMove.COMBO_2, false));
        assertEquals("heavy", TidalBreakerHead.forMove(WarriorMove.COMBO_4, false));
        assertEquals("landing", TidalBreakerHead.forMove(WarriorMove.AIR, false));
        assertEquals(TidalBreakerHead.CHARGE, TidalBreakerHead.forMove(WarriorMove.CHARGE, false));
        assertEquals(TidalBreakerHead.ULTIMATE, TidalBreakerHead.forMove(WarriorMove.CHARGE, true));
        assertNull(TidalBreakerHead.forMove(WarriorMove.CANCEL, false), "a cancel leaves the head to its idle");
        assertEquals("animation.warrior.tidal_breaker.idle", TidalBreakerHead.animation(TidalBreakerHead.IDLE));
        assertEquals(3.0f, TidalBreakerHead.follow(Float.NaN, 3, 0.0f), 1.0e-6f, "a new gauge starts at the stacks");
        assertEquals(1.0f, TidalBreakerHead.follow(0.0f, 5, 0.25f), 1.0e-5f, "it rises at its rate");
        assertEquals(5.0f, TidalBreakerHead.follow(4.9f, 5, 0.25f), 1.0e-6f, "and stops at the stacks");
        assertEquals(4.0f, TidalBreakerHead.follow(5.0f, 0, 0.25f), 1.0e-5f, "it drains at the same rate");
        assertEquals(5.0f, TidalBreakerHead.follow(2.0f, 9, 10.0f), 1.0e-6f, "never above five");
        assertEquals(4.0f, TidalBreakerHead.follow(2.0f, 4, -1.0f), 1.0e-6f,
                "time running backwards starts again at the stacks");
    }
}
