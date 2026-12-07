package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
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
        try (Stream<Path> listing = Files.list(FOLDER)) {
            files = listing.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String name = file.getFileName().toString().replace(".json", "");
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
                "bubblegun:splash")) {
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
    }
}
