package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The spring's stability and behaviour. */
class SpringBoneTest {

    private static final float TICK = 0.05f;
    private static final SpringPreset[] PRESETS = {SpringPreset.BUBBLE, SpringPreset.LIQUID, SpringPreset.INCLUSION};

    private static boolean within(SpringBone spring) {
        SpringPreset preset = spring.preset();
        float pitch = spring.pitch(1.0f);
        float roll = spring.roll(1.0f);
        float stretch = spring.stretch(1.0f);
        return Float.isFinite(pitch) && Float.isFinite(roll) && Float.isFinite(stretch)
                && Math.abs(pitch) <= preset.maxAngle() + 1.0e-6f && Math.abs(roll) <= preset.maxAngle() + 1.0e-6f
                && Math.abs(stretch) <= preset.maxStretch() + 1.0e-6f;
    }

    @Test
    void staysAtRestWithoutMotion() {
        SpringBone spring = new SpringBone(SpringPreset.BUBBLE);
        for (int tick = 0; tick < 100; tick++) {
            spring.step(TICK, 0.0f, 0.0f, 0.0f, 0.0f);
        }
        assertEquals(0.0f, spring.pitch(1.0f), 1.0e-6f);
        assertEquals(0.0f, spring.stretch(0.5f), 1.0e-6f);
    }

    @Test
    void doesNotBlowUpOnHugeSteps() {
        for (SpringPreset preset : PRESETS) {
            SpringBone spring = new SpringBone(preset);
            for (int tick = 0; tick < 50; tick++) {
                spring.step(tick % 2 == 0 ? 1000.0f : 5.0f, tick % 3 * 40.0f, -tick * 3.0f, tick % 2 * 60.0f,
                        tick * 10.0f);
                assertTrue(within(spring), preset + " left its bounds at tick " + tick);
            }
        }
    }

    @Test
    void aZeroOrBrokenStepChangesNothing() {
        SpringBone spring = new SpringBone(SpringPreset.BUBBLE);
        spring.step(TICK, 0.0f, 0.0f, 0.0f, 0.0f);
        spring.step(TICK, 6.0f, 0.0f, 0.0f, 0.0f);
        float before = spring.pitch(1.0f);
        spring.step(0.0f, 50.0f, 50.0f, 50.0f, 50.0f);
        assertEquals(before, spring.pitch(1.0f), 1.0e-6f);
        spring.step(Float.NaN, 50.0f, 50.0f, 50.0f, 50.0f);
        spring.step(-1.0f, 50.0f, 50.0f, 50.0f, 50.0f);
        spring.step(Float.POSITIVE_INFINITY, 50.0f, 50.0f, 50.0f, 50.0f);
        assertEquals(before, spring.pitch(1.0f), 1.0e-6f);
        // Between steps it shows the last state once a step has done nothing.
        assertEquals(before, spring.pitch(0.0f), 1.0e-6f);
    }

    @Test
    void ignoresInputsThatAreNotNumbers() {
        for (SpringPreset preset : PRESETS) {
            SpringBone spring = new SpringBone(preset);
            for (int tick = 0; tick < 40; tick++) {
                spring.step(TICK, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN);
                assertTrue(within(spring));
            }
            assertEquals(0.0f, spring.pitch(1.0f), 1.0e-6f);
            assertTrue(Float.isFinite(spring.roll(Float.NaN)));
        }
    }

    @Test
    void leansBackWhenSpeedingUpAndSettles() {
        SpringBone spring = new SpringBone(SpringPreset.BUBBLE);
        spring.step(TICK, 0.0f, 0.0f, 0.0f, 0.0f);
        float least = 0.0f;
        for (int tick = 0; tick < 10; tick++) {
            spring.step(TICK, 5.6f, 0.0f, 0.0f, 0.0f);
            least = Math.min(least, spring.pitch(1.0f));
        }
        assertTrue(least < -0.1f, "a sprint start throws the bubble back: " + least);
        for (int tick = 0; tick < 200; tick++) {
            spring.step(TICK, 0.0f, 0.0f, 0.0f, 0.0f);
        }
        assertEquals(0.0f, spring.pitch(1.0f), 1.0e-3f);
    }

    @Test
    void squashesOnAJumpAndAppliesToAPose() {
        SpringBone spring = new SpringBone(SpringPreset.BUBBLE);
        spring.step(TICK, 0.0f, 0.0f, 0.0f, 0.0f);
        spring.step(TICK, 0.0f, 0.0f, 8.4f, 0.0f);
        spring.step(TICK, 0.0f, 0.0f, 8.0f, 0.0f);
        assertTrue(spring.stretch(1.0f) < 0.0f || spring.stretch(1.0f) > 0.0f);
        GeoPose pose = new GeoPose(1);
        spring.applyTo(pose, 0, 1.0f);
        assertTrue(Float.isFinite(pose.scaleY(0)));
        spring.applyTo(pose, 7, 1.0f);
        spring.reset();
        assertEquals(0.0f, spring.stretch(1.0f), 0.0f);
    }

    @Test
    void refusesBrokenPresets() {
        assertThrows(IllegalArgumentException.class, () -> new SpringPreset(0, 1, 0, 0, 0, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new SpringPreset(1, -1, 0, 0, 0, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new SpringPreset(1, 1, Float.NaN, 0, 0, 1, 0, 0));
    }
}
