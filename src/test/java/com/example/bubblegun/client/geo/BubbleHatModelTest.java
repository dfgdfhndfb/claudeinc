package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.motion.HatMotion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The shipped bubble hat: its model bakes to exactly the boxes and texture strips of the old hand-written hat, so
 * the textures painted for it fit, and its animations load without warnings.
 */
class BubbleHatModelTest {

    private static final float EPSILON = 1.0e-4f;
    /** The old hat was drawn 8 pixels above the head's pivot (the top of the head). */
    private static final float HEAD_TOP = -8.0f;

    private static Reader resource(String path) {
        InputStream stream = BubbleHatModelTest.class.getResourceAsStream(path);
        assertNotNull(stream, path + " is not on the class path");
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    @Test
    void bakesToTheOldHatsBoxes() throws IOException {
        List<String> warnings = new ArrayList<>();
        GeoModel model = GeoModelParser.read("geo/bubble_hat.geo.json",
                resource("/assets/bubblegun/geo/bubble_hat.geo.json"),
                Map.of("bubble", GeoLayer.TRANSLUCENT, "crown", GeoLayer.CUTOUT), warnings::add);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(128, model.textureWidth());
        assertEquals(64, model.textureHeight());
        GeoBone head = model.bone(model.boneIndex("head"));
        assertEquals(0.0f, head.pivotY(), EPSILON);
        for (RigSpec.Part part : HatMotion.SPEC.parts()) {
            GeoBone bone = model.bone(model.boneIndex(part.name()));
            assertEquals(HEAD_TOP, bone.pivotY(), EPSILON, part.name() + " pivot");
            assertEquals(part.cuboids().size() * 6, bone.quads().size(), part.name() + " faces");
            for (int box = 0; box < part.cuboids().size(); box++) {
                RigSpec.Cuboid cuboid = part.cuboids().get(box);
                // The north face (fourth of each box) spans the box's width and height and its texture strip.
                GeoQuad north = bone.quads().get(box * 6 + 3);
                float minX = Float.MAX_VALUE;
                float minY = Float.MAX_VALUE;
                float minU = Float.MAX_VALUE;
                float minV = Float.MAX_VALUE;
                for (int corner = 0; corner < 4; corner++) {
                    minX = Math.min(minX, north.position(corner, 0));
                    minY = Math.min(minY, north.position(corner, 1));
                    minU = Math.min(minU, north.u(corner));
                    minV = Math.min(minV, north.v(corner));
                }
                String where = part.name() + " box " + box;
                assertEquals(cuboid.x(), minX, EPSILON, where + " x");
                assertEquals(cuboid.y(), minY, EPSILON, where + " y");
                assertEquals(cuboid.z(), north.position(0, 2), EPSILON, where + " z");
                assertEquals((cuboid.u() + cuboid.sizeZ()) / 128.0f, minU, EPSILON, where + " u");
                assertEquals((cuboid.v() + cuboid.sizeZ()) / 64.0f, minV, EPSILON, where + " v");
            }
        }
        assertEquals(GeoLayer.CUTOUT, model.bone(model.boneIndex("band")).layer());
        assertEquals(GeoLayer.TRANSLUCENT, model.bone(model.boneIndex("bubble")).layer());
        assertEquals(GeoLayer.CUTOUT, model.bone(model.boneIndex("crown")).layer());
    }

    @Test
    void itsAnimationsLoadCleanlyAndMoveItsBones() throws IOException {
        List<String> warnings = new ArrayList<>();
        Map<String, GeoAnimation> animations;
        try (Reader reader = resource("/assets/bubblegun/animations/bubble_hat.animation.json")) {
            animations = GeoAnimationParser.parse("animations/bubble_hat.animation.json", reader, warnings::add);
        }
        assertTrue(warnings.isEmpty(), warnings.toString());
        GeoModel model;
        try (Reader reader = resource("/assets/bubblegun/geo/bubble_hat.geo.json")) {
            model = GeoModelParser.parse("geo/bubble_hat.geo.json", reader, Map.of(), warning -> { });
        }
        for (String name : List.of("animation.bubble_hat.idle", "animation.bubble_hat.walk",
                "animation.bubble_hat.minions")) {
            GeoAnimation animation = animations.get(name);
            assertNotNull(animation, name);
            assertEquals(LoopMode.LOOP, animation.loop());
            assertTrue(AnimationController.missingBones(model, animation).isEmpty(), name);
        }
    }
}
