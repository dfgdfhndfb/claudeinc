package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The effect files the mod ships all read cleanly, and every effect they chain to exists. */
class ShippedEffectsTest {

    private static final Path FOLDER = Path.of("src/main/resources/assets/bubblegun/fx");

    private static Map<String, FxEffect> load() throws IOException {
        Map<String, FxEffect> effects = new HashMap<>();
        List<Path> files;
        try (Stream<Path> listing = Files.walk(FOLDER)) {
            files = listing.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String relative = FOLDER.relativize(file).toString().replace('\\', '/');
            String name = relative.substring(0, relative.length() - ".json".length());
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                effects.put("bubblegun:" + name, FxEffectParser.parse(file.toString(), "bubblegun:" + name, reader));
            }
        }
        return effects;
    }

    @Test
    void theDemoEffectsAreThere() throws IOException {
        Map<String, FxEffect> effects = load();
        for (String id : List.of("bubblegun:aura", "bubblegun:big_pop", "bubblegun:bubble_trail",
                "bubblegun:splash", "bubblegun:summoner/aura_foam", "bubblegun:summoner/aura_jelly",
                "bubblegun:summoner/aura_pearl", "bubblegun:summoner/aura_rainbow",
                "bubblegun:summoner/aura_bubble_king", "bubblegun:summoner/shield", "bubblegun:summoner/summon",
                "bubblegun:summoner/helm_orb", "bubblegun:summoner/inclusion_bubbles",
                "bubblegun:summoner/pop", "bubblegun:summoner/shield_fortress", "bubblegun:summoner/singularity",
                "bubblegun:summoner/plasma_vent", "bubblegun:summoner/field_rainbow",
                "bubblegun:summoner/field_bubble_king")) {
            assertTrue(effects.containsKey(id), "missing " + id);
        }
    }

    @Test
    void everyChainedEffectExists() throws IOException {
        Map<String, FxEffect> effects = load();
        for (FxEffect effect : effects.values()) {
            for (FxEffect.Emitter emitter : effect.emitters()) {
                String next = emitter.particle().onDeath();
                assertTrue(next == null || effects.containsKey(next), effect.id() + " chains to missing " + next);
            }
        }
    }

    @Test
    void theAuraLoopsAndTheTrailFollows() throws IOException {
        Map<String, FxEffect> effects = load();
        assertTrue(effects.get("bubblegun:aura").distortions().get(0).loop());
        assertTrue(effects.get("bubblegun:bubble_trail").emitters().get(0).particle().follow());
        assertFalse(effects.get("bubblegun:big_pop").distortions().isEmpty());
        assertTrue(effects.get("bubblegun:summoner/aura_bubble_king").distortions().get(0).loop());
        assertEquals(FxEffect.Kind.SHELL,
                effects.get("bubblegun:summoner/shield").emitters().get(0).particle().kind());
        assertEquals(FxEffect.Pattern.PLAIN,
                effects.get("bubblegun:summoner/shield").emitters().get(0).particle().look().pattern());
        assertEquals(FxEffect.Pattern.HEX,
                effects.get("bubblegun:summoner/shield_fortress").emitters().get(0).particle().look().pattern());
        assertTrue(effects.get("bubblegun:summoner/singularity").distortions().get(0).loop());
        assertTrue(effects.get("bubblegun:summoner/field_bubble_king").flash().loop());
    }

    @Test
    void aurasGrowWithTheSet() throws IOException {
        Map<String, FxEffect> effects = load();
        float previous = -1.0f;
        for (String set : List.of("foam", "jelly", "pearl", "rainbow", "bubble_king")) {
            FxEffect aura = effects.get("bubblegun:summoner/aura_" + set);
            float strength = aura.distortions().get(0).strength().at(0.0f);
            assertTrue(strength > previous, set + " is stronger than the set before");
            previous = strength;
        }
    }
}
