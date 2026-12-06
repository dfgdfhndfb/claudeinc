package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reading and baking Bedrock models: coordinates, UVs, hierarchy, layers and broken files. */
class GeoModelParserTest {

    private static final float EPSILON = 1.0e-4f;

    /** A model file around the given bones (texture 64x64). */
    static String model(String bones) {
        return "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{\"identifier\":"
                + "\"geometry.test\",\"texture_width\":64,\"texture_height\":64},\"bones\":[" + bones + "]}]}";
    }

    static GeoModel parse(String json) {
        return GeoModelParser.parse("test.geo.json", new StringReader(json), Map.of(), warning -> { });
    }

    private static float min(GeoQuad quad, int axis) {
        float min = Float.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            min = Math.min(min, quad.position(corner, axis));
        }
        return min;
    }

    private static float max(GeoQuad quad, int axis) {
        float max = -Float.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            max = Math.max(max, quad.position(corner, axis));
        }
        return max;
    }

    /** The extent of all of a bone's corners on one axis, {min, max}. */
    private static float[] extent(GeoBone bone, int axis) {
        float lo = Float.MAX_VALUE;
        float hi = -Float.MAX_VALUE;
        for (GeoQuad quad : bone.quads()) {
            lo = Math.min(lo, min(quad, axis));
            hi = Math.max(hi, max(quad, axis));
        }
        return new float[] {lo, hi};
    }

    @Test
    void convertsTheGameHeadAndArm() {
        // The game's own player head and right arm, as Blockbench writes them.
        GeoModel model = parse(model(
                "{\"name\":\"head\",\"pivot\":[0,24,0],\"cubes\":[{\"origin\":[-4,24,-4],\"size\":[8,8,8],"
                        + "\"uv\":[0,0]}]},"
                        + "{\"name\":\"right_arm\",\"pivot\":[-5,22,0],\"cubes\":[{\"origin\":[-8,12,-2],"
                        + "\"size\":[4,12,4],\"uv\":[40,16]}]}"));
        GeoBone head = model.bone(model.boneIndex("head"));
        assertEquals(0.0f, head.pivotY(), EPSILON);
        assertEquals(-8.0f, extent(head, 1)[0], EPSILON);
        assertEquals(0.0f, extent(head, 1)[1], EPSILON);
        GeoBone arm = model.bone(model.boneIndex("right_arm"));
        // The game: pivot (-5, 2, 0), box from (-3, -2, -2) sized (4, 12, 4).
        assertEquals(-5.0f, arm.pivotX(), EPSILON);
        assertEquals(2.0f, arm.pivotY(), EPSILON);
        assertEquals(-3.0f, extent(arm, 0)[0], EPSILON);
        assertEquals(1.0f, extent(arm, 0)[1], EPSILON);
        assertEquals(-2.0f, extent(arm, 1)[0], EPSILON);
        assertEquals(10.0f, extent(arm, 1)[1], EPSILON);
        assertEquals(6, arm.quads().size());
    }

    @Test
    void keepsTheRightSideOnTheRight() {
        // A cube on the file's +x side stays on +x: nothing is mirrored.
        GeoModel model = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[2,0,0],\"size\":[2,1,1]}]}"));
        float[] x = extent(model.bone(0), 0);
        assertEquals(2.0f, x[0], EPSILON);
        assertEquals(4.0f, x[1], EPSILON);
    }

    @Test
    void laysBoxUvOutLikeTheGame() {
        GeoModel model = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[0,0,0],\"size\":[2,3,4],"
                + "\"uv\":[10,20]}]}"));
        List<GeoQuad> quads = model.bone(0).quads();
        // The game's order: top (its DOWN), bottom, -x, north, +x, south; strips from u = 10, v = 20.
        float[][] expected = {
            {14, 20, 16, 24}, {16, 20, 18, 24}, {10, 24, 14, 27}, {14, 24, 16, 27}, {16, 24, 20, 27},
            {20, 24, 22, 27}
        };
        for (int face = 0; face < 6; face++) {
            GeoQuad quad = quads.get(face);
            float uMin = Math.min(Math.min(quad.u(0), quad.u(1)), quad.u(2)) * 64;
            float uMax = Math.max(Math.max(quad.u(0), quad.u(1)), quad.u(2)) * 64;
            float vMin = Math.min(Math.min(quad.v(0), quad.v(1)), quad.v(2)) * 64;
            float vMax = Math.max(Math.max(quad.v(0), quad.v(1)), quad.v(2)) * 64;
            assertEquals(expected[face][0], uMin, EPSILON, "face " + face + " u from");
            assertEquals(expected[face][2], uMax, EPSILON, "face " + face + " u to");
            assertEquals(expected[face][1], vMin, EPSILON, "face " + face + " v from");
            assertEquals(expected[face][3], vMax, EPSILON, "face " + face + " v to");
        }
        // The north face: its first corner is at the top right of its strip, as in the game.
        GeoQuad north = quads.get(3);
        assertEquals(16.0f / 64, north.u(0), EPSILON);
        assertEquals(24.0f / 64, north.v(0), EPSILON);
        assertEquals(-1.0f, north.normalZ(), EPSILON);
    }

    @Test
    void mirrorFlipsCornersAndNormals() {
        GeoModel plain = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[0,0,0],\"size\":[2,2,2]}]}"));
        GeoModel mirrored = parse(model("{\"name\":\"b\",\"mirror\":true,\"cubes\":[{\"origin\":[0,0,0],"
                + "\"size\":[2,2,2]}]}"));
        GeoQuad a = plain.bone(0).quads().get(2);
        GeoQuad b = mirrored.bone(0).quads().get(2);
        assertEquals(-a.normalX(), b.normalX(), EPSILON);
        // Same box, the faces wound the other way round.
        assertEquals(extent(plain.bone(0), 0)[0], extent(mirrored.bone(0), 0)[0], EPSILON);
        assertEquals(a.u(0), b.u(3), EPSILON);
    }

    @Test
    void perFaceUvDrawsOnlyNamedFaces() {
        GeoModel model = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[0,0,0],\"size\":[4,4,4],\"uv\":{"
                + "\"north\":{\"uv\":[8,8],\"uv_size\":[4,4]},\"up\":{\"uv\":[0,0],\"uv_size\":[4,4]}}}]}"));
        List<GeoQuad> quads = model.bone(0).quads();
        assertEquals(2, quads.size());
        GeoQuad north = quads.get(1);
        assertEquals(12.0f / 64, north.u(0), EPSILON);
        assertEquals(8.0f / 64, north.u(1), EPSILON);
    }

    @Test
    void inflateGrowsTheBox() {
        GeoModel model = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[0,0,0],\"size\":[2,2,2],"
                + "\"inflate\":0.5}]}"));
        float[] x = extent(model.bone(0), 0);
        assertEquals(-0.5f, x[0], EPSILON);
        assertEquals(2.5f, x[1], EPSILON);
    }

    @Test
    void turnsACubeAboutItsPivot() {
        // A 4x1x1 bar along +x, turned a quarter about y round its own start: it now runs along z.
        GeoModel model = parse(model("{\"name\":\"b\",\"cubes\":[{\"origin\":[0,0,0],\"size\":[4,1,1],"
                + "\"pivot\":[0,0,0],\"rotation\":[0,90,0]}]}"));
        float[] x = extent(model.bone(0), 0);
        float[] z = extent(model.bone(0), 2);
        assertEquals(1.0f, x[1] - x[0], 1.0e-3f);
        assertEquals(4.0f, z[1] - z[0], 1.0e-3f);
    }

    @Test
    void ordersParentsFirstAndConvertsRotations() {
        GeoModel model = parse(model("{\"name\":\"child\",\"parent\":\"root\",\"rotation\":[90,0,-45]},"
                + "{\"name\":\"root\",\"pivot\":[1,2,3]}"));
        assertEquals(0, model.boneIndex("root"));
        assertEquals(1, model.boneIndex("child"));
        assertEquals(0, model.bone(1).parent());
        assertEquals((float) Math.PI / 2, model.bone(1).rotX(), EPSILON);
        assertEquals((float) -Math.PI / 4, model.bone(1).rotZ(), EPSILON);
        assertEquals(22.0f, model.bone(0).pivotY(), EPSILON);
        assertEquals(-1, model.boneIndex("missing"));
        assertFalse(model.hasBone("missing"));
    }

    @Test
    void picksLayersFromSuffixesConfigAndParents() {
        String json = model("{\"name\":\"shell\"},{\"name\":\"core_glow\",\"parent\":\"shell\"},"
                + "{\"name\":\"spark\",\"parent\":\"core_glow\"},{\"name\":\"bubble\"}");
        GeoModel model = GeoModelParser.parse("test.geo.json", new StringReader(json),
                Map.of("bubble", GeoLayer.TRANSLUCENT), warning -> { });
        assertEquals(GeoLayer.CUTOUT, model.bone(model.boneIndex("shell")).layer());
        assertEquals(GeoLayer.EMISSIVE, model.bone(model.boneIndex("core_glow")).layer());
        assertEquals(GeoLayer.EMISSIVE, model.bone(model.boneIndex("spark")).layer());
        assertEquals(GeoLayer.TRANSLUCENT, model.bone(model.boneIndex("bubble")).layer());
    }

    @Test
    void acceptsAModelWithoutBones() {
        assertEquals(0, parse(model("")).boneCount());
    }

    @Test
    void warnsAboutExtraGeometriesAndUnknownConfiguredBones() {
        String json = "{\"format_version\":\"1.16.0\",\"minecraft:geometry\":["
                + "{\"description\":{\"identifier\":\"a\",\"texture_width\":16,\"texture_height\":16}},"
                + "{\"description\":{\"identifier\":\"b\",\"texture_width\":16,\"texture_height\":16}}]}";
        List<String> warnings = new ArrayList<>();
        GeoModel model = GeoModelParser.parse("test.geo.json", new StringReader(json),
                Map.of("ghost", GeoLayer.EMISSIVE), warnings::add);
        assertEquals("a", model.identifier());
        assertEquals(2, warnings.size());
    }

    @Test
    void rejectsBrokenFiles() {
        String[] broken = {
            "{not json",
            "[]",
            "{\"format_version\":\"1.8.0\",\"geometry.old\":{}}",
            "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[]}",
            model("{\"name\":\"a\",\"parent\":\"nobody\"}"),
            model("{\"name\":\"a\",\"parent\":\"b\"},{\"name\":\"b\",\"parent\":\"a\"}"),
            model("{\"name\":\"a\"},{\"name\":\"a\"}"),
            model("{\"name\":\"a\",\"cubes\":[{\"origin\":[0,0,0]}]}"),
            model("{\"name\":\"a\",\"pivot\":[0,\"x\",0]}"),
            model("{\"name\":\"a\",\"pivot\":[0,0]}"),
            model("{\"pivot\":[0,0,0]}"),
            "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{\"identifier\":\"a\","
                    + "\"texture_width\":0,\"texture_height\":16}}]}",
        };
        for (String json : broken) {
            GeoFormatException exception = assertThrows(GeoFormatException.class, () -> parse(json));
            assertEquals("test.geo.json", exception.source());
            assertTrue(exception.getMessage().startsWith("test.geo.json: "), exception.getMessage());
        }
    }

    @Test
    void comparesFormatVersions() {
        int[] minimum = {1, 12, 0};
        assertTrue(GeoModelParser.atLeast("1.12.0", minimum));
        assertTrue(GeoModelParser.atLeast("1.21.0", minimum));
        assertTrue(GeoModelParser.atLeast("2", minimum));
        assertFalse(GeoModelParser.atLeast("1.8.0", minimum));
        assertFalse(GeoModelParser.atLeast("one", minimum));
    }
}
