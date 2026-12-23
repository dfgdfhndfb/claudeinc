package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.ultimate.logic.AbyssHandLook;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandRole;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * The abyss hand of the Hands of the Abyss as the game loads it: its model parses cleanly with its layers, has the
 * bones the contract names with their joints chained and pivoted where they turn, is about five blocks tall above
 * the ground, and has every action's animation at the contract's length, looping or holding as it should, moving
 * only its own bones and keeping sane sizes.
 */
class AbyssHandModelTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final List<String> FINGERS = List.of("thumb", "index", "middle", "ring", "pinky");
    /** Animations in which parts may shrink away: the hand sinks, breaks apart, or is still under the ground. */
    private static final Set<HandAction> VANISHING = Set.of(HandAction.BREAK, HandAction.SINK, HandAction.EMERGE);

    private static GeoModel model(List<String> warnings) throws IOException {
        Path geo = ASSETS.resolve("geo/" + AbyssHandLook.MODEL + ".geo.json");
        Path layers = ASSETS.resolve("geo/" + AbyssHandLook.MODEL + ".layers.json");
        GeoLayerConfig config;
        try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
            config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warnings::add);
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config, warnings::add);
        }
    }

    private static Map<String, GeoAnimation> animations(List<String> warnings) throws IOException {
        Path file = ASSETS.resolve("animations/" + AbyssHandLook.MODEL + ".animation.json");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return GeoAnimationParser.parse(file.toString(), reader, warnings::add);
        }
    }

    private static GeoBone bone(GeoModel model, String name) {
        assertTrue(model.hasBone(name), "the hand has " + name);
        return model.bone(model.boneIndex(name));
    }

    /** The height of a bone's pivot above the ground, pixels (model space has y down, the ground at 24). */
    private static float height(GeoBone bone) {
        return 24.0f - bone.pivotY();
    }

    @Test
    void theModelLoadsWithItsBonesChainedAndItsTexture() throws IOException {
        List<String> warnings = new ArrayList<>();
        GeoModel model = model(warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertTrue(Files.isRegularFile(ASSETS.resolve(AbyssHandLook.TEXTURE)), "the hand has its texture");
        GeoBone root = bone(model, "root");
        assertTrue(root.isRoot());
        assertEquals(0.0f, height(root), 1.0e-4f, "the root pivots on the ground");
        GeoBone wrist = bone(model, "wrist");
        GeoBone palm = bone(model, "palm");
        assertEquals(model.boneIndex("wrist"), palm.parent(), "the palm turns at the wrist");
        assertTrue(height(wrist) > 10.0f && height(palm) > height(wrist), "the wrist is above the ground, the palm"
                + " above it");
        for (String layer : List.of("shell", "core")) {
            assertEquals(model.boneIndex("root"), bone(model, layer).parent(), layer + " hangs from the root");
        }
        for (String finger : FINGERS) {
            int parent = model.boneIndex("palm");
            for (int joint = 0; joint < 3; joint++) {
                GeoBone part = bone(model, finger + "_" + joint);
                assertEquals(parent, part.parent(), finger + "_" + joint + " is chained to the bone before it");
                if (joint > 0) {
                    assertTrue(height(part) > height(model.bone(parent)) - 1.0e-3f,
                            finger + "_" + joint + " pivots further out along its finger");
                }
                parent = model.boneIndex(finger + "_" + joint);
            }
        }
        assertNotNull(bone(model, "orb_core_abyss").sphere(), "the abyssal eye is a sphere");
        assertEquals(GeoLayer.TRANSLUCENT, bone(model, "liquid_shell").layer(), "the shell's water is see-through");
        assertEquals(GeoLayer.CHANNEL, bone(model, "channel_index_0").layer(), "the veins glow");
    }

    @Test
    void theHandStandsAboutFiveBlocksTall() throws IOException {
        GeoModel model = model(new ArrayList<>());
        float top = Float.NEGATIVE_INFINITY;
        for (GeoBone bone : model.bones()) {
            for (GeoQuad quad : bone.quads()) {
                for (int corner = 0; corner < 4; corner++) {
                    top = Math.max(top, 24.0f - (bone.pivotY() + quad.position(corner, 1)));
                }
            }
        }
        // Quads are measured without their bones' turns (the fingers curl a little at rest).
        assertTrue(top > 68.0f && top < 90.0f, "the hand stands " + top / 16.0f + " blocks above the ground");
    }

    @Test
    void everyActionHasItsAnimationAtTheContractsLength() throws IOException {
        List<String> warnings = new ArrayList<>();
        Map<String, GeoAnimation> animations = animations(warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        Set<String> bones = new HashSet<>();
        for (GeoBone bone : model(new ArrayList<>()).bones()) {
            bones.add(bone.name());
        }
        assertEquals(HandAction.values().length, animations.size(), "one animation per action");
        float[] sample = new float[3];
        float[] last = new float[3];
        for (HandAction action : HandAction.values()) {
            GeoAnimation animation = animations.get(AbyssHandLook.animation(action));
            assertNotNull(animation, action + " has its animation");
            // A one-shot runs exactly as long as the server keeps the hand at it.
            assertEquals(AbyssHandLook.animationSeconds(action), animation.length(), 1.0e-4f, action + " length");
            if (!action.loops()) {
                assertEquals(action.ticks() / 20.0f, animation.length(), 1.0e-4f, action + " matches the server");
            }
            assertEquals(action.loops() ? LoopMode.LOOP : LoopMode.HOLD_ON_LAST_FRAME, animation.loop(),
                    action + " loops or holds");
            assertFalse(animation.bones().isEmpty(), action + " moves something");
            for (BoneAnimation track : animation.bones()) {
                assertTrue(bones.contains(track.bone()), action + " moves a bone the hand lacks: " + track.bone());
                KeyframeTrack[] channels = {track.rotation(), track.position(), track.scale()};
                for (int channel = 0; channel < channels.length; channel++) {
                    if (channels[channel] == null) {
                        continue;
                    }
                    if (action.loops()) {
                        channels[channel].sample(0.0f, sample);
                        channels[channel].sample(animation.length(), last);
                        for (int axis = 0; axis < 3; axis++) {
                            assertEquals(sample[axis], last[axis], 1.0e-3f,
                                    action + " " + track.bone() + " loops without a jump");
                        }
                    }
                    if (channel != 2) {
                        continue;
                    }
                    for (int step = 0; step <= 40; step++) {
                        channels[channel].sample(animation.length() * step / 40.0f, sample);
                        for (float value : sample) {
                            assertTrue(value >= -0.01f && value < 1.8f, action + " scales " + track.bone()
                                    + " to " + value);
                            assertTrue(VANISHING.contains(action) || value > 0.3f, action + " shrinks "
                                    + track.bone() + " to " + value);
                        }
                    }
                }
            }
        }
    }

    @Test
    void theHandsAnimationsRolesAndBlendsFollowTheTrackedData() {
        assertEquals("animation.ultimate.abyss_hand.clutch_raise", AbyssHandLook.animation(HandAction.CLUTCH_RAISE));
        for (HandRole role : HandRole.values()) {
            assertEquals(role == HandRole.TWIN_LEFT || role == HandRole.CRUSHING_LEFT, AbyssHandLook.mirrored(role),
                    role.toString());
        }
        assertEquals(0.525f, AbyssHandLook.seconds(30, 20, 0.5f), 1.0e-5f);
        assertEquals(0.0f, AbyssHandLook.seconds(10, 20, 0.5f), 1.0e-5f, "a start not reached yet is now");
        assertEquals(0.0f, AbyssHandLook.blend(0.0f), 1.0e-6f);
        assertEquals(0.5f, AbyssHandLook.blend(AbyssHandLook.BLEND_SECONDS / 2.0f), 1.0e-5f);
        assertEquals(1.0f, AbyssHandLook.blend(1.0f), 1.0e-6f);
        assertEquals(0.0f, AbyssHandLook.blend(Float.NaN), 1.0e-6f);
    }
}
