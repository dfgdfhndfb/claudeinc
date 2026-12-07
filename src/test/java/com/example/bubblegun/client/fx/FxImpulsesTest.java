package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kicks and camera shake: decay, distance falloff, bad numbers and overflow. */
class FxImpulsesTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void aKickStartsAtFullStrengthAndDecaysToNothing() {
        FxImpulses kicks = new FxImpulses(0.0f);
        kicks.add(0.8f, 1.0f);
        assertEquals(0.8f, kicks.value(), EPSILON);
        float previous = kicks.value();
        for (int frame = 0; frame < 9; frame++) {
            kicks.step(0.1f);
            float now = kicks.value();
            assertTrue(now < previous, "keeps falling");
            assertTrue(now > 0.0f);
            previous = now;
        }
        assertEquals(0.8f * 0.1f * 0.1f, kicks.value(), 1.0e-4f);
        kicks.step(0.2f);
        assertEquals(0.0f, kicks.value(), EPSILON);
        assertEquals(0, kicks.count());
    }

    @Test
    void halfWayThroughAKickAQuarterIsLeft() {
        FxImpulses kicks = new FxImpulses(0.0f);
        kicks.add(1.0f, 2.0f);
        kicks.step(1.0f);
        assertEquals(0.25f, kicks.value(), EPSILON);
    }

    @Test
    void anAttackRisesBeforeFalling() {
        FxImpulses kicks = new FxImpulses(0.2f);
        kicks.add(10.0f, 1.0f);
        assertEquals(0.0f, kicks.value(), EPSILON);
        kicks.step(0.2f);
        assertEquals(10.0f, kicks.value(), 1.0e-3f);
        kicks.step(0.4f);
        assertEquals(2.5f, kicks.value(), 1.0e-3f);
    }

    @Test
    void kicksAddUpIncludingNegativeOnes() {
        FxImpulses kicks = new FxImpulses(0.0f);
        kicks.add(5.0f, 1.0f);
        kicks.add(-2.0f, 1.0f);
        assertEquals(3.0f, kicks.value(), EPSILON);
    }

    @Test
    void uselessKicksAndStepsAreIgnored() {
        FxImpulses kicks = new FxImpulses(0.0f);
        kicks.add(0.0f, 1.0f);
        kicks.add(1.0f, 0.0f);
        kicks.add(1.0f, -1.0f);
        kicks.add(Float.NaN, 1.0f);
        kicks.add(1.0f, Float.POSITIVE_INFINITY);
        assertEquals(0, kicks.count());
        kicks.add(1.0f, 1.0f);
        kicks.step(Float.NaN);
        kicks.step(-1.0f);
        kicks.step(0.0f);
        assertEquals(1.0f, kicks.value(), EPSILON);
    }

    @Test
    void pastCapacityTheFaintestKickMakesRoom() {
        FxImpulses kicks = new FxImpulses(0.0f);
        kicks.add(0.01f, 1.0f);
        for (int index = 1; index < FxImpulses.CAPACITY; index++) {
            kicks.add(1.0f, 1.0f);
        }
        kicks.add(2.0f, 1.0f);
        assertEquals(FxImpulses.CAPACITY, kicks.count());
        assertEquals(FxImpulses.CAPACITY - 1 + 2.0f, kicks.value(), 1.0e-3f);
    }

    @Test
    void falloffIsFullAtTheSourceAndNothingAtTheRadius() {
        assertEquals(1.0f, FxImpulses.falloff(0.0f, 16.0f), EPSILON);
        assertEquals(0.25f, FxImpulses.falloff(8.0f, 16.0f), EPSILON);
        assertEquals(0.0f, FxImpulses.falloff(16.0f, 16.0f), EPSILON);
        assertEquals(0.0f, FxImpulses.falloff(100.0f, 16.0f), EPSILON);
        assertEquals(1.0f, FxImpulses.falloff(-3.0f, 16.0f), EPSILON);
    }

    @Test
    void falloffWithoutAUsableRadiusIsNothing() {
        assertEquals(0.0f, FxImpulses.falloff(0.0f, 0.0f), EPSILON);
        assertEquals(0.0f, FxImpulses.falloff(1.0f, -5.0f), EPSILON);
        assertEquals(0.0f, FxImpulses.falloff(1.0f, Float.NaN), EPSILON);
        assertEquals(0.0f, FxImpulses.falloff(Float.NaN, 16.0f), EPSILON);
    }

    @Test
    void rejectsAnAttackThatNeverFalls() {
        assertThrows(IllegalArgumentException.class, () -> new FxImpulses(1.0f));
        assertThrows(IllegalArgumentException.class, () -> new FxImpulses(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> new FxImpulses(Float.NaN));
    }

    @Test
    void cameraShakeDiesAwayAndStaysWithinItsLimits() {
        FxCameraShake shake = new FxCameraShake();
        shake.add(1.0f, 0.5f, 0.0f, 16.0f);
        float largest = 0.0f;
        for (int frame = 0; frame < 30; frame++) {
            shake.step(1.0f / 60.0f);
            largest = Math.max(largest, Math.abs(shake.yaw()));
            assertTrue(Math.abs(shake.yaw()) <= FxCameraShake.MAX_YAW + EPSILON);
            assertTrue(Math.abs(shake.pitch()) <= FxCameraShake.MAX_PITCH + EPSILON);
            assertTrue(Math.abs(shake.roll()) <= FxCameraShake.MAX_ROLL + EPSILON);
        }
        assertTrue(largest > 0.0f, "it did shake");
        shake.step(0.1f);
        assertEquals(0.0f, shake.trauma(), EPSILON);
        assertEquals(0.0f, shake.yaw(), EPSILON);
    }

    @Test
    void farAwayShakeIsNotFeltAndTraumaIsCapped() {
        FxCameraShake shake = new FxCameraShake();
        shake.add(1.0f, 1.0f, 40.0f, 16.0f);
        shake.step(0.01f);
        assertEquals(0.0f, shake.trauma(), EPSILON);
        for (int index = 0; index < 5; index++) {
            shake.add(1.0f, 1.0f, 0.0f, 16.0f);
        }
        assertEquals(1.0f, shake.trauma(), EPSILON);
        shake.clear();
        assertEquals(0.0f, shake.trauma(), EPSILON);
        assertEquals(0.0f, shake.roll(), EPSILON);
    }
}
