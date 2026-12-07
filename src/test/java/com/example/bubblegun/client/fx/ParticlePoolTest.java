package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

/** The particle pool: filling, overflowing onto the oldest, reusing slots and keeping trails with their particle. */
class ParticlePoolTest {

    private static final float EPSILON = 1.0e-5f;
    private static final FxEffect.Particle SPARK = FxTestEffects.particle("\"lifetime\": 1");
    private static final FxEffect.Particle RIBBON = FxTestEffects.particle(
            "\"type\": \"ribbon\", \"lifetime\": 1, \"ribbon\": {\"length\": 4}");

    @Test
    void fillsUpToItsCapacity() {
        ParticlePool pool = new ParticlePool(3);
        for (int index = 0; index < 3; index++) {
            assertEquals(index, pool.add(SPARK, 1.0f));
        }
        assertEquals(3, pool.size());
    }

    @Test
    void whenFullTheOldestParticleMakesRoom() {
        ParticlePool pool = new ParticlePool(3);
        for (int index = 0; index < 3; index++) {
            int slot = pool.add(SPARK, 1.0f);
            pool.x[slot] = index;
        }
        int slot = pool.add(SPARK, 1.0f);
        pool.x[slot] = 99.0f;
        assertEquals(3, pool.size());
        long oldest = Long.MAX_VALUE;
        float[] seen = new float[3];
        for (int index = 0; index < pool.size(); index++) {
            oldest = Math.min(oldest, pool.serial(index));
            seen[index] = pool.x[index];
        }
        assertEquals(1L, oldest, "the first particle (serial 0) was the one replaced");
        Arrays.sort(seen);
        assertEquals(1.0f, seen[0], EPSILON);
        assertEquals(2.0f, seen[1], EPSILON);
        assertEquals(99.0f, seen[2], EPSILON);
    }

    @Test
    void overflowingManyTimesKeepsTheNewest() {
        ParticlePool pool = new ParticlePool(4);
        for (int index = 0; index < 100; index++) {
            pool.add(SPARK, 1.0f);
        }
        assertEquals(4, pool.size());
        for (int slot = 0; slot < pool.size(); slot++) {
            assertTrue(pool.serial(slot) >= 96, "only the last four remain");
        }
    }

    @Test
    void removingMovesTheLastParticleIntoTheGap() {
        ParticlePool pool = new ParticlePool(4);
        Object target = new Object();
        for (int index = 0; index < 3; index++) {
            int slot = pool.add(SPARK, 1.0f);
            pool.y[slot] = index * 10.0f;
        }
        pool.source[2] = target;
        pool.remove(0);
        assertEquals(2, pool.size());
        assertEquals(20.0f, pool.y[0], EPSILON);
        assertSame(target, pool.source(0));
        assertEquals(10.0f, pool.y[1], EPSILON);
        assertNull(pool.source[2], "the freed slot lets go of its source");
    }

    @Test
    void aReusedSlotStartsClean() {
        ParticlePool pool = new ParticlePool(2);
        int slot = pool.add(SPARK, 1.0f);
        pool.velocityX[slot] = 5.0f;
        pool.age[slot] = 0.7f;
        pool.source[slot] = new Object();
        pool.scale[slot] = 3.0f;
        pool.remove(slot);
        int again = pool.add(SPARK, 2.0f);
        assertEquals(slot, again);
        assertEquals(0.0f, pool.velocityX[again], EPSILON);
        assertEquals(0.0f, pool.age[again], EPSILON);
        assertEquals(2.0f, pool.life[again], EPSILON);
        assertEquals(1.0f, pool.scale[again], EPSILON);
        assertNull(pool.source(again));
        assertEquals(0.0f, pool.progress(again), EPSILON);
    }

    @Test
    void trailsMoveWithTheirParticleAndKeepTheirLength() {
        ParticlePool pool = new ParticlePool(3);
        pool.add(SPARK, 1.0f);
        int ribbon = pool.add(RIBBON, 1.0f);
        for (int point = 0; point < 10; point++) {
            pool.pushTrail(ribbon, point, 0.0f, 0.0f);
        }
        assertEquals(4, pool.trailLength(ribbon), "capped at the ribbon's length");
        pool.remove(0);
        float[] out = new float[3];
        pool.trailPoint(0, 0, out, 0);
        assertEquals(9.0f, out[0], EPSILON, "newest first");
        pool.trailPoint(0, 3, out, 0);
        assertEquals(6.0f, out[0], EPSILON);
        assertThrows(IndexOutOfBoundsException.class, () -> pool.trailPoint(0, 4, out, 0));
    }

    @Test
    void removeFollowingDropsOnlyThatSourcesParticles() {
        ParticlePool pool = new ParticlePool(8);
        Object aura = new Object();
        for (int index = 0; index < 6; index++) {
            int slot = pool.add(SPARK, 1.0f);
            pool.source[slot] = index % 2 == 0 ? aura : null;
        }
        pool.removeFollowing(aura);
        assertEquals(3, pool.size());
        for (int slot = 0; slot < pool.size(); slot++) {
            assertNull(pool.source(slot));
        }
    }

    @Test
    void clearEmptiesIt() {
        ParticlePool pool = new ParticlePool(2);
        pool.add(SPARK, 1.0f);
        pool.clear();
        assertEquals(0, pool.size());
        assertThrows(IndexOutOfBoundsException.class, () -> pool.definition(0));
    }

    @Test
    void rejectsWhatItCannotHold() {
        assertThrows(IllegalArgumentException.class, () -> new ParticlePool(0));
        ParticlePool pool = new ParticlePool(1);
        assertThrows(IllegalArgumentException.class, () -> pool.add(SPARK, 0.0f));
        assertThrows(IllegalArgumentException.class, () -> pool.add(SPARK, Float.NaN));
        assertThrows(IndexOutOfBoundsException.class, () -> pool.remove(0));
    }
}
