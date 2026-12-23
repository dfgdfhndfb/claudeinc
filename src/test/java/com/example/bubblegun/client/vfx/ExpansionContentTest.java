package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxEffectParser;
import com.example.bubblegun.client.fx.FxQuality;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The content of the expansion's four ultimates (written by {@code tools/ultimate_expansion_vfx.py} and
 * {@code ultimate_sounds.py}) that the client's {@code client/ultimate/expansion} code relies on: every stage the
 * server sends is dressed and seen at Low quality, and heard unless the code plays its sounds (the three that
 * launch cascade bubbles dress the cascade's stages too, in their own colours and voice); each ability has its
 * own palette, its own sounds and no effect of another's; the effects the code spawns exist and stay small; every
 * sound has its files and a translated subtitle.
 */
class ExpansionContentTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final String NAMESPACE = VfxProfileParser.NAMESPACE + ":";
    /** The stages each ability's server sends, by profile id. */
    private static final Map<String, List<String>> STAGES = Map.of(
            "ocean_god", withCascade("cast", "ocean_awaken", "ocean_gate", "ocean_surge", "ocean_break",
                    "ocean_jet", "settle", "end"),
            "thousand_gate", withCascade("cast", "gate_pattern", "gate_charge", "gate_judgment", "settle", "end"),
            "heavens_drop", withCascade("cast", "heaven_dome", "heaven_align", "heaven_wave", "heaven_divine_form",
                    "heaven_divine_fall", "heaven_divine_impact", "settle", "end"),
            "abyss_hands", List.of("cast", "hands_mark", "hands_clutch", "hands_crush", "settle", "end"));
    /** The effect folder of each ability. */
    private static final Map<String, String> GROUPS = Map.of("ocean_god", "ocean", "thousand_gate", "gate",
            "heavens_drop", "heaven", "abyss_hands", "hands");
    /** Stages heard through the ones round them or through the sounds the code plays. */
    private static final Set<String> SILENT = Set.of("end", "heaven_wave", "gate_pattern");
    private static final List<String> PALETTE = List.of("shell", "core", "accent", "glow", "rim", "dark");
    private static final List<String> CUES = List.of("activation", "charge", "formation", "motion", "impact",
            "secondary", "ending");
    /** The effects the expansion's code spawns itself and the most particles each may make. */
    private static final Map<String, Integer> CODE_SPAWNED = Map.ofEntries(
            Map.entry("ocean/crest_spray", 6), Map.entry("ocean/wake", 3), Map.entry("gate/portal_open", 14),
            Map.entry("gate/portal_charge", 6), Map.entry("heaven/align_light", 6),
            Map.entry("heaven/meteor_trail", 3), Map.entry("heaven/warning", 4), Map.entry("heaven/divine_trail", 4),
            Map.entry("hands/pool", 4), Map.entry("hands/drip", 3), Map.entry("hands/emerge", 40),
            Map.entry("hands/slam", 40), Map.entry("hands/throw", 24), Map.entry("hands/break", 40),
            Map.entry("heaven/impact_small", 24), Map.entry("heaven/impact_medium", 40),
            Map.entry("heaven/impact_large", 64), Map.entry("heaven/impact_special", 52));
    /** Code-spawned effects played many times a second: no screen effects at all. */
    private static final Set<String> FREQUENT = Set.of("ocean/crest_spray", "ocean/wake", "gate/portal_charge",
            "heaven/align_light", "heaven/meteor_trail", "heaven/warning", "heaven/divine_trail", "hands/pool",
            "hands/drip");

    /** An ability's own stages and the cascade's (the abilities that launch cascade bubbles). */
    private static List<String> withCascade(String... own) {
        List<String> stages = new ArrayList<>(List.of(own));
        stages.addAll(List.of("shatter_launch", "shatter_hit", "multiply_launch", "multiply_hit", "bloom_hit",
                "spill"));
        return List.copyOf(stages);
    }

    private static JsonObject read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static VfxProfile profile(String id) throws IOException {
        Path file = ASSETS.resolve("vfx/projectile/ultimate/" + id + ".json");
        assertTrue(Files.isRegularFile(file), "missing profile " + id);
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse("ultimate/" + id, read(file), name -> null, warnings::add);
        assertTrue(warnings.isEmpty(), id + " reads cleanly: " + warnings);
        return profile;
    }

    private static FxEffect effect(String id) throws IOException {
        String path = id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
        Path file = ASSETS.resolve("fx/" + path + ".json");
        assertTrue(Files.isRegularFile(file), "missing effect " + id);
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return FxEffectParser.parse(file.toString(), NAMESPACE + path, reader);
        }
    }

    /** An id without the mod's namespace. */
    private static String local(String id) {
        return id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
    }

    private static float particles(FxEffect effect) {
        float total = 0.0f;
        for (FxEffect.Emitter emitter : effect.emitters()) {
            total += emitter.mode() == FxEffect.Mode.STREAM ? emitter.rate() * emitter.duration()
                    : emitter.count().max();
        }
        return total;
    }

    @Test
    void everyStageIsDressedSeenAtLowAndHeard() throws IOException {
        for (Map.Entry<String, List<String>> entry : STAGES.entrySet()) {
            String id = entry.getKey();
            VfxProfile profile = profile(id);
            for (String stage : profile.stages().keySet()) {
                assertTrue(entry.getValue().contains(stage), id + " dresses a stage the server never sends: " + stage);
            }
            for (String stage : entry.getValue()) {
                List<VfxCue> cues = profile.stage(stage);
                assertTrue(cues.stream().anyMatch(cue -> cue.fx() != null && cue.playsAt(FxQuality.LOW)),
                        id + " " + stage + " shows something at Low quality");
                assertTrue(SILENT.contains(stage) || cues.stream().anyMatch(cue -> cue.sound() != null),
                        id + " " + stage + " is heard");
                for (VfxCue cue : cues) {
                    assertTrue(cue.end() <= VfxTimeline.MAX_PHASE_SECONDS, id + " " + stage + " ends in time");
                }
            }
            for (String key : PALETTE) {
                assertTrue(profile.palette().containsKey(key), id + " has its " + key + " colour");
            }
        }
    }

    @Test
    void eachAbilityKeepsToItsOwnEffectsAndSounds() throws IOException {
        Set<Integer> shells = new HashSet<>();
        for (Map.Entry<String, List<String>> entry : STAGES.entrySet()) {
            String id = entry.getKey();
            VfxProfile profile = profile(id);
            String folder = "ultimate/" + GROUPS.get(id) + "/";
            String voice = "ultimate." + id + ".";
            for (String stage : entry.getValue()) {
                for (VfxCue cue : profile.stage(stage)) {
                    if (cue.fx() != null) {
                        assertTrue(local(cue.fx()).startsWith(folder), id + " " + stage + " plays " + cue.fx());
                        assertTrue(effect(cue.fx()) != null, id + " " + stage + " plays " + cue.fx());
                    }
                    if (cue.sound() != null) {
                        assertTrue(local(cue.sound()).startsWith(voice), id + " " + stage + " sounds "
                                + cue.sound());
                    }
                }
            }
            assertTrue(shells.add(profile.palette().get("shell")), id + " has a shell colour of its own");
        }
    }

    @Test
    void theEffectsTheCodeSpawnsExistAndStaySmall() throws IOException {
        for (Map.Entry<String, Integer> entry : CODE_SPAWNED.entrySet()) {
            FxEffect effect = effect("ultimate/" + entry.getKey());
            assertTrue(particles(effect) <= entry.getValue(), entry.getKey() + " makes at most " + entry.getValue()
                    + " particles, makes " + particles(effect));
            if (FREQUENT.contains(entry.getKey())) {
                assertTrue(effect.flash() == null && effect.shake() == null && effect.pulse() == null
                        && effect.distortions().isEmpty(), entry.getKey() + " has no screen effects");
            }
        }
    }

    @Test
    void theFourMeteorSizesLandDifferently() throws IOException {
        float previous = 0.0f;
        for (String size : List.of("small", "medium", "large")) {
            float made = particles(effect("ultimate/heaven/impact_" + size));
            assertTrue(made > previous, "a " + size + " meteor bursts bigger than the size below");
            previous = made;
        }
        Set<String> special = new HashSet<>();
        for (FxEffect.Emitter emitter : effect("ultimate/heaven/impact_special").emitters()) {
            special.add(emitter.particle().kind() + " " + emitter.particle().look().texture());
        }
        Set<String> large = new HashSet<>();
        for (FxEffect.Emitter emitter : effect("ultimate/heaven/impact_large").emitters()) {
            large.add(emitter.particle().kind() + " " + emitter.particle().look().texture());
        }
        assertTrue(!special.equals(large), "the special meteor lands its own way");
    }

    @Test
    void everyExpansionSoundHasItsFilesAndSubtitle() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        JsonObject english = read(ASSETS.resolve("lang/en_us.json"));
        JsonObject russian = read(ASSETS.resolve("lang/ru_ru.json"));
        Set<String> files = new HashSet<>();
        for (String ability : STAGES.keySet()) {
            for (String cue : CUES) {
                String id = "ultimate." + ability + "." + cue;
                assertTrue(sounds.has(id), "sounds.json lacks " + id);
                JsonObject entry = sounds.getAsJsonObject(id);
                assertTrue(entry.has("subtitle"), id + " is subtitled");
                String subtitle = entry.get("subtitle").getAsString();
                assertTrue(english.has(subtitle) && russian.has(subtitle), id + ": subtitle translated");
                assertTrue(entry.getAsJsonArray("sounds").size() >= 1, id + " has a take");
                for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                    String file = sound.getAsJsonObject().get("name").getAsString().substring(NAMESPACE.length());
                    assertTrue(file.startsWith("ultimate/" + ability + "/"), id + " keeps its files in its folder");
                    assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/" + file + ".ogg")), id + ": " + file);
                    assertTrue(files.add(file), file + " is used by one sound only");
                }
            }
        }
        assertEquals(STAGES.size() * CUES.size(), STAGES.keySet().stream()
                .mapToLong(ability -> sounds.keySet().stream()
                        .filter(key -> key.startsWith("ultimate." + ability + ".")).count()).sum(),
                "every ability has exactly its seven cues");
    }
}
