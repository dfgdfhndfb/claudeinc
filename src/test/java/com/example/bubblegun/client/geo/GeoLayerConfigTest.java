package com.example.bubblegun.client.geo;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Surface configs: patterns and their precedence, sphere shading, draw distances, and broken entries. */
class GeoLayerConfigTest {

    private static final float EPSILON = 1.0e-5f;

    private static GeoLayerConfig config(String json, List<String> warnings) {
        return GeoLayerConfig.parse("test.layers.json", JsonParser.parseString(json), warnings::add);
    }

    @Test
    void patternsMatchNamesPrefixesAndSuffixes() {
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = config("{\"bones\": {\"bubble\": \"iridescent\", \"channel_*\": \"channel\","
                + " \"*_plate\": \"pearl\", \"*\": \"cutout\"}}", warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(Optional.of(GeoLayer.IRIDESCENT), config.layer("bubble"));
        assertEquals(Optional.of(GeoLayer.CHANNEL), config.layer("channel_spine"));
        assertEquals(Optional.of(GeoLayer.PEARL), config.layer("shoulder_plate"));
        assertEquals(Optional.of(GeoLayer.CUTOUT), config.layer("anything"));
    }

    @Test
    void exactNamesBeatPatternsAndLongerPatternsBeatShorterOnes() {
        GeoLayerConfig config = config("{\"bones\": {\"plate_*\": \"pearl\", \"plate_glow_*\": \"emissive\","
                + " \"plate_glow_core\": \"channel\"}}", new ArrayList<>());
        assertEquals(Optional.of(GeoLayer.PEARL), config.layer("plate_left"));
        assertEquals(Optional.of(GeoLayer.EMISSIVE), config.layer("plate_glow_left"));
        assertEquals(Optional.of(GeoLayer.CHANNEL), config.layer("plate_glow_core"));
        assertEquals(Optional.empty(), config.layer("gorget"));
    }

    @Test
    void readsSphereShadingAndDrawDistances() {
        GeoLayerConfig config = config("{\"radial_normals\": [\"bubble\", \"bubble_*\"],"
                + " \"lod\": {\"filigree_*\": 16, \"inclusion_tiny\": 8.5}}", new ArrayList<>());
        assertTrue(config.radialNormals("bubble"));
        assertTrue(config.radialNormals("bubble_inner"));
        assertFalse(config.radialNormals("rim"));
        assertEquals(16.0f, config.lodDistance("filigree_left"), EPSILON);
        assertEquals(8.5f, config.lodDistance("inclusion_tiny"), EPSILON);
        assertEquals(Float.POSITIVE_INFINITY, config.lodDistance("plate"), 0.0f);
    }

    @Test
    void brokenEntriesAreReportedAndSkipped() {
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = config("{\"bones\": {\"a\": \"lava\", \"b\": 3, \"c*d\": \"pearl\","
                + " \"good\": \"pearl\"}, \"radial_normals\": \"bubble\", \"lod\": {\"x\": -1, \"y\": \"far\"}}",
                warnings);
        assertEquals(6, warnings.size(), warnings.toString());
        assertEquals(Optional.of(GeoLayer.PEARL), config.layer("good"));
        assertEquals(Optional.empty(), config.layer("a"));
        assertFalse(config.radialNormals("bubble"));
        assertEquals(Float.POSITIVE_INFINITY, config.lodDistance("x"), 0.0f);
    }

    @Test
    void aConfigThatIsNotAnObjectIsIgnored() {
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = config("[1, 2]", warnings);
        assertEquals(1, warnings.size());
        assertEquals(Optional.empty(), config.layer("anything"));
    }

    @Test
    void newLayerNamesAndSuffixes() {
        assertEquals(GeoLayer.IRIDESCENT, GeoLayer.byName("crystal"));
        assertEquals(GeoLayer.CHANNEL, GeoLayer.byName("Channel"));
        assertEquals(Optional.of(GeoLayer.IRIDESCENT), GeoLayer.fromSuffix("shard_crystal"));
        assertEquals(Optional.of(GeoLayer.PEARL), GeoLayer.fromSuffix("pauldron_pearl"));
        assertEquals(Optional.of(GeoLayer.CHANNEL), GeoLayer.fromSuffix("spine_channel"));
    }

    @Test
    void theParserAppliesTheConfigToBones() {
        String json = GeoModelParserTest.model("{\"name\":\"body\"},{\"name\":\"bubble\",\"parent\":\"body\"},"
                + "{\"name\":\"filigree_a\",\"parent\":\"body\"},{\"name\":\"channel_a\",\"parent\":\"body\"},"
                + "{\"name\":\"spark\",\"parent\":\"channel_a\"}");
        GeoLayerConfig config = config("{\"bones\": {\"bubble\": \"iridescent\", \"channel_*\": \"channel\"},"
                + " \"radial_normals\": [\"bubble\"], \"lod\": {\"filigree_*\": 12}}", new ArrayList<>());
        List<String> warnings = new ArrayList<>();
        GeoModel model = GeoModelParser.parse("test.geo.json", new StringReader(json), config, warnings::add);
        assertTrue(warnings.isEmpty(), warnings.toString());
        GeoBone bubble = model.bone(model.boneIndex("bubble"));
        assertEquals(GeoLayer.IRIDESCENT, bubble.layer());
        assertTrue(bubble.radialNormals());
        assertEquals(12.0f, model.bone(model.boneIndex("filigree_a")).lodDistance(), EPSILON);
        assertEquals(GeoLayer.CHANNEL, model.bone(model.boneIndex("spark")).layer(), "children inherit");
        assertFalse(model.bone(model.boneIndex("body")).radialNormals());
    }

    @Test
    void theParserWarnsAboutExactNamesTheModelLacks() {
        String json = GeoModelParserTest.model("{\"name\":\"body\"}");
        GeoLayerConfig config = config("{\"bones\": {\"ghost\": \"pearl\", \"plate_*\": \"pearl\"}}",
                new ArrayList<>());
        List<String> warnings = new ArrayList<>();
        GeoModelParser.parse("test.geo.json", new StringReader(json), config, warnings::add);
        assertEquals(1, warnings.size(), "patterns that match nothing are fine; a missing name is not");
    }

    @Test
    void sphereBonesTakeTheirSizeFromTheirCubes() {
        String json = GeoModelParserTest.model("{\"name\":\"bubble\",\"pivot\":[0,30,0],\"cubes\":["
                + "{\"origin\":[-6,24,-6],\"size\":[12,12,12],\"uv\":[0,0]}]},{\"name\":\"empty\"}");
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = config("{\"spheres\": {\"bubble\": {\"tint\": \"#66FFB43C\", \"film\": 420},"
                + " \"empty\": {}}}", warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        GeoModel model = GeoModelParser.parse("test.geo.json", new StringReader(json), config, warnings::add);
        GeoSphere sphere = model.bone(model.boneIndex("bubble")).sphere();
        assertEquals(6.0f, sphere.radius(), EPSILON);
        assertEquals(0x66FFB43C, sphere.tint());
        assertEquals(420.0f, sphere.film(), EPSILON);
        assertEquals(null, model.bone(model.boneIndex("empty")).sphere());
        assertEquals(1, warnings.size(), "a sphere bone without cubes is reported");
    }

    @Test
    void brokenSphereStylesAreReported() {
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = config("{\"spheres\": {\"a\": 3, \"b\": {\"tint\": \"blue\"},"
                + " \"c\": {\"film\": -2}, \"d\": {}}}", warnings);
        assertEquals(3, warnings.size(), warnings.toString());
        assertEquals(null, config.sphere("a"));
        assertEquals(400.0f, config.sphere("d").film(), EPSILON);
    }
}
