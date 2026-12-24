package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxEffectParser;
import com.example.bubblegun.client.fx.FxQuality;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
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
 * The content of the two ultimate abilities (written by {@code tools/ultimate_vfx.py}, {@code ultimate_sounds.py} and
 * {@code ultimate_art.py}) is what the client's {@code UltimateVfx} and the server's stages rely on: every stage the
 * server sends is dressed, seen at Low quality and (but the mark and the end) heard; the palettes have the colours
 * the geometry is drawn in; the effects the code spawns along trajectories exist and stay small; each level of the
 * cascade bursts its own way; every sound has its files and subtitles; the block and screen textures are there at
 * their sizes.
 */
class UltimateContentTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final String NAMESPACE = VfxProfileParser.NAMESPACE + ":";
    private static final List<String> APOCALYPSE_STAGES = List.of("cast", "prepare", "mark", "form", "fall",
            "approach", "impact", "shatter_launch", "shatter_hit", "multiply_launch", "multiply_hit", "bloom_hit",
            "spill", "settle", "end");
    private static final List<String> SINGULARITY_STAGES = List.of("cast", "seed", "grow", "pull", "collapse",
            "eruption", "residue", "end", "shatter_hit", "multiply_hit", "bloom_hit", "spill");
    /** Stages heard through the ones round them. */
    private static final Set<String> SILENT = Set.of("mark", "end");
    private static final List<String> PALETTE = List.of("shell", "core", "accent", "glow", "rim", "dark");
    /** The effects {@code UltimateVfx} spawns itself and the most particles each may make (it spawns them often). */
    private static final Map<String, Integer> CODE_SPAWNED = Map.of(
            "ultimate/apocalypse/meteor_shed", 6, "ultimate/apocalypse/meteor_wake", 5,
            "ultimate/cascade/large_flight", 3, "ultimate/cascade/small_flight", 2,
            "ultimate/cascade/bloom_flight", 1, "ultimate/singularity/inflow", 2,
            "ultimate/singularity/ground_line", 7);
    private static final List<String> SOUNDS = List.of("cast", "world_hush", "energy_form", "power_rise",
            "meteor_appear", "meteor_fall", "meteor_whistle", "main_explosion", "shell_rupture", "shatter_launch",
            "shatter_explode", "multiply_launch", "multiply_pop", "bloom_pop", "spill", "foam_settle",
            "singularity_seed", "singularity_hum", "singularity_pull", "singularity_collapse",
            "singularity_release", "fade", "ui_open", "ui_hover", "ui_select", "ui_confirm");
    private static final int ANIMATION_MIN_FRAMES = 8;

    private static JsonObject read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static VfxProfile profile(String id) throws IOException {
        Path file = ASSETS.resolve("vfx/projectile/" + id + ".json");
        assertTrue(Files.isRegularFile(file), "missing profile " + id);
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse(id, read(file), name -> null, warnings::add);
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

    private static BufferedImage image(String path) throws IOException {
        Path file = ASSETS.resolve("textures/" + path);
        assertTrue(Files.isRegularFile(file), "missing texture " + path);
        BufferedImage image = ImageIO.read(file.toFile());
        assertTrue(image != null, path + " is a readable PNG");
        return image;
    }

    /** The most particles an effect makes: bursts at their largest count, streams over their duration. */
    private static float particles(FxEffect effect) {
        float total = 0.0f;
        for (FxEffect.Emitter emitter : effect.emitters()) {
            total += emitter.mode() == FxEffect.Mode.STREAM ? emitter.rate() * emitter.duration()
                    : emitter.count().max();
        }
        return total;
    }

    private static void dressesItsStages(String id, List<String> stages) throws IOException {
        VfxProfile profile = profile(id);
        for (String stage : profile.stages().keySet()) {
            assertTrue(stages.contains(stage), id + " dresses a stage the server never sends: " + stage);
        }
        for (String stage : stages) {
            List<VfxCue> cues = profile.stage(stage);
            assertTrue(cues.stream().anyMatch(cue -> cue.fx() != null && cue.playsAt(FxQuality.LOW)),
                    id + " " + stage + " shows something at Low quality");
            assertTrue(SILENT.contains(stage) || cues.stream().anyMatch(cue -> cue.sound() != null),
                    id + " " + stage + " is heard");
            for (VfxCue cue : cues) {
                assertTrue(cue.end() <= VfxTimeline.MAX_PHASE_SECONDS, id + " " + stage + " ends in time");
                if (cue.fx() != null) {
                    assertTrue(effect(cue.fx()) != null, id + " " + stage + " plays " + cue.fx());
                }
            }
        }
        for (String key : PALETTE) {
            assertTrue(profile.palette().containsKey(key), id + " has its " + key + " colour");
        }
    }

    @Test
    void bubbleApocalypseDressesEveryStage() throws IOException {
        dressesItsStages("ultimate/bubble_apocalypse", APOCALYPSE_STAGES);
    }

    @Test
    void abyssalSingularityDressesEveryStage() throws IOException {
        dressesItsStages("ultimate/abyssal_singularity", SINGULARITY_STAGES);
    }

    @Test
    void theCascadeBubblesHaveTrailsDrawnAtLow() throws IOException {
        for (String id : List.of("ultimate/cascade_large", "ultimate/cascade_large_prism",
                "ultimate/cascade_large_tide", "ultimate/cascade_small")) {
            VfxProfile profile = profile(id);
            assertTrue(profile.trail().layers().stream().anyMatch(layer -> layer.minQuality() == FxQuality.LOW),
                    id + " draws its trail at Low quality");
        }
        assertTrue(profile("ultimate/cascade_large").trail().layers().size()
                > profile("ultimate/cascade_small").trail().layers().size(), "a large bubble's trail is richer");
    }

    @Test
    void theEffectsTheCodeSpawnsExistAndStaySmall() throws IOException {
        for (Map.Entry<String, Integer> entry : CODE_SPAWNED.entrySet()) {
            FxEffect effect = effect(entry.getKey());
            assertTrue(particles(effect) <= entry.getValue(), entry.getKey() + " makes at most " + entry.getValue()
                    + " particles, makes " + particles(effect));
            assertTrue(effect.flash() == null && effect.shake() == null && effect.pulse() == null,
                    entry.getKey() + " has no screen effects");
        }
        for (String aimed : List.of("ultimate/singularity/inflow", "ultimate/singularity/ground_line")) {
            assertTrue(effect(aimed).emitters().stream().anyMatch(emitter ->
                    emitter.particle().motion().direction() == FxEffect.Direction.AIM), aimed + " flies along aim");
        }
    }

    @Test
    void everyLevelOfTheCascadeBurstsItsOwnWay() throws IOException {
        for (String group : List.of("cascade", "singularity")) {
            List<Set<String>> looks = new ArrayList<>();
            for (String level : List.of("shatter_hit", "multiply_hit", "bloom_hit")) {
                Set<String> textures = new HashSet<>();
                for (FxEffect.Emitter emitter : effect("ultimate/" + group + "/" + level).emitters()) {
                    textures.add(emitter.particle().kind() + " " + emitter.particle().look().texture());
                }
                assertTrue(!looks.contains(textures), group + " " + level + " looks like another level");
                looks.add(textures);
            }
            FxEffect bloom = effect("ultimate/" + group + "/bloom_hit");
            assertTrue(bloom.emitters().size() <= 4, group + " bloom_hit stays within four emitters");
            assertTrue(bloom.flash() == null && bloom.distortions().isEmpty() && bloom.shake() == null,
                    group + " bloom_hit is cheap: no flash, distortion or shake");
            assertTrue(particles(effect("ultimate/" + group + "/shatter_hit")) > particles(
                    effect("ultimate/" + group + "/multiply_hit")), group + ": tier 1 bursts bigger than tier 2");
        }
    }

    @Test
    void everyUltimateSoundHasItsFilesAndSubtitle() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        JsonObject english = read(ASSETS.resolve("lang/en_us.json"));
        JsonObject russian = read(ASSETS.resolve("lang/ru_ru.json"));
        for (String name : SOUNDS) {
            String id = "ultimate." + name;
            assertTrue(sounds.has(id), "sounds.json lacks " + id);
            JsonObject entry = sounds.getAsJsonObject(id);
            boolean interfaceSound = name.startsWith("ui_");
            assertEquals(!interfaceSound, entry.has("subtitle"), id + ": subtitled unless an interface sound");
            if (entry.has("subtitle")) {
                String subtitle = entry.get("subtitle").getAsString();
                assertTrue(english.has(subtitle) && russian.has(subtitle), id + ": subtitle translated");
            }
            for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                String file = sound.getAsJsonObject().get("name").getAsString().substring(NAMESPACE.length());
                assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/" + file + ".ogg")), id + ": " + file + ".ogg");
            }
        }
    }

    @Test
    void theBlockTexturesAreThere() throws IOException {
        for (String name : List.of("bubble_stone", "foamy_ground", "foamy_ground_top", "hardened_bubble",
                "wet_soap")) {
            BufferedImage block = image("block/" + name + ".png");
            assertEquals(16, block.getWidth(), name + " width");
            assertEquals(16, block.getHeight(), name + " height");
        }
        for (String name : List.of("hardened_bubble", "wet_soap")) {
            BufferedImage block = image("block/" + name + ".png");
            boolean partly = false;
            for (int y = 0; y < block.getHeight() && !partly; y++) {
                for (int x = 0; x < block.getWidth() && !partly; x++) {
                    int alpha = block.getRGB(x, y) >>> 24;
                    partly = alpha > 0 && alpha < 255;
                }
            }
            assertTrue(partly, name + " is partly transparent");
        }
        BufferedImage strip = image("block/rainbow_foam.png");
        assertEquals(16, strip.getWidth(), "rainbow_foam width");
        assertTrue(strip.getHeight() % 16 == 0 && strip.getHeight() / 16 >= ANIMATION_MIN_FRAMES,
                "rainbow_foam is a strip of at least " + ANIMATION_MIN_FRAMES + " frames");
        JsonObject meta = read(ASSETS.resolve("textures/block/rainbow_foam.png.mcmeta"));
        assertTrue(meta.has("animation"), "rainbow_foam is animated");
    }

    @Test
    void theScreenTexturesAreThereAtTheirSizes() throws IOException {
        Map<String, int[]> sizes = Map.of("apocalypse_art", new int[] {128, 80}, "singularity_art",
                new int[] {128, 80}, "bubble", new int[] {16, 16}, "glow", new int[] {64, 64}, "ring",
                new int[] {64, 64}, "spark", new int[] {16, 16}, "frame", new int[] {32, 32});
        for (Map.Entry<String, int[]> entry : sizes.entrySet()) {
            BufferedImage texture = image("gui/ultimate/" + entry.getKey() + ".png");
            assertEquals(entry.getValue()[0], texture.getWidth(), entry.getKey() + " width");
            assertEquals(entry.getValue()[1], texture.getHeight(), entry.getKey() + " height");
        }
    }
}
