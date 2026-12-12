package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

/** Playing effects: bursts, streams, delays, auras that stop, sources that vanish, and emitter shapes. */
class FxInstanceTest {

    private static final float EPSILON = 1.0e-4f;

    private static FxInstance play(String json, ParticlePool pool, float seconds, int frames) {
        FxInstance instance = new FxInstance(FxTestEffects.effect(json), 0.0f, 0.0f, 0.0f, null, false,
                FxParams.DEFAULT);
        FxRandom random = new FxRandom(7);
        for (int frame = 0; frame < frames; frame++) {
            instance.update(seconds, pool, random, FxSources.NONE, 1.0f);
        }
        return instance;
    }

    @Test
    void aBurstFiresOnceAfterItsDelay() {
        ParticlePool pool = new ParticlePool(100);
        String json = "{\"emitters\": [{\"count\": 12, \"delay\": 0.2, \"particle\": {\"lifetime\": 1}}]}";
        FxInstance instance = play(json, pool, 0.1f, 1);
        assertEquals(0, pool.size());
        assertFalse(instance.finished());
        FxRandom random = new FxRandom(3);
        for (int frame = 0; frame < 5; frame++) {
            instance.update(0.1f, pool, random, FxSources.NONE, 1.0f);
        }
        assertEquals(12, pool.size());
        assertTrue(instance.finished());
    }

    @Test
    void aStreamEmitsItsRateOverItsDuration() {
        ParticlePool pool = new ParticlePool(500);
        String json = "{\"emitters\": [{\"mode\": \"stream\", \"rate\": 40, \"duration\": 2, "
                + "\"particle\": {\"lifetime\": 10}}]}";
        FxInstance instance = play(json, pool, 1.0f / 60.0f, 300);
        assertEquals(80.0f, pool.size(), 1.0f);
        assertTrue(instance.finished());
    }

    @Test
    void aStreamWithoutADurationRunsOneSecondWhenPlayedOnce() {
        ParticlePool pool = new ParticlePool(500);
        String json = "{\"emitters\": [{\"mode\": \"stream\", \"rate\": 50, \"particle\": {\"lifetime\": 10}}]}";
        FxInstance instance = play(json, pool, 0.05f, 60);
        assertEquals(50.0f, pool.size(), 1.0f);
        assertTrue(instance.finished());
    }

    @Test
    void emitScaleThinsParticlesAndZeroStopsThem() {
        ParticlePool pool = new ParticlePool(1000);
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"count\": 400, \"particle\": {\"lifetime\": 1}}]}");
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT)
                .update(0.1f, pool, new FxRandom(1), FxSources.NONE, 0.25f);
        assertEquals(100, pool.size());
        pool.clear();
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT)
                .update(0.1f, pool, new FxRandom(1), FxSources.NONE, 0.0f);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT)
                .update(0.1f, pool, new FxRandom(1), FxSources.NONE, Float.NaN);
        assertEquals(0, pool.size());
    }

    @Test
    void aBurstLargerThanThePoolDoesNotLoopForever() {
        ParticlePool pool = new ParticlePool(10);
        play("{\"emitters\": [{\"count\": 100000, \"particle\": {\"lifetime\": 1}}]}", pool, 0.1f, 1);
        assertEquals(10, pool.size());
    }

    @Test
    void anAuraRunsUntilStoppedThenFinishesItsLoop() {
        FxEffect effect = FxTestEffects.effect("""
                {"emitters": [{"mode": "stream", "rate": 10, "particle": {"lifetime": 100}}],
                 "distortions": [{"shape": "sphere", "radius": 1, "duration": 1, "loop": true}]}
                """);
        ParticlePool pool = new ParticlePool(1000);
        FxRandom random = new FxRandom(5);
        FxInstance aura = new FxInstance(effect, 0, 0, 0, null, true, FxParams.DEFAULT);
        for (int frame = 0; frame < 100; frame++) {
            aura.update(0.1f, pool, random, FxSources.NONE, 1.0f);
        }
        assertFalse(aura.finished());
        assertEquals(100.0f, pool.size(), 1.0f);
        assertTrue(aura.distortionProgress(0) >= 0.0f, "still looping");
        aura.update(0.05f, pool, random, FxSources.NONE, 1.0f);
        aura.stop();
        int emitted = pool.size();
        aura.update(0.2f, pool, random, FxSources.NONE, 1.0f);
        assertEquals(emitted, pool.size(), "no particles after stopping");
        assertFalse(aura.finished(), "the distortion finishes its round");
        for (int frame = 0; frame < 10; frame++) {
            aura.update(0.1f, pool, random, FxSources.NONE, 1.0f);
        }
        assertTrue(aura.finished());
        assertEquals(-1.0f, aura.distortionProgress(0), EPSILON);
    }

    @Test
    void anAttachedEffectStopsWhenItsSourceIsGone() {
        FxEffect effect = FxTestEffects.effect(
                "{\"emitters\": [{\"mode\": \"stream\", \"rate\": 20, \"particle\": {\"lifetime\": 100, "
                        + "\"follow\": true}}]}");
        ParticlePool pool = new ParticlePool(1000);
        Object creature = new Object();
        boolean[] alive = {true};
        FxSources sources = (source, state) -> {
            state[FxSources.X] = 3.0f;
            state[FxSources.Y] = 70.0f;
            state[FxSources.Z] = -2.0f;
            state[FxSources.HALF_WIDTH] = 0.3f;
            state[FxSources.HEIGHT] = 1.8f;
            return alive[0];
        };
        FxInstance aura = new FxInstance(effect, 0, 0, 0, creature, true, FxParams.DEFAULT);
        FxRandom random = new FxRandom(9);
        aura.update(0.25f, pool, random, sources, 1.0f);
        assertEquals(3.0f, aura.x(), EPSILON);
        assertEquals(70.9f, aura.y(), EPSILON);
        assertTrue(pool.size() > 0);
        assertSame(creature, pool.source(0));
        alive[0] = false;
        int before = pool.size();
        aura.update(0.1f, pool, random, sources, 1.0f);
        assertTrue(aura.stopped());
        assertTrue(aura.finished());
        assertEquals(before, pool.size());
        assertEquals(3.0f, aura.x(), EPSILON, "keeps its last position");
    }

    @Test
    void ringParticlesAreBornOnTheRing() {
        ParticlePool pool = new ParticlePool(200);
        play("{\"emitters\": [{\"count\": 100, \"shape\": {\"type\": \"ring\", \"radius\": 2}, "
                + "\"particle\": {\"lifetime\": 1}}]}", pool, 0.1f, 1);
        for (int slot = 0; slot < pool.size(); slot++) {
            float x = pool.worldX(slot);
            float z = pool.worldZ(slot);
            assertEquals(2.0f, (float) Math.sqrt(x * x + z * z), EPSILON);
            assertEquals(0.0f, pool.worldY(slot), EPSILON);
        }
    }

    @Test
    void sphereParticlesStayInsideAndFlyOutward() {
        ParticlePool pool = new ParticlePool(200);
        play("{\"emitters\": [{\"count\": 100, \"shape\": {\"type\": \"sphere\", \"radius\": 1.5}, "
                + "\"particle\": {\"lifetime\": 1, \"speed\": 2}}]}", pool, 0.1f, 1);
        for (int slot = 0; slot < pool.size(); slot++) {
            float x = pool.worldX(slot);
            float y = pool.worldY(slot);
            float z = pool.worldZ(slot);
            assertTrue(x * x + y * y + z * z <= 1.5f * 1.5f + EPSILON);
            float speed = (float) Math.sqrt(pool.velocityX[slot] * pool.velocityX[slot]
                    + pool.velocityY[slot] * pool.velocityY[slot] + pool.velocityZ[slot] * pool.velocityZ[slot]);
            assertEquals(2.0f, speed, EPSILON);
            assertTrue(x * pool.velocityX[slot] + y * pool.velocityY[slot] + z * pool.velocityZ[slot] >= -EPSILON);
        }
    }

    @Test
    void coneParticlesStayWithinTheirAngle() {
        ParticlePool pool = new ParticlePool(300);
        play("{\"emitters\": [{\"count\": 200, \"shape\": {\"type\": \"cone\", \"angle\": 20, \"axis\": [1, 0, 0]},"
                + " \"particle\": {\"lifetime\": 1, \"speed\": 1}}]}", pool, 0.1f, 1);
        float limit = (float) Math.cos(Math.toRadians(20.0)) - EPSILON;
        for (int slot = 0; slot < pool.size(); slot++) {
            assertTrue(pool.velocityX[slot] >= limit, "within 20 degrees of +x");
        }
    }

    @Test
    void entityParticlesAreBornOnTheBox() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"count\": 100, \"shape\": \"entity\", "
                + "\"particle\": {\"lifetime\": 1}}]}");
        Object creature = new Object();
        FxSources sources = (source, state) -> {
            state[FxSources.HALF_WIDTH] = 0.5f;
            state[FxSources.HEIGHT] = 2.0f;
            state[FxSources.X] = 0.0f;
            state[FxSources.Y] = 0.0f;
            state[FxSources.Z] = 0.0f;
            return true;
        };
        ParticlePool pool = new ParticlePool(200);
        new FxInstance(effect, 0, 0, 0, creature, false, FxParams.DEFAULT)
                .update(0.1f, pool, new FxRandom(2), sources, 1.0f);
        for (int slot = 0; slot < pool.size(); slot++) {
            float x = Math.abs(pool.worldX(slot));
            float y = pool.worldY(slot);
            float z = Math.abs(pool.worldZ(slot));
            assertTrue(x <= 0.5f + EPSILON && z <= 0.5f + EPSILON && y >= -EPSILON && y <= 2.0f + EPSILON);
            boolean onFace = Math.abs(x - 0.5f) < EPSILON || Math.abs(z - 0.5f) < EPSILON
                    || Math.abs(y) < EPSILON || Math.abs(y - 2.0f) < EPSILON;
            assertTrue(onFace, "on the surface");
        }
    }

    @Test
    void orbitingBurstsSpreadEvenlyAroundTheCircle() {
        ParticlePool pool = new ParticlePool(10);
        play("{\"emitters\": [{\"count\": 4, \"particle\": {\"lifetime\": 1, \"orbit\": {\"radius\": 2}}}]}",
                pool, 0.1f, 1);
        float[] angles = new float[pool.size()];
        for (int slot = 0; slot < pool.size(); slot++) {
            angles[slot] = (float) Math.toDegrees(Math.atan2(pool.worldZ(slot), pool.worldX(slot)));
        }
        Arrays.sort(angles);
        for (int index = 0; index < angles.length; index++) {
            float next = index + 1 < angles.length ? angles[index + 1] : angles[0] + 360.0f;
            float gap = next - angles[index];
            assertTrue(gap > 50.0f && gap < 130.0f, "a quarter turn apart, give or take the jitter: " + gap);
        }
    }

    @Test
    void scaleGrowsSpeedsAndPositions() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"count\": 10, \"shape\": {\"type\": \"ring\", "
                + "\"radius\": 1}, \"particle\": {\"lifetime\": 1, \"speed\": 1}}]}");
        ParticlePool pool = new ParticlePool(20);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT.withScale(3.0f).withTint(0xFF00FF00))
                .update(0.1f, pool, new FxRandom(4), FxSources.NONE, 1.0f);
        float x = pool.worldX(0);
        float z = pool.worldZ(0);
        assertEquals(3.0f, (float) Math.sqrt(x * x + z * z), EPSILON);
        assertEquals(3.0f, pool.scale[0], EPSILON);
        assertEquals(0xFF00FF00, pool.tint[0]);
    }

    @Test
    void timedPartsReportTheirProgressOnce() {
        FxInstance instance = play("{\"distortions\": [{\"shape\": \"ring_wave\", \"radius\": 1, \"duration\": 1}],"
                + " \"flash\": {\"size\": 1, \"duration\": 0.5}}", new ParticlePool(1), 0.25f, 1);
        assertEquals(0.25f, instance.distortionProgress(0), EPSILON);
        assertEquals(0.5f, instance.flashProgress(), EPSILON);
        instance.update(0.25f, new ParticlePool(1), new FxRandom(1), FxSources.NONE, 1.0f);
        assertEquals(-1.0f, instance.flashProgress(), EPSILON);
        assertFalse(instance.finished());
        instance.update(0.25f, new ParticlePool(1), new FxRandom(1), FxSources.NONE, 1.0f);
        instance.update(0.25f, new ParticlePool(1), new FxRandom(1), FxSources.NONE, 1.0f);
        assertTrue(instance.finished());
    }

    @Test
    void aimedParticlesSetOffAlongTheAimAndOutwardWithoutOne() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"count\": 6, \"shape\": {\"type\": \"sphere\", "
                + "\"radius\": 1, \"surface\": true}, \"particle\": {\"lifetime\": 1, \"speed\": 2, "
                + "\"direction\": \"aim\"}}]}");
        assertEquals(FxEffect.Direction.AIM, effect.emitters().get(0).particle().motion().direction());
        ParticlePool aimed = new ParticlePool(10);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT.withDirection(0.0f, 0.0f, -3.0f))
                .update(0.01f, aimed, new FxRandom(5), FxSources.NONE, 1.0f);
        assertEquals(6, aimed.size());
        for (int slot = 0; slot < aimed.size(); slot++) {
            assertEquals(0.0f, aimed.velocityX[slot], EPSILON);
            assertEquals(0.0f, aimed.velocityY[slot], EPSILON);
            assertEquals(-2.0f, aimed.velocityZ[slot], EPSILON);
        }
        ParticlePool unaimed = new ParticlePool(10);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT)
                .update(0.01f, unaimed, new FxRandom(5), FxSources.NONE, 1.0f);
        for (int slot = 0; slot < unaimed.size(); slot++) {
            // Outward from the sphere's centre: along the particle's own offset.
            float x = unaimed.x[slot];
            float y = unaimed.y[slot];
            float z = unaimed.z[slot];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            assertEquals(2.0f * z / length, unaimed.velocityZ[slot], 1.0e-3f);
        }
    }
}
