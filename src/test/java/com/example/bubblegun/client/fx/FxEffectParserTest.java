package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;

/** Reading effect files: every section, the defaults, and broken files failing with their path. */
class FxEffectParserTest {

    private static final float EPSILON = 1.0e-5f;
    private static final String SOURCE = "assets/bubblegun/fx/test.json";

    private static FxEffect parse(String json) {
        return FxEffectParser.parse(SOURCE, "bubblegun:test", new StringReader(json));
    }

    private static String failure(String json) {
        FxFormatException exception = assertThrows(FxFormatException.class, () -> parse(json));
        assertEquals(SOURCE, exception.source());
        assertTrue(exception.getMessage().startsWith(SOURCE + ": "), exception.getMessage());
        return exception.getMessage();
    }

    @Test
    void readsAFullEffect() {
        FxEffect effect = parse("""
                {
                  "emitters": [{
                    "shape": {"type": "ring", "radius": 1.5, "axis": [0, 2, 0]},
                    "mode": "burst", "count": [10, 20], "delay": 0.1,
                    "particle": {
                      "type": "bubble", "lifetime": [0.5, 1.0], "size": [0.1, 0.4, 0.0],
                      "color": [[0, "#88DDFF"], [1, "#0088DDFF"]], "alpha": {"keys": [[0, 1], [1, 0]], "smooth": true},
                      "speed": [1, 2], "direction": "outward", "spread": 90, "gravity": 4.5, "drag": 1,
                      "turbulence": 0.5, "bounce": 0.4, "collide": true, "spin": [-90, 90],
                      "orbit": {"radius": 1.2, "speed": 180}, "follow": true, "on_death": "splash"
                    }
                  }, {
                    "shape": "sphere", "mode": "stream", "rate": 30, "duration": 2,
                    "particle": {"type": "ribbon", "lifetime": 0.6, "texture": "minecraft:textures/x.png",
                                 "ribbon": {"length": 16, "width": 0.3}, "direction": [1, 0, 0]}
                  }],
                  "distortions": [{"shape": "ring_wave", "radius": [[0, 0], [1, 6]], "strength": 0.05,
                                   "width": 1.5, "duration": 0.8, "noise": 0.3, "offset": [0, 1, 0]}],
                  "flash": {"color": "#FFEEDD", "size": [2, 0], "glow": 3, "duration": 0.25},
                  "shake": {"strength": 0.4, "radius": 24, "duration": 0.5},
                  "fov": {"amount": -6},
                  "pulse": {"aberration": 0.6, "vignette": 0.3}
                }
                """);
        assertEquals("bubblegun:test", effect.id());
        assertEquals(2, effect.emitters().size());

        FxEffect.Emitter burst = effect.emitters().get(0);
        assertEquals(FxEffect.Shape.RING, burst.origin().shape());
        assertEquals(1.0f, burst.origin().axis(1), EPSILON);
        assertEquals(10.0f, burst.count().min(), EPSILON);
        assertEquals(20.0f, burst.count().max(), EPSILON);
        assertEquals(0.1f, burst.delay(), EPSILON);
        FxEffect.Particle bubble = burst.particle();
        assertEquals(FxEffect.Kind.BUBBLE, bubble.kind());
        assertEquals(FxEffect.Material.IRIDESCENT, bubble.look().material());
        assertEquals("bubblegun:textures/fx/soft.png", bubble.look().texture());
        assertEquals(0.4f, bubble.look().size().at(0.5f), EPSILON);
        assertEquals(0.0f, bubble.look().size().at(1.0f), EPSILON);
        assertEquals(0xFF88DDFF, bubble.look().color().argbAt(0.0f));
        assertEquals(0x0088DDFF, bubble.look().color().argbAt(1.0f));
        assertEquals(0.5f, bubble.look().alpha().at(0.5f), EPSILON);
        assertEquals(FxEffect.Direction.OUTWARD, bubble.motion().direction());
        assertEquals((float) Math.PI / 2.0f, bubble.motion().spread(), EPSILON);
        assertEquals((float) -Math.PI / 2.0f, bubble.motion().spin().min(), EPSILON);
        assertEquals(1.2f, bubble.orbitRadius(), EPSILON);
        assertEquals((float) Math.PI, bubble.orbitSpeed(), EPSILON);
        assertTrue(bubble.follow());
        assertTrue(bubble.motion().collide());
        assertEquals("bubblegun:splash", bubble.onDeath());

        FxEffect.Emitter stream = effect.emitters().get(1);
        assertEquals(FxEffect.Mode.STREAM, stream.mode());
        assertEquals(30.0f, stream.rate(), EPSILON);
        assertEquals("minecraft:textures/x.png", stream.particle().look().texture());
        assertEquals(16, stream.particle().ribbonLength());
        assertEquals(FxEffect.Direction.VECTOR, stream.particle().motion().direction());
        assertEquals(1.0f, stream.particle().motion().vector(0), EPSILON);
        assertEquals(FxEffect.Material.ADDITIVE, stream.particle().look().material());

        FxEffect.Distortion wave = effect.distortions().get(0);
        assertEquals(FxEffect.DistortionShape.RING_WAVE, wave.shape());
        assertEquals(3.0f, wave.radius().at(0.5f), EPSILON);
        assertEquals(1.0f, wave.offset(1), EPSILON);
        assertNotNull(effect.flash());
        assertEquals(1.0f, effect.flash().size().at(0.5f), EPSILON);
        assertEquals(0.4f, effect.shake().strength(), EPSILON);
        assertEquals(-6.0f, effect.fov().amount(), EPSILON);
        assertEquals(16.0f, effect.fov().radius(), EPSILON);
        assertEquals(0.6f, effect.pulse().aberration(), EPSILON);
    }

    @Test
    void anEmptyObjectIsAnEffectThatDoesNothing() {
        FxEffect effect = parse("{}");
        assertTrue(effect.emitters().isEmpty());
        assertTrue(effect.distortions().isEmpty());
        assertNull(effect.flash());
        assertNull(effect.shake());
    }

    @Test
    void theSmallestParticleGetsItsDefaults() {
        FxEffect.Particle particle = parse("{\"emitters\": [{\"particle\": {\"lifetime\": 1}}]}")
                .emitters().get(0).particle();
        assertEquals(FxEffect.Kind.SPRITE, particle.kind());
        assertEquals(0.2f, particle.look().size().at(0.3f), EPSILON);
        assertEquals(0.0f, particle.motion().speed().max(), EPSILON);
        assertFalse(particle.follow());
        assertNull(particle.onDeath());
        assertEquals(1.0f, parse("{\"emitters\": [{\"particle\": {\"lifetime\": 1}}]}")
                .emitters().get(0).count().min(), EPSILON);
    }

    @Test
    void shieldsTakeAPatternThatDefaultsToPlainFilm() {
        FxEffect.Particle hex = parse("{\"emitters\": [{\"particle\": {\"type\": \"shell\", \"lifetime\": 1, "
                + "\"pattern\": \"hex\"}}]}").emitters().get(0).particle();
        assertEquals(FxEffect.Pattern.HEX, hex.look().pattern());
        assertEquals(FxEffect.Material.IRIDESCENT, hex.look().material());
        FxEffect.Particle plain = parse("{\"emitters\": [{\"particle\": {\"type\": \"shell\", \"lifetime\": 1}}]}")
                .emitters().get(0).particle();
        assertEquals(FxEffect.Pattern.PLAIN, plain.look().pattern());
        String message = failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"pattern\": \"stars\"}}]}");
        assertTrue(message.contains("emitters[0].particle.pattern"), message);
        assertTrue(message.contains("hex"), message);
    }

    @Test
    void textThatIsNotJsonFailsWithThePath() {
        assertTrue(failure("{\"emitters\": [").contains("not valid JSON"));
        assertTrue(failure("[1, 2]").contains("the file must be an object"));
    }

    @Test
    void aParticleWithoutALifetimeFails() {
        String message = failure("{\"emitters\": [{\"particle\": {\"type\": \"sprite\"}}]}");
        assertTrue(message.contains("emitters[0].particle"), message);
        assertTrue(message.contains("lifetime"), message);
    }

    @Test
    void anUnknownNameListsTheChoices() {
        String message = failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"type\": \"smoke\"}}]}");
        assertTrue(message.contains("emitters[0].particle.type"), message);
        assertTrue(message.contains("bubble"), message);
    }

    @Test
    void badValuesFailAtTheirPlace() {
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"color\": \"blue\"}}]}")
                .contains("emitters[0].particle.color"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"color\": \"#GG0000\"}}]}")
                .contains("not a colour"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"size\": [[0.8, 1], [0.2, 0]]}}]}")
                .contains("backwards"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"size\": [[0, 1], [2, 0]]}}]}")
                .contains("0..1"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 0}}]}").contains("above 0"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": [2, 1]}}]}").contains("max is below"));
        assertTrue(failure("{\"emitters\": [{\"mode\": \"stream\", \"particle\": {\"lifetime\": 1}}]}")
                .contains("rate"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"direction\": [0, 0, 0]}}]}")
                .contains("[0, 0, 0]"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"ribbon\": {\"length\": 40}}}]}")
                .contains("ribbon.length"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"bounce\": 2}}]}")
                .contains("0..1"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"follow\": \"yes\"}}]}")
                .contains("true or false"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": \"long\"}}]}").contains("a number"));
        assertTrue(failure("{\"emitters\": [{}]}").contains("particle"));
    }

    @Test
    void brokenSectionsFailAtTheirPlace() {
        assertTrue(failure("{\"distortions\": [{\"shape\": \"sphere\"}]}").contains("distortions[0]"));
        assertTrue(failure("{\"distortions\": [{\"radius\": 1}]}").contains("shape"));
        assertTrue(failure("{\"flash\": {\"glow\": 2}}").contains("flash"));
        assertTrue(failure("{\"shake\": {\"strength\": 3}}").contains("shake.strength"));
        assertTrue(failure("{\"shake\": 5}").contains("shake must be an object"));
        assertTrue(failure("{\"emitters\": {}}").contains("emitters must be an array"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"size\": []}}]}").contains("no keys"));
        assertTrue(failure("{\"emitters\": [{\"particle\": {\"lifetime\": 1, \"size\": {\"smooth\": true}}}]}")
                .contains("keys"));
    }
}
