package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reading animation files: values and their conversion, loop modes, Molang and broken files. */
class GeoAnimationParserTest {

    private static final float EPSILON = 1.0e-5f;

    static Map<String, GeoAnimation> parse(String json, List<String> warnings) {
        return GeoAnimationParser.parse("test.animation.json", new StringReader(json), warnings::add);
    }

    @Test
    void readsKeyframesAndConvertsThem() {
        String json = "{\"format_version\":\"1.8.0\",\"animations\":{\"animation.test.idle\":{\"loop\":true,"
                + "\"animation_length\":2.0,\"bones\":{\"bubble\":{"
                + "\"rotation\":{\"0.0\":[0,0,0],\"1.0\":{\"post\":[90,0,0],\"lerp_mode\":\"catmullrom\"}},"
                + "\"position\":[1,2,3],\"scale\":{\"0\":1,\"2\":\"1.5\"}}}}}}";
        List<String> warnings = new ArrayList<>();
        GeoAnimation idle = parse(json, warnings).get("animation.test.idle");
        assertTrue(warnings.isEmpty());
        assertEquals(LoopMode.LOOP, idle.loop());
        assertEquals(2.0f, idle.length(), EPSILON);
        BoneAnimation bubble = idle.bones().get(0);
        float[] out = new float[3];
        bubble.rotation().sample(1.0f, out);
        assertEquals((float) (Math.PI / 2), out[0], EPSILON);
        bubble.position().sample(0.0f, out);
        assertEquals(1.0f, out[0], EPSILON);
        assertEquals(-2.0f, out[1], EPSILON);
        assertEquals(3.0f, out[2], EPSILON);
        bubble.scale().sample(2.0f, out);
        assertEquals(1.5f, out[1], EPSILON);
    }

    @Test
    void readsLoopModesAndLength() {
        String json = "{\"animations\":{"
                + "\"a\":{\"loop\":\"hold_on_last_frame\",\"bones\":{\"b\":{\"rotation\":{\"0.5\":[1,1,1]}}}},"
                + "\"b\":{\"bones\":{}},"
                + "\"c\":{\"loop\":false}}}";
        Map<String, GeoAnimation> animations = parse(json, new ArrayList<>());
        assertEquals(LoopMode.HOLD_ON_LAST_FRAME, animations.get("a").loop());
        assertEquals(0.5f, animations.get("a").length(), EPSILON);
        assertEquals(LoopMode.ONCE, animations.get("b").loop());
        assertEquals(0.0f, animations.get("b").length(), EPSILON);
        assertEquals(0, animations.get("c").bones().size());
        assertEquals(0.0f, animations.get("c").localTime(5.0f), EPSILON);
    }

    @Test
    void reportsMolangWithFileAndChannelAndSkipsOnlyThatChannel() {
        String json = "{\"animations\":{\"animation.test.walk\":{\"loop\":true,\"bones\":{\"arm\":{"
                + "\"rotation\":[\"math.sin(query.anim_time * 90) * 30\",0,0],\"position\":[0,1,0]}}}}}";
        List<String> warnings = new ArrayList<>();
        GeoAnimation walk = parse(json, warnings).get("animation.test.walk");
        assertEquals(1, warnings.size());
        String warning = warnings.get(0);
        assertTrue(warning.contains("test.animation.json"), warning);
        assertTrue(warning.contains("\"arm\""), warning);
        assertTrue(warning.contains("rotation"), warning);
        assertTrue(warning.contains("Molang"), warning);
        assertNull(walk.bones().get(0).rotation());
        assertTrue(walk.bones().get(0).position() != null);
    }

    @Test
    void rejectsBrokenFiles() {
        String[] broken = {
            "{oops",
            "[]",
            "{\"format_version\":\"1.8.0\"}",
            "{\"animations\":{\"a\":[]}}",
            "{\"animations\":{\"a\":{\"loop\":\"sometimes\"}}}",
            "{\"animations\":{\"a\":{\"bones\":{\"b\":{\"rotation\":{\"later\":[0,0,0]}}}}}}",
            "{\"animations\":{\"a\":{\"bones\":{\"b\":{\"rotation\":[0,0]}}}}}",
            "{\"animations\":{\"a\":{\"bones\":{\"b\":{\"rotation\":{\"0\":{\"post\":[0,0,0],"
                    + "\"lerp_mode\":\"bezier\"}}}}}}}",
            "{\"animations\":{\"a\":{\"animation_length\":-1}}}",
        };
        for (String json : broken) {
            GeoFormatException exception = assertThrows(GeoFormatException.class,
                    () -> parse(json, new ArrayList<>()));
            assertEquals("test.animation.json", exception.source());
        }
    }
}
