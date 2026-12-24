package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.ranger.core.ImpactKind;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The projectile VFX framework's pure parts: profiles, timelines, pools, budgets and the sound mix. */
class VfxFrameworkTest {

    private static final float EPSILON = 1.0e-4f;

    private static final String BASE = """
            {"archetype": "bubble",
             "palette": {"core": "#FFFFFF", "shell": "#7FE7FF"},
             "model": {"wobble": 0.1, "wobble_hertz": 3},
             "trail": {"length": 0.5, "layers": [
               {"kind": "core", "width": [[0, 0.05], [1, 0]], "color": "core", "fade": 0.2},
               {"kind": "afterimage", "every": 0.05, "min_quality": "medium"}]},
             "phases": {
               "release": [{"fx": "ranger/flash", "sound": "ranger.pop"}],
               "impact": {"entity": [{"fx": "ranger/burst", "scale_by": "target_size"}]}}}""";

    private static final String CHILD = """
            {"extends": "base/bubble",
             "palette": {"accent": "#80FF7AE0"},
             "model": {"spin": 180},
             "shells": [{"radius": 0.2, "material": "emissive", "color": "accent", "pulse": 0.1, "hertz": 4}],
             "phases": {
               "charge": [{"fx": "ranger/charge_swirl", "repeat": {"every": 0.1, "times": 5}, "scale_by": "charge"}],
               "impact": {"block": [{"at": 0.05, "fx": "bubblegun:ranger/foam_splash", "follow": "projectile"}]}}}""";

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static VfxProfile child(List<String> warnings) {
        Map<String, JsonObject> files = new HashMap<>();
        files.put("base/bubble", json(BASE));
        return VfxProfileParser.parse("bubblewood_bow", json(CHILD), files::get, warnings::add);
    }

    @Test
    void aProfileInheritsItsBaseAndOverridesIt() {
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = child(warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals("bubble", profile.archetype());
        assertEquals(0x80FF7AE0, (int) profile.palette().get("accent"));
        assertEquals(0xFF7FE7FF, (int) profile.palette().get("shell"), "merged from the base");
        assertEquals(0.1f, profile.model().wobble(), EPSILON, "the base's wobble kept");
        assertEquals(180.0f, profile.model().spin(), EPSILON, "its own spin added");
        assertEquals(1, profile.shells().size());
        assertEquals(FxEffect.Material.EMISSIVE, profile.shells().get(0).material());
        assertEquals(0x80FF7AE0, profile.color(profile.shells().get(0).tint()));
        assertEquals(2, profile.trail().layers().size());
        assertEquals(0.05f, profile.trail().layers().get(0).width().at(0.0f), EPSILON);
        assertEquals(0.0f, profile.trail().layers().get(0).width().at(1.0f), EPSILON);
        assertEquals("bubblegun:ranger/flash", profile.cues(VfxPhase.RELEASE).get(0).fx(), "namespace added");
        assertEquals("bubblegun:ranger.pop", profile.cues(VfxPhase.RELEASE).get(0).sound());
        assertEquals(VfxCue.Follow.PROJECTILE, profile.cues(VfxPhase.IMPACT_BLOCK).get(0).follow());
        assertEquals(VfxCue.ScaleBy.TARGET_SIZE, profile.cues(VfxPhase.IMPACT_ENTITY).get(0).scaleBy(),
                "the base's impact kept beside the child's");
    }

    @Test
    void missingPhasesFallBackToTheirStandIns() {
        VfxProfile profile = child(new ArrayList<>());
        assertSame(profile.cues(VfxPhase.IMPACT_ENTITY), profile.cues(VfxPhase.IMPACT_BOSS), "a boss as a creature");
        assertSame(profile.cues(VfxPhase.IMPACT_BLOCK), profile.cues(VfxPhase.IMPACT_LIQUID), "liquid as a block");
        assertSame(profile.cues(VfxPhase.CHARGE), profile.cues(VfxPhase.CHARGE_FULL), "full charge as a charge");
        assertTrue(profile.cues(VfxPhase.TRANSFORM).isEmpty(), "nothing stands in for a transformation");
        assertEquals(VfxPhase.IMPACT_LIQUID, VfxPhase.of(ImpactKind.LIQUID));
        assertEquals(VfxPhase.FADE, VfxPhase.of(ImpactKind.EXPIRE));
        for (VfxPhase phase : VfxPhase.values()) {
            int hops = 0;
            for (VfxPhase step = phase.fallback(); step != null; step = step.fallback()) {
                assertTrue(++hops < VfxPhase.values().length, phase + " falls back in a circle");
            }
        }
    }

    @Test
    void mistakesAreWarnedAboutAndMadeSafe() {
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse("broken", json("""
                {"palette": {"core": "red"}, "model": {"scale": 99, "spni": 3},
                 "trail": {"layers": [{"kind": "laser"}, {"kind": "core", "width": [[0.5, 1], [0.2, 0]]}]},
                 "phases": {"lift_off": [], "release": [{"at": -3, "fx": "x", "repeat": {"times": 100000}},
                   {"volume": 2}, {"fx": "y", "follow": "sideways", "tint": "nowhere"}]}}"""), name -> null,
                warnings::add);
        String all = String.join("\n", warnings);
        for (String expected : new String[] {"palette colour core", "scale 99", "unknown key 'spni'",
            "trail layer kind", "rising t", "unknown phase lift_off", "plays nothing", "follow must be",
            "not in the palette", "at -3"}) {
            assertTrue(all.contains(expected), "warned about " + expected + " in:\n" + all);
        }
        assertEquals(8.0f, profile.model().scale(), EPSILON, "clamped");
        assertEquals(1, profile.trail().layers().size(), "the bad layer dropped");
        List<VfxCue> release = profile.cues(VfxPhase.RELEASE);
        assertEquals(2, release.size(), "the cue playing nothing dropped");
        assertEquals(0.0f, release.get(0).at(), EPSILON);
        assertEquals(VfxTimeline.MAX_REPEATS, release.get(0).repeatTimes());
        assertEquals(VfxCue.Follow.NONE, release.get(1).follow());
    }

    @Test
    void extendsChainsThatLoopOrDoNotExistAreReported() {
        Map<String, JsonObject> files = new HashMap<>();
        files.put("a", json("{\"extends\": \"b\", \"archetype\": \"a\"}"));
        files.put("b", json("{\"extends\": \"a\", \"archetype\": \"b\"}"));
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse("a", files.get("a"), files::get, warnings::add);
        assertEquals("a", profile.archetype());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("circular")), warnings.toString());
        warnings.clear();
        VfxProfileParser.parse("c", json("{\"extends\": \"nowhere\"}"), files::get, warnings::add);
        assertTrue(warnings.stream().anyMatch(w -> w.contains("unknown profile nowhere")), warnings.toString());
    }

    @Test
    void aTimelinePlaysEachCueWhenDueRepeatsIncludedAndThenEnds() {
        VfxProfile profile = VfxProfileParser.parse("t", json("""
                {"phases": {"flight": [
                  {"at": 0.0, "fx": "a"},
                  {"at": 0.2, "fx": "b", "repeat": {"every": 0.1, "times": 3}},
                  {"at": 0.1, "fx": "c", "min_quality": "ultra"}]}}"""), name -> null, warning -> { });
        VfxTimeline<String> timeline = new VfxTimeline<>();
        timeline.start(profile, VfxPhase.FLIGHT, "subject", 10.0f, 1.0f, FxQuality.HIGH);
        List<String> played = new ArrayList<>();
        VfxTimeline.Sink<String> sink = (line, cue, occurrence) -> played.add(cue.fx() + occurrence);
        assertFalse(timeline.advance(10.0f, sink));
        assertEquals(List.of("bubblegun:a0"), played);
        assertFalse(timeline.advance(10.25f, sink));
        assertEquals(List.of("bubblegun:a0", "bubblegun:b0"), played);
        assertTrue(timeline.advance(11.0f, sink), "ends after the last repeat");
        assertEquals(List.of("bubblegun:a0", "bubblegun:b0", "bubblegun:b1", "bubblegun:b2"), played,
                "the ultra-only cue skipped at high");
        assertEquals(0.4f, timeline.length(), EPSILON);
        assertTrue(timeline.advance(20.0f, sink));
        assertEquals(4, played.size(), "nothing more once finished");
    }

    @Test
    void aTimelineNeverOutlivesItsLimit() {
        VfxProfile profile = VfxProfileParser.parse("long", json("""
                {"phases": {"residue": [{"fx": "a", "repeat": {"every": 1, "times": 200}}]}}"""), name -> null,
                warning -> { });
        VfxTimeline<Object> timeline = new VfxTimeline<>();
        timeline.start(profile, VfxPhase.RESIDUE, new Object(), 0.0f, 1.0f, FxQuality.ULTRA);
        int[] count = new int[1];
        assertTrue(timeline.advance(VfxTimeline.MAX_PHASE_SECONDS + 1.0f, (line, cue, n) -> count[0]++));
        assertEquals((int) VfxTimeline.MAX_PHASE_SECONDS + 1, count[0], "only the repeats within the limit play");
        assertTrue(timeline.advance(Float.NaN, (line, cue, n) -> count[0]++), "a broken clock ends it");
        timeline.clear();
        assertEquals(null, timeline.subject(), "cleared timelines hold nothing");
    }

    @Test
    void poolsReuseAndCountWhatIsLentOut() {
        EffectPool<VfxTimeline<String>> pool = new EffectPool<>("timelines", VfxTimeline::new, VfxTimeline::clear,
                4);
        List<VfxTimeline<String>> lent = new ArrayList<>();
        for (int round = 0; round < 50; round++) {
            for (int index = 0; index < 6; index++) {
                lent.add(pool.acquire());
            }
            lent.forEach(pool::release);
            lent.clear();
        }
        assertEquals(0, pool.inUse(), "everything came back");
        assertEquals(4, pool.free(), "no more kept than its capacity");
        assertTrue(pool.created() <= 6 + 2 * 49, "made few and reused the rest: " + pool.created());
        VfxTimeline<String> one = pool.acquire();
        assertTrue(pool.release(one));
        assertFalse(pool.release(one), "a second release is refused");
        assertFalse(pool.release(new VfxTimeline<>()), "a stranger is refused");
        assertEquals(2, pool.rejected());
        assertThrows(IllegalArgumentException.class, () -> new EffectPool<>("x", Object::new, o -> { }, -1));
    }

    @Test
    void budgetsAdmitByPriorityAndScaleDetailByDistance() {
        PerformanceManager manager = new PerformanceManager(FxQuality.LOW);
        assertFalse(manager.budget().afterimages());
        assertEquals(PerformanceManager.Admission.START,
                manager.admit(PerformanceManager.Priority.FAR, 3, 4, PerformanceManager.Priority.FAR));
        assertEquals(PerformanceManager.Admission.REFUSE,
                manager.admit(PerformanceManager.Priority.FAR, 4, 4, PerformanceManager.Priority.FAR));
        assertEquals(PerformanceManager.Admission.EVICT_LOWEST,
                manager.admit(PerformanceManager.Priority.OWN, 4, 4, PerformanceManager.Priority.NEARBY));
        assertEquals(PerformanceManager.Admission.EVICT_LOWEST,
                manager.admit(PerformanceManager.Priority.SPECIAL, 4, 4, PerformanceManager.Priority.SPECIAL));
        assertEquals(1, manager.refused());
        assertEquals(2, manager.evicted());
        assertEquals(PerformanceManager.Detail.FULL, manager.detail(1000.0f, PerformanceManager.Priority.OWN));
        assertEquals(PerformanceManager.Detail.FULL, manager.detail(5.0f, PerformanceManager.Priority.NEARBY));
        assertEquals(PerformanceManager.Detail.REDUCED, manager.detail(20.0f, PerformanceManager.Priority.NEARBY));
        assertEquals(PerformanceManager.Detail.MINIMAL, manager.detail(Float.NaN, PerformanceManager.Priority.FAR));
        for (FxQuality quality : FxQuality.values()) {
            PerformanceManager.Budget budget = PerformanceManager.budget(quality);
            assertTrue(budget.timelines() > 0 && budget.trails() > 0 && budget.trailPoints() >= 16,
                    quality + " still draws trails that read");
            assertTrue(budget.fullRange() < budget.reducedRange(), quality.toString());
        }
        manager.recordFrame(2_000_000L);
        manager.recordFrame(4_000_000L);
        assertEquals(3.0, manager.averageMillis(), 1.0e-9);
        assertEquals(4.0, manager.worstMillis(), 1.0e-9);
    }

    @Test
    void theSoundMixMergesEchoesAndLimitsStarts() {
        SoundCueSystem sounds = new SoundCueSystem();
        SoundCueSystem.Decision first = sounds.ask("hit", 0, 0, 0, PerformanceManager.Priority.NEARBY, 1000L);
        assertTrue(first.play());
        SoundCueSystem.Decision echo = sounds.ask("hit", 0.5, 0, 0, PerformanceManager.Priority.NEARBY, 1010L);
        assertFalse(echo.play(), "the same sound at the same place and moment merges");
        assertTrue(echo.volume() > 1.0f, "and makes the first louder");
        assertTrue(sounds.ask("hit", 10, 0, 0, PerformanceManager.Priority.NEARBY, 1010L).play(), "elsewhere plays");
        assertTrue(sounds.ask("hit", 0, 0, 0, PerformanceManager.Priority.NEARBY, 1200L).play(), "later plays");
        int started = 0;
        for (int index = 0; index < 30; index++) {
            if (sounds.ask("pop" + index, index * 3.0, 0, 0, PerformanceManager.Priority.FAR, 5000L).play()) {
                started++;
            }
        }
        assertEquals(SoundCueSystem.limit(PerformanceManager.Priority.FAR), started, "a window holds only a few");
        assertTrue(sounds.ask("own", 0, 0, 0, PerformanceManager.Priority.OWN, 5000L).play(),
                "the player's own sound has its own room");
        assertEquals(1, sounds.merged());
        assertNotNull(sounds.toString());
    }
}
