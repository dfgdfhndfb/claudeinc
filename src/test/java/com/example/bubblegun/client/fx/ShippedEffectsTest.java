package com.example.bubblegun.client.fx;

import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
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
import java.util.Locale;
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
                "bubblegun:summoner/hat_bubbles", "bubblegun:summoner/inclusion_bubbles",
                "bubblegun:summoner/pop", "bubblegun:warrior/aura_foam_squire", "bubblegun:warrior/aura_brass_froth",
                "bubblegun:warrior/aura_geyser_guard", "bubblegun:warrior/aura_diamond_surge",
                "bubblegun:warrior/aura_tsunami_lord", "bubblegun:warrior/shield", "bubblegun:warrior/roar",
                "bubblegun:warrior/helm_orb", "bubblegun:warrior/inclusion_bubbles", "bubblegun:warrior/pop",
                "bubblegun:warrior/shield_fortress", "bubblegun:warrior/singularity", "bubblegun:warrior/plasma_vent",
                "bubblegun:warrior/field_diamond_surge", "bubblegun:warrior/field_tsunami_lord")) {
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
                effects.get("bubblegun:warrior/shield").emitters().get(0).particle().look().pattern());
        assertEquals(FxEffect.Pattern.HEX,
                effects.get("bubblegun:warrior/shield_fortress").emitters().get(0).particle().look().pattern());
        assertTrue(effects.get("bubblegun:warrior/singularity").distortions().get(0).loop());
        assertTrue(effects.get("bubblegun:warrior/field_tsunami_lord").flash().loop());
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
        previous = -1.0f;
        for (String set : List.of("foam_squire", "brass_froth", "geyser_guard", "diamond_surge", "tsunami_lord")) {
            FxEffect aura = effects.get("bubblegun:warrior/aura_" + set);
            float strength = aura.distortions().get(0).strength().at(0.0f);
            assertTrue(strength > previous, set + " is stronger than the set before");
            previous = strength;
        }
    }

    /** The ranger effects the client plays by name ({@code RangerFx}); written by {@code tools/ranger_fx.py}. */
    private static final List<String> RANGER_EFFECTS = List.of("pop", "muzzle_charged", "muzzle_energy", "crit",
            "eject", "empty", "jam", "mode_switch", "reload_done", "special", "equip", "charge_1", "charge_2",
            "charge_3", "charge_full", "draw_full", "charge_cancel", "split", "critter_trail", "critter_pop");
    private static final List<String> RANGER_STYLES = List.of("foam", "bolt", "bubble", "pearl", "frost", "ember",
            "venom", "electric", "abyssal", "celestial", "rainbow", "draconic", "chain", "phantom", "gravity",
            "homing", "sticky", "explosive", "rail", "singularity", "time", "tidal");
    private static final List<String> RANGER_FIELDS = List.of("frost", "venom", "rift", "singularity", "portal",
            "foam_bomb", "starfall", "time", "gravity", "slice", "ember");

    @Test
    void everyRangerEffectIsThere() throws IOException {
        Map<String, FxEffect> effects = load();
        for (String name : RANGER_EFFECTS) {
            assertTrue(effects.containsKey("bubblegun:ranger/" + name), "missing ranger/" + name);
        }
        for (String style : RANGER_STYLES) {
            assertTrue(effects.containsKey("bubblegun:ranger/trail_" + style), "missing trail " + style);
            assertTrue(effects.containsKey("bubblegun:ranger/hit_" + style), "missing hit " + style);
        }
        for (String field : RANGER_FIELDS) {
            assertTrue(effects.containsKey("bubblegun:ranger/field_" + field), "missing field " + field);
        }
    }

    @Test
    void rangerShotsHaveSeveralLayersAndFanAlongTheAim() throws IOException {
        Map<String, FxEffect> effects = load();
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            FxEffect muzzle = effects.get("bubblegun:ranger/muzzle_" + weapon.id());
            assertTrue(muzzle.emitters().size() >= 4, weapon.id() + " has at least four layers");
        }
    }

    @Test
    void rangerTrailsFollowTheirProjectileAndFieldsLast() throws IOException {
        Map<String, FxEffect> effects = load();
        for (String style : RANGER_STYLES) {
            FxEffect trail = effects.get("bubblegun:ranger/trail_" + style);
            assertTrue(trail.emitters().stream().anyMatch(emitter -> emitter.particle().follow()),
                    style + " trail follows its projectile");
        }
        for (String field : RANGER_FIELDS) {
            FxEffect zone = effects.get("bubblegun:ranger/field_" + field);
            assertTrue(zone.emitters().stream().allMatch(emitter -> emitter.mode() == FxEffect.Mode.STREAM),
                    field + " keeps going while its field lasts");
        }
    }

    @Test
    void everyRangerWeaponHasItsOwnMuzzleTrailAndHit() throws IOException {
        Map<String, FxEffect> effects = load();
        assertEquals(51, RangerRoster.ALL.size(), "the roster has its fifty weapons and the Divine Tidebreaker");
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            for (String part : List.of("muzzle_", "trail_", "hit_")) {
                assertTrue(effects.containsKey("bubblegun:ranger/" + part + weapon.id()),
                        "missing ranger/" + part + weapon.id());
            }
        }
        for (String name : List.of("trail_charged", "charged_flash")) {
            assertTrue(effects.containsKey("bubblegun:ranger/" + name), "missing ranger/" + name);
        }
        for (RangerRarity rarity : RangerRarity.values()) {
            String name = "crit_" + rarity.name().toLowerCase(Locale.ROOT);
            assertTrue(effects.containsKey("bubblegun:ranger/" + name), "missing ranger/" + name);
        }
    }

    @Test
    void weaponShotsGainTheirRarityLayers() throws IOException {
        Map<String, FxEffect> effects = load();
        for (RangerRoster.Entry weapon : RangerRoster.ALL) {
            int rank = weapon.rarity().ordinal();
            String id = weapon.id();
            FxEffect muzzle = effects.get("bubblegun:ranger/muzzle_" + id);
            FxEffect trail = effects.get("bubblegun:ranger/trail_" + id);
            FxEffect hit = effects.get("bubblegun:ranger/hit_" + id);
            assertTrue(muzzle.flash() != null && hit.flash() != null, id + " flashes at the muzzle and the hit");
            assertTrue(muzzle.emitters().stream().anyMatch(emitter ->
                    emitter.particle().motion().direction() == FxEffect.Direction.AIM), id + " fans along the aim");
            assertTrue(trail.emitters().stream().anyMatch(emitter -> emitter.particle().follow()),
                    id + " trail follows its projectile");
            // The rarity layers (base ribbon; sparks; glow and rings; spiral bubbles; second ribbon; lingering
            // motes; rainbow ribbon and rings) and at least one emitter of the weapon's signature.
            int layers = 1 + (rank >= 1 ? 1 : 0) + (rank >= 2 ? 2 : 0) + (rank >= 3 ? 1 : 0) + (rank >= 4 ? 1 : 0)
                    + (rank >= 5 ? 1 : 0) + (rank >= 6 ? 2 : 0);
            assertTrue(trail.emitters().size() >= layers + 1, id + " trail has its rarity's layers");
            assertEquals(rank >= RangerRarity.EPIC.ordinal(), !muzzle.distortions().isEmpty(),
                    id + ": air ripples at the muzzle from Epic up");
            assertEquals(rank >= RangerRarity.LEGENDARY.ordinal(), muzzle.shake() != null,
                    id + ": the shooter's camera shakes from Legendary up");
            boolean pulses = rank == RangerRarity.SUPREME.ordinal()
                    || rank >= RangerRarity.MYTHIC.ordinal() && weapon.category() != WeaponCategory.RIFLE;
            assertEquals(pulses, muzzle.pulse() != null, id + ": chromatic kick from Mythic up (not rapid rifles)");
            assertEquals(rank >= RangerRarity.LEGENDARY.ordinal(), hit.distortions().stream().anyMatch(
                    distortion -> distortion.shape() == FxEffect.DistortionShape.RING_WAVE),
                    id + ": a shockwave where it lands from Legendary up");
            assertEquals(rank == RangerRarity.SUPREME.ordinal(), hit.shake() != null,
                    id + ": only Supreme hits explode hard enough to shake");
        }
    }
}
