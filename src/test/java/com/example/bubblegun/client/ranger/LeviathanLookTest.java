package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.LeviathanLook;
import com.example.bubblegun.ranger.core.LeviathanPath;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * How the Leviathan's parts are timed and shaped: it forms head to tail within its forming, breaks head to tail
 * within its break, each part's swim a little behind the one before it, its body tapering and swaying, and every
 * animation a phase asks for is in its model's file.
 */
class LeviathanLookTest {

    private static final Path ANIMATIONS = Path.of("src/main/resources/assets/bubblegun/animations/ranger/projectile");
    private static final int COUNT = LeviathanPath.SEGMENTS + 1;

    @Test
    void eachPhasePlaysAnAnimationItsModelHas() throws IOException {
        for (LeviathanPhase phase : LeviathanPhase.values()) {
            for (boolean head : new boolean[] {true, false}) {
                String action = LeviathanLook.action(head, phase);
                if (action == null) {
                    continue;
                }
                for (String model : head ? new String[] {LeviathanLook.HEAD}
                        : new String[] {LeviathanLook.SEGMENT, LeviathanLook.TAIL}) {
                    String file = Files.readString(ANIMATIONS.resolve(model + ".animation.json"));
                    assertTrue(file.contains("\"animation.ranger.projectile." + model + "." + action + "\""),
                            model + " has " + action);
                    assertTrue(file.contains("\"animation.ranger.projectile." + model + ".swim\""),
                            model + " swims");
                }
            }
        }
        assertNull(LeviathanLook.action(true, LeviathanPhase.SWIM), "the head only swims while it swims");
        assertNull(LeviathanLook.action(false, LeviathanPhase.JAWS), "the body has no jaws");
        assertEquals("jaws", LeviathanLook.action(true, LeviathanPhase.JAWS));
    }

    @Test
    void itFormsHeadToTailWithinItsForming() {
        float end = LeviathanPhase.FORM.maxTicks();
        for (int index = 0; index < COUNT; index++) {
            assertEquals(1.0f, LeviathanLook.formed(LeviathanPhase.FORM, end, index, COUNT), 1.0e-6f,
                    "part " + index + " has formed by the end of the forming");
            assertEquals(1.0f, LeviathanLook.formed(LeviathanPhase.SWIM, 0.0f, index, COUNT), 1.0e-6f);
            if (index > 0) {
                float half = end * 0.5f;
                assertTrue(LeviathanLook.formed(LeviathanPhase.FORM, half, index, COUNT)
                        <= LeviathanLook.formed(LeviathanPhase.FORM, half, index - 1, COUNT),
                        "part " + index + " forms after the one before it");
            }
        }
        assertEquals(0.0f, LeviathanLook.formed(LeviathanPhase.FORM, 0.0f, COUNT - 1, COUNT), 1.0e-6f,
                "the tail is not there at the start");
        assertEquals(0.0f, LeviathanLook.formed(LeviathanPhase.FORM, Float.NaN, 0, COUNT), 1.0e-6f);
    }

    @Test
    void itBreaksHeadToTailWithinItsBreak() {
        float end = LeviathanPhase.BREAK.maxTicks();
        assertEquals(0.0f, LeviathanLook.breakDelay(1, COUNT), 1.0e-6f, "the part behind the head bursts first");
        assertEquals(end - LeviathanLook.PART_BREAK_TICKS, LeviathanLook.breakDelay(COUNT, COUNT), 1.0e-4f,
                "the tail bursts just in time to finish with the phase");
        for (int order = 2; order <= COUNT; order++) {
            assertTrue(LeviathanLook.breakDelay(order, COUNT) > LeviathanLook.breakDelay(order - 1, COUNT),
                    "part " + order + " bursts after the one before it");
        }
        assertEquals(5.0f, LeviathanLook.actionTicks(LeviathanPhase.BREAK, 5.0f, 0, COUNT), 1.0e-6f,
                "the head breaks from the start");
        assertEquals(0.0f, LeviathanLook.actionTicks(LeviathanPhase.BREAK, 0.0f, COUNT, COUNT), 1.0e-6f,
                "a part waiting its turn stands at its start");
        assertEquals(7.0f, LeviathanLook.actionTicks(LeviathanPhase.JAWS, 7.0f, 3, COUNT), 1.0e-6f,
                "other phases run on the phase's time");
        assertEquals(0.0f, LeviathanLook.actionTicks(LeviathanPhase.FORM, Float.NaN, 0, COUNT), 1.0e-6f);
    }

    @Test
    void itTapersSwaysAndSwimsOutOfStep() {
        assertEquals(1.0f, LeviathanLook.taper(0, COUNT), 1.0e-6f, "full thickness behind the head");
        assertEquals(LeviathanLook.TAIL_TAPER, LeviathanLook.taper(COUNT - 1, COUNT), 1.0e-5f, "thinnest at the tail");
        for (int index = 1; index < COUNT; index++) {
            assertTrue(LeviathanLook.taper(index, COUNT) < LeviathanLook.taper(index - 1, COUNT), "it tapers");
            assertTrue(Math.abs(LeviathanLook.sway(index * 3.0f, index)) < 0.2f, "it sways gently");
        }
        assertEquals(1.0f, LeviathanLook.taper(0, 1), 1.0e-6f, "a body of one part does not taper");
        for (float age : new float[] {0.0f, 7.5f, 1234.0f}) {
            for (int order = 0; order <= COUNT; order++) {
                float seconds = LeviathanLook.swimSeconds(age, order);
                assertTrue(seconds >= 0.0f && seconds < 1.0f, "the swim stays within its loop");
            }
        }
        assertTrue(LeviathanLook.swimSeconds(20.5f, 0) != LeviathanLook.swimSeconds(20.5f, 1),
                "each part swims a little behind the one before it");
        int rings = 0;
        for (int index = 0; index < LeviathanPath.SEGMENTS; index++) {
            rings += LeviathanLook.ringed(index) ? 1 : 0;
        }
        assertTrue(rings >= 3 && rings <= 6, "a few water rings along the body, not one on every segment");
    }
}
