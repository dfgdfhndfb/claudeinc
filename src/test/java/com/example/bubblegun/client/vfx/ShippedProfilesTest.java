package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxEffectParser;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.ranger.core.GateForm;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The projectile profiles the mod ships ({@code vfx/projectile/**}, written by {@code tools/ranger_vfx.py}) read
 * without a single warning, cover every archetype and every weapon, play only effects, sprites and sounds that exist,
 * dress every shot from its release to its impact, stay within the timeline's limits and grow richer with rarity;
 * every special attack dresses the stages its server sends, and Gate of Bubbles has a look for each of its forms.
 */
class ShippedProfilesTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final Path PROFILES = ASSETS.resolve("vfx/projectile");
    private static final String NAMESPACE = VfxProfileParser.NAMESPACE + ":";
    /**
     * The brief's archetypes A-F, then the bases of the projectile shapes they do not cover and of Gate of a
     * Thousand Bubbles' six shots.
     */
    private static final List<String> ARCHETYPES = List.of("bubble", "piercing", "explosive", "homing", "splitter",
            "living", "arrow", "bolt", "pearl", "harpoon", "dragon_bolt", "rail", "star", "singularity", "foam_glob",
            "giant_bubble", "gate_lance", "gate_prism", "gate_abyss", "gate_foam", "gate_homing", "gate_cluster");

    private static JsonObject read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** Every profile file by its id (its path under {@code vfx/projectile} without {@code .json}). */
    private static Map<String, JsonObject> files() throws IOException {
        Map<String, JsonObject> files = new TreeMap<>();
        List<Path> paths;
        try (Stream<Path> listing = Files.walk(PROFILES)) {
            paths = listing.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        for (Path path : paths) {
            String relative = PROFILES.relativize(path).toString().replace('\\', '/');
            files.put(relative.substring(0, relative.length() - ".json".length()), read(path));
        }
        return files;
    }

    /** Every profile parsed, its bases resolved from the same folder; warnings go to {@code warnings}. */
    private static Map<String, VfxProfile> profiles(List<String> warnings) throws IOException {
        Map<String, JsonObject> files = files();
        Map<String, VfxProfile> profiles = new TreeMap<>();
        for (Map.Entry<String, JsonObject> file : files.entrySet()) {
            profiles.put(file.getKey(), VfxProfileParser.parse(file.getKey(), file.getValue(), files::get,
                    warnings::add));
        }
        return profiles;
    }

    private static Map<String, VfxProfile> profiles() throws IOException {
        List<String> warnings = new ArrayList<>();
        Map<String, VfxProfile> profiles = profiles(warnings);
        assertTrue(warnings.isEmpty(), "the shipped profiles read cleanly: " + warnings);
        return profiles;
    }

    /** Every cue of a profile: its phases' own (no fallbacks), its special stages' and its trail's emitters. */
    private static List<VfxCue> allCues(VfxProfile profile) {
        List<VfxCue> cues = new ArrayList<>(profile.trail().emitters());
        profile.phases().values().forEach(cues::addAll);
        profile.stages().values().forEach(cues::addAll);
        return cues;
    }

    /** The stages each attack's server sends besides {@code begin} and {@code end} (ranger/special/*). */
    private static List<SpecialStage> stagesSent(SpecialKind kind) {
        return switch (kind) {
            case PHOENIX_FUGA -> List.of(SpecialStage.LAUNCH, SpecialStage.IMPACT, SpecialStage.PILLAR,
                    SpecialStage.WAVE);
            case INFINITY_BUBBLE -> List.of(SpecialStage.LAUNCH, SpecialStage.IMPACT, SpecialStage.PULL,
                    SpecialStage.COLLAPSE);
            case PURPLE_COLLAPSE -> List.of(SpecialStage.MERGE, SpecialStage.LAUNCH, SpecialStage.IMPACT,
                    SpecialStage.WAVE);
            case GATE_OF_BUBBLES -> List.of(SpecialStage.PORTAL_OPEN);
            case BUBBLE_ARMAGEDDON -> List.of(SpecialStage.LAUNCH, SpecialStage.IMPACT, SpecialStage.WAVE);
            case LEVIATHAN_TIDE -> List.of(SpecialStage.EMERGE, SpecialStage.IMPACT, SpecialStage.BREATH,
                    SpecialStage.BURST, SpecialStage.WAVE);
        };
    }

    /** The palette keys RangerSpecialVfx reads for each attack's frames. */
    private static List<String> paletteRead(SpecialKind kind) {
        return switch (kind) {
            case PHOENIX_FUGA -> List.of("core", "shell", "accent", "glow");
            case INFINITY_BUBBLE -> List.of("core", "shell", "accent");
            case PURPLE_COLLAPSE -> List.of("blue", "red", "core", "shell");
            case GATE_OF_BUBBLES -> List.of("gold", "teal");
            case BUBBLE_ARMAGEDDON -> List.of("core", "shell", "glow");
            case LEVIATHAN_TIDE -> List.of("shell", "accent");
        };
    }

    private static String key(SpecialStage stage) {
        return stage.name().toLowerCase(Locale.ROOT);
    }

    private static String path(String id) {
        return id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
    }

    @Test
    void everyProfileReadsWithoutAWarning() throws IOException {
        List<String> warnings = new ArrayList<>();
        Map<String, VfxProfile> profiles = profiles(warnings);
        assertTrue(!profiles.isEmpty(), "there are profiles");
        assertTrue(warnings.isEmpty(), "warnings: " + warnings);
    }

    @Test
    void everyArchetypeAndEveryWeaponHasItsProfile() throws IOException {
        Map<String, JsonObject> files = files();
        Map<String, VfxProfile> profiles = profiles();
        for (String archetype : ARCHETYPES) {
            VfxProfile base = profiles.get("base/" + archetype);
            assertTrue(base != null, "missing base/" + archetype);
            assertTrue(base.archetype().equals(archetype), "base/" + archetype + " says it is " + base.archetype());
        }
        assertTrue(RangerRoster.ALL.size() == 51, "the roster has its fifty weapons and the Divine Tidebreaker");
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            JsonObject file = files.get(weapon.id());
            assertTrue(file != null, "missing the profile of " + weapon.id());
            JsonElement parent = file.get("extends");
            assertTrue(parent != null && parent.getAsString().startsWith("base/")
                    && ARCHETYPES.contains(parent.getAsString().substring("base/".length())),
                    weapon.id() + " extends one of the bases");
            for (String key : List.of("core", "shell", "accent", "glow", "deep")) {
                assertTrue(profiles.get(weapon.id()).palette().containsKey(key),
                        weapon.id() + " has its own " + key + " colour");
            }
        }
    }

    @Test
    void everyEffectAndSpriteACueNamesExists() throws IOException {
        Map<String, FxEffect> effects = new HashMap<>();
        for (Map.Entry<String, VfxProfile> profile : profiles().entrySet()) {
            for (VfxCue cue : allCues(profile.getValue())) {
                if (cue.fx() == null || effects.containsKey(cue.fx())) {
                    continue;
                }
                Path file = ASSETS.resolve("fx/" + path(cue.fx()) + ".json");
                assertTrue(Files.isRegularFile(file), profile.getKey() + " plays a missing effect " + cue.fx());
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    effects.put(cue.fx(), FxEffectParser.parse(file.toString(), cue.fx(), reader));
                }
            }
        }
        for (FxEffect effect : effects.values()) {
            for (FxEffect.Emitter emitter : effect.emitters()) {
                String texture = emitter.particle().look().texture();
                assertTrue(Files.isRegularFile(ASSETS.resolve(path(texture))),
                        effect.id() + " draws a missing sprite " + texture);
                String next = emitter.particle().onDeath();
                assertTrue(next == null || Files.isRegularFile(ASSETS.resolve("fx/" + path(next) + ".json")),
                        effect.id() + " chains to a missing effect " + next);
            }
        }
    }

    @Test
    void everySoundACueNamesIsRegisteredWithItsFilesAndSubtitle() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        JsonObject english = read(ASSETS.resolve("lang/en_us.json"));
        JsonObject russian = read(ASSETS.resolve("lang/ru_ru.json"));
        for (Map.Entry<String, VfxProfile> profile : profiles().entrySet()) {
            for (VfxCue cue : allCues(profile.getValue())) {
                if (cue.sound() == null) {
                    continue;
                }
                String id = path(cue.sound());
                assertTrue(sounds.has(id), profile.getKey() + " plays a sound sounds.json lacks: " + id);
                JsonObject entry = sounds.getAsJsonObject(id);
                String subtitle = entry.get("subtitle").getAsString();
                assertTrue(english.has(subtitle) && russian.has(subtitle), id + ": subtitle translated");
                for (JsonElement sound : entry.getAsJsonArray("sounds")) {
                    String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString()
                            : sound.getAsString();
                    assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/" + path(name) + ".ogg")),
                            id + ": " + name + ".ogg exists");
                }
            }
        }
    }

    @Test
    void everyWeaponShotIsDressedFromReleaseToImpactAndReadsOnLow() throws IOException {
        Map<String, VfxProfile> profiles = profiles();
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            VfxProfile profile = profiles.get(weapon.id());
            String id = weapon.id();
            assertTrue(!profile.cues(VfxPhase.RELEASE).isEmpty() || !profile.cues(VfxPhase.FLIGHT).isEmpty()
                    || !profile.trail().layers().isEmpty(), id + " shows its release, flight or trail");
            assertTrue(!profile.trail().layers().isEmpty(), id + " draws a trail");
            for (VfxPhase phase : List.of(VfxPhase.RELEASE, VfxPhase.IMPACT_ENTITY, VfxPhase.IMPACT_BLOCK)) {
                List<VfxCue> cues = profile.cues(phase);
                assertTrue(!cues.isEmpty(), id + " dresses " + phase.key());
                assertTrue(cues.stream().anyMatch(cue -> cue.fx() != null && cue.playsAt(FxQuality.LOW)),
                        id + ": " + phase.key() + " shows something at Low quality");
            }
            assertTrue(profile.trail().layers().stream().anyMatch(layer -> layer.minQuality() == FxQuality.LOW),
                    id + ": its trail is drawn at Low quality");
        }
    }

    @Test
    void noPhaseOrStageOutlastsTheTimeline() throws IOException {
        for (Map.Entry<String, VfxProfile> profile : profiles().entrySet()) {
            for (Map.Entry<VfxPhase, List<VfxCue>> phase : profile.getValue().phases().entrySet()) {
                for (VfxCue cue : phase.getValue()) {
                    assertTrue(cue.end() <= VfxTimeline.MAX_PHASE_SECONDS, profile.getKey() + " " + phase.getKey()
                            .key() + ": a cue plays until " + cue.end() + " s");
                }
            }
            for (Map.Entry<String, List<VfxCue>> stage : profile.getValue().stages().entrySet()) {
                for (VfxCue cue : stage.getValue()) {
                    assertTrue(cue.end() <= VfxTimeline.MAX_PHASE_SECONDS, profile.getKey() + " stage "
                            + stage.getKey() + ": a cue plays until " + cue.end() + " s");
                }
            }
        }
    }

    @Test
    void everySpecialAttackDressesTheStagesItsServerSends() throws IOException {
        Map<String, VfxProfile> profiles = profiles();
        List<String> known = new ArrayList<>();
        for (SpecialStage stage : SpecialStage.values()) {
            known.add(key(stage));
        }
        for (SpecialKind kind : SpecialKind.values()) {
            VfxProfile profile = profiles.get("special/" + kind.id());
            assertTrue(profile != null, "missing the profile of " + kind.id());
            for (String stage : profile.stages().keySet()) {
                assertTrue(known.contains(stage), kind.id() + " dresses an unknown stage " + stage);
            }
            assertTrue(!profile.stage(key(SpecialStage.BEGIN)).isEmpty(), kind.id() + " dresses its beginning");
            for (SpecialStage stage : stagesSent(kind)) {
                List<VfxCue> cues = profile.stage(key(stage));
                assertTrue(!cues.isEmpty(), kind.id() + " dresses " + key(stage));
                assertTrue(cues.stream().anyMatch(cue -> cue.sound() != null), kind.id() + " " + key(stage)
                        + " is heard");
                assertTrue(cues.stream().anyMatch(cue -> cue.fx() != null && cue.playsAt(FxQuality.LOW)),
                        kind.id() + " " + key(stage) + " shows something at Low quality");
            }
            for (String colour : paletteRead(kind)) {
                assertTrue(profile.palette().containsKey(colour), kind.id() + " has its " + colour + " colour");
            }
            assertTrue(!profile.trail().layers().isEmpty(), kind.id() + " draws its projectiles' trails");
        }
    }

    @Test
    void gateOfBubblesHasALookForEachOfItsForms() throws IOException {
        Map<String, JsonObject> files = files();
        Map<String, VfxProfile> profiles = profiles();
        String weapon = SpecialKind.GATE_OF_BUBBLES.weaponId();
        List<String> seen = new ArrayList<>();
        for (GateForm form : GateForm.values()) {
            String id = weapon + "/" + form.visual().name().toLowerCase(Locale.ROOT);
            VfxProfile profile = profiles.get(id);
            assertTrue(profile != null, "missing the volley look " + id);
            assertTrue(files.get(id).get("extends").getAsString().startsWith("base/"), id + " extends a base");
            assertTrue(!profile.cues(VfxPhase.RELEASE).isEmpty() && !profile.cues(VfxPhase.IMPACT_ENTITY).isEmpty()
                    && !profile.trail().layers().isEmpty(), id + " is dressed from its portal to its hit");
            String look = profile.model() + " " + profile.trail().layers().size() + " " + profile.archetype();
            assertTrue(!seen.contains(look), id + " looks like another form");
            seen.add(look);
        }
    }

    @Test
    void aBossIsNeverHiddenForLongerThanACreature() throws IOException {
        for (Map.Entry<String, VfxProfile> profile : profiles().entrySet()) {
            float creature = last(profile.getValue().cues(VfxPhase.IMPACT_ENTITY));
            float boss = last(profile.getValue().cues(VfxPhase.IMPACT_BOSS));
            assertTrue(boss <= creature, profile.getKey() + ": a boss hit lasts " + boss + " s, a creature's "
                    + creature + " s");
        }
    }

    @Test
    void rarerWeaponsAreRicherAndLarger() throws IOException {
        Map<String, VfxProfile> profiles = profiles();
        for (WeaponCategory category : WeaponCategory.values()) {
            List<RangerRoster.Entry> weapons = RangerRoster.of(category);
            VfxProfile common = profiles.get(weapons.get(0).id());
            VfxProfile supreme = profiles.get(weapons.get(weapons.size() - 1).id());
            assertTrue(weapons.get(0).rarity() == RangerRarity.COMMON
                    && weapons.get(weapons.size() - 1).rarity() == RangerRarity.SUPREME,
                    category + " runs from Common to Supreme");
            assertTrue(supreme.trail().layers().size() > common.trail().layers().size(),
                    category + ": Supreme draws more trail layers than Common");
            assertTrue(supreme.shells().size() > common.shells().size(), category + ": Supreme has more shells");
            assertTrue(allCues(supreme).size() > allCues(common).size(), category + ": Supreme plays more cues");
            assertTrue(supreme.model().scale() > common.model().scale(), category + ": Supreme is drawn larger");
        }
    }

    private static float last(List<VfxCue> cues) {
        float end = 0.0f;
        for (VfxCue cue : cues) {
            end = Math.max(end, cue.end());
        }
        return end;
    }
}
