package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxEffectParser;
import com.example.bubblegun.client.fx.FxQuality;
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
import java.util.List;

/**
 * The Divine Tidebreaker's looks (written by {@code tools/ranger_vfx.py}): its full draw's spear dresses every phase
 * from the awakening of the ocean to the soaked ground, carries the palette the code draws the spear's frames in and
 * runs its water along its flight; the large bubbles carry their spinning water core and burst bigger than the small
 * ones, which stay cheap because they come by the dozen; the legacy tidal style has its trail and hit.
 */
class TidebreakerContentTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final String NAMESPACE = VfxProfileParser.NAMESPACE + ":";
    private static final String WEAPON = "divine_tidebreaker";
    /** The colours the client's code reads for the spear's frames. */
    private static final List<String> PALETTE = List.of("shell", "rim", "glow", "accent", "foam", "core", "deep");
    /** A small bubble's burst plays for each of dozens at once: at most this many emitters. */
    private static final int MINI_MAX_EMITTERS = 4;

    private static VfxProfile profile(String id) throws IOException {
        Path folder = ASSETS.resolve("vfx/projectile");
        Path file = folder.resolve(id + ".json");
        assertTrue(Files.isRegularFile(file), "missing profile " + id);
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse(id, read(file), name -> {
            try {
                Path base = folder.resolve(name + ".json");
                return Files.isRegularFile(base) ? read(base) : null;
            } catch (IOException exception) {
                throw new IllegalStateException("cannot read profile " + name, exception);
            }
        }, warnings::add);
        assertTrue(warnings.isEmpty(), id + " reads cleanly: " + warnings);
        return profile;
    }

    private static JsonObject read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static FxEffect effect(String id) throws IOException {
        String path = id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
        Path file = ASSETS.resolve("fx/" + path + ".json");
        assertTrue(Files.isRegularFile(file), "missing effect " + id);
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return FxEffectParser.parse(file.toString(), NAMESPACE + path, reader);
        }
    }

    private static void seenAndHeard(VfxProfile profile, VfxPhase phase) {
        List<VfxCue> cues = profile.cues(phase);
        assertTrue(cues.stream().anyMatch(cue -> cue.fx() != null && cue.playsAt(FxQuality.LOW)),
                profile.id() + " " + phase.key() + " shows something at Low quality");
        assertTrue(cues.stream().anyMatch(cue -> cue.sound() != null), profile.id() + " " + phase.key() + " is heard");
    }

    @Test
    void theSpearDressesEveryPhaseOfItsShot() throws IOException {
        VfxProfile spear = profile(WEAPON + "_charged");
        for (VfxPhase phase : List.of(VfxPhase.PREPARE, VfxPhase.CHARGE, VfxPhase.CHARGE_FULL, VfxPhase.RELEASE,
                VfxPhase.EXPLODE, VfxPhase.SPLIT, VfxPhase.RESIDUE)) {
            seenAndHeard(spear, phase);
        }
        assertTrue(spear.cues(VfxPhase.FLIGHT).stream().anyMatch(cue -> cue.sound() != null), "the spear roars");
        for (String key : PALETTE) {
            assertTrue(spear.palette().containsKey(key), "the spear's palette has " + key);
        }
        assertTrue(spear.trail().emitters().stream().anyMatch(cue -> cue.playsAt(FxQuality.LOW)),
                "the spear sheds water along its flight even at Low quality");
        assertTrue(spear.trail().length() > 2.0f * profile(WEAPON).trail().length(),
                "the spear's wake runs far longer than the water arrow's");
    }

    @Test
    void theWaterArrowSplashesWhereItLands() throws IOException {
        VfxProfile arrow = profile(WEAPON);
        assertTrue(arrow.cues(VfxPhase.IMPACT_ENTITY).stream().anyMatch(cue -> cue.fx() != null
                && cue.fx().endsWith("tide/arrow_splash")), "the water arrow splashes");
        assertTrue(arrow.cues(VfxPhase.RELEASE).stream().anyMatch(cue -> cue.fx() != null
                && cue.fx().endsWith("tide/arrow_release")), "the water arrow leaves the bow in a jet");
        // The bow's draw plays the weapon's own profile, so it carries the ocean's draw whatever it looses.
        for (VfxPhase phase : List.of(VfxPhase.PREPARE, VfxPhase.CHARGE, VfxPhase.CHARGE_FULL)) {
            seenAndHeard(arrow, phase);
            assertTrue(arrow.cues(phase).stream().anyMatch(cue -> cue.fx() != null && cue.fx().contains("tide/")),
                    "the bow's " + phase.key() + " is the ocean's");
        }
    }

    @Test
    void theBubblesBurstInACascade() throws IOException {
        VfxProfile giant = profile(WEAPON + "/giant_bubble");
        VfxProfile mini = profile(WEAPON + "/mini_bubble");
        seenAndHeard(giant, VfxPhase.EXPLODE);
        seenAndHeard(mini, VfxPhase.EXPLODE);
        assertTrue(giant.trail().emitters().stream().anyMatch(cue -> cue.fx() != null
                && cue.fx().endsWith("tide/bubble_core")), "a large bubble carries its spinning water core");
        int giantEmitters = 0;
        for (VfxCue cue : giant.cues(VfxPhase.EXPLODE)) {
            if (cue.fx() != null) {
                giantEmitters += effect(cue.fx()).emitters().size();
            }
        }
        int miniEmitters = 0;
        for (VfxCue cue : mini.cues(VfxPhase.EXPLODE)) {
            if (cue.fx() != null) {
                miniEmitters += effect(cue.fx()).emitters().size();
            }
        }
        assertTrue(miniEmitters <= MINI_MAX_EMITTERS, "a small bubble's burst stays cheap: " + miniEmitters);
        assertTrue(giantEmitters > miniEmitters, "a large bubble bursts bigger than a small one");
        assertTrue(mini.shells().size() < giant.shells().size(), "a small bubble wears fewer films");
    }

    @Test
    void theDrawnBowRoarsAndSplashes() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        for (String id : List.of("ranger.vfx.special.tide_draw_roar", "ranger.vfx.special.tide_draw_flare")) {
            assertTrue(sounds.has(id), "sounds.json has " + id);
            for (JsonElement sound : sounds.getAsJsonObject(id).getAsJsonArray("sounds")) {
                String name = sound.getAsJsonObject().get("name").getAsString().substring(NAMESPACE.length());
                assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/" + name + ".ogg")), name + ".ogg exists");
            }
        }
    }

    @Test
    void theTidalStyleHasItsTrailAndHit() throws IOException {
        for (String name : List.of("ranger/trail_tidal", "ranger/hit_tidal", "ranger/muzzle_" + WEAPON,
                "ranger/trail_" + WEAPON, "ranger/hit_" + WEAPON)) {
            assertTrue(!effect(name).emitters().isEmpty(), name + " draws something");
        }
    }
}
