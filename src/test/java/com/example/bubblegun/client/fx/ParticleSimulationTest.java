package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

/** Moving particles: bad time steps, gravity, drag, bouncing, following, losing what they follow, and dying. */
class ParticleSimulationTest {

    private static final float EPSILON = 1.0e-4f;
    private static final ParticleSimulation.Deaths IGNORE = (particle, x, y, z, scale, tint) -> { };

    private static ParticleSimulation.Deaths collect(List<float[]> deaths) {
        return (particle, x, y, z, scale, tint) -> deaths.add(new float[] {x, y, z});
    }

    @Test
    void stepsThatAreNotForwardDoNothing() {
        FxEffect.Particle falling = FxTestEffects.particle("\"lifetime\": 5, \"gravity\": 10");
        ParticlePool pool = new ParticlePool(4);
        ParticleSimulation simulation = new ParticleSimulation(4);
        pool.add(falling, 5.0f);
        for (float bad : new float[] {0.0f, -1.0f, Float.NaN, Float.POSITIVE_INFINITY}) {
            simulation.step(pool, bad, FxSources.NONE, FxCollider.NONE, IGNORE);
        }
        assertEquals(0.0f, pool.age[0], EPSILON);
        assertEquals(0.0f, pool.worldY(0), EPSILON);
    }

    @Test
    void aLongStepIsCut() {
        FxEffect.Particle particle = FxTestEffects.particle("\"lifetime\": 5");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        pool.add(particle, 5.0f);
        simulation.step(pool, 3.0f, FxSources.NONE, FxCollider.NONE, IGNORE);
        assertEquals(ParticleSimulation.MAX_STEP, pool.age[0], EPSILON);
    }

    @Test
    void gravityPullsDownAndDragSlows() {
        FxEffect.Particle falling = FxTestEffects.particle("\"lifetime\": 5, \"gravity\": 10, \"drag\": 1");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        int slot = pool.add(falling, 5.0f);
        pool.velocityX[slot] = 4.0f;
        simulation.step(pool, 0.1f, FxSources.NONE, FxCollider.NONE, IGNORE);
        float keep = 1.0f / 1.1f;
        assertEquals(4.0f * keep, pool.velocityX[0], EPSILON);
        assertEquals(-1.0f * keep, pool.velocityY[0], EPSILON);
        assertTrue(pool.worldY(0) < 0.0f);
    }

    @Test
    void speedOverLifeScalesMovement() {
        FxEffect.Particle parked = FxTestEffects.particle("\"lifetime\": 5, \"speed_over_life\": 0");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        int slot = pool.add(parked, 5.0f);
        pool.velocityX[slot] = 4.0f;
        simulation.step(pool, 0.1f, FxSources.NONE, FxCollider.NONE, IGNORE);
        assertEquals(0.0f, pool.worldX(0), EPSILON);
    }

    @Test
    void bouncesOffTheFloorLosingSpeed() {
        FxEffect.Particle ball = FxTestEffects.particle("\"lifetime\": 5, \"bounce\": 0.5, \"collide\": true");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        int slot = pool.add(ball, 5.0f);
        pool.y[slot] = 0.05f;
        pool.velocityY[slot] = -2.0f;
        pool.velocityX[slot] = 1.0f;
        FxCollider floor = (x, y, z) -> y < 0;
        simulation.step(pool, 0.1f, FxSources.NONE, floor, IGNORE);
        assertEquals(0.05f, pool.worldY(0), EPSILON);
        assertEquals(1.0f, pool.velocityY[0], EPSILON);
        assertEquals(ParticleSimulation.GROUND_FRICTION, pool.velocityX[0], EPSILON);
    }

    @Test
    void particlesThatDoNotCollidePassThroughBlocks() {
        FxEffect.Particle ghost = FxTestEffects.particle("\"lifetime\": 5");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        int slot = pool.add(ghost, 5.0f);
        pool.y[slot] = 0.05f;
        pool.velocityY[slot] = -2.0f;
        simulation.step(pool, 0.1f, FxSources.NONE, (x, y, z) -> true, IGNORE);
        assertTrue(pool.worldY(0) < 0.0f);
    }

    @Test
    void followersMoveWithTheirSource() {
        FxEffect.Particle follower = FxTestEffects.particle("\"lifetime\": 5, \"follow\": true");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        Object creature = new Object();
        float[] where = {10.0f, 64.0f, -3.0f};
        FxSources sources = (source, state) -> {
            state[FxSources.X] = where[0];
            state[FxSources.Y] = where[1];
            state[FxSources.Z] = where[2];
            state[FxSources.HEIGHT] = 2.0f;
            return source == creature;
        };
        int slot = pool.add(follower, 5.0f);
        pool.source[slot] = creature;
        pool.x[slot] = 0.5f;
        simulation.step(pool, 0.05f, sources, FxCollider.NONE, IGNORE);
        assertEquals(10.5f, pool.worldX(0), EPSILON);
        assertEquals(65.0f, pool.worldY(0), EPSILON, "anchored at the source's middle");
        where[0] = 20.0f;
        simulation.step(pool, 0.05f, sources, FxCollider.NONE, IGNORE);
        assertEquals(20.5f, pool.worldX(0), EPSILON);
    }

    @Test
    void aFollowerWhoseSourceIsGoneStaysPutAndFadesOut() {
        FxEffect.Particle follower = FxTestEffects.particle(
                "\"lifetime\": 30, \"follow\": true, \"orbit\": {\"radius\": 1, \"speed\": 90}");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        boolean[] alive = {true};
        Object creature = new Object();
        FxSources sources = (source, state) -> {
            state[FxSources.X] = 5.0f;
            state[FxSources.Y] = 0.0f;
            state[FxSources.Z] = 5.0f;
            state[FxSources.HEIGHT] = 0.0f;
            return alive[0];
        };
        int slot = pool.add(follower, 30.0f);
        pool.source[slot] = creature;
        simulation.step(pool, 0.1f, sources, FxCollider.NONE, IGNORE);
        float x = pool.worldX(0);
        float z = pool.worldZ(0);
        alive[0] = false;
        List<float[]> deaths = new ArrayList<>();
        simulation.step(pool, 0.1f, sources, FxCollider.NONE, collect(deaths));
        assertNull(pool.source(0));
        assertEquals(x, pool.worldX(0), EPSILON, "no longer circling");
        assertEquals(z, pool.worldZ(0), EPSILON);
        for (int frame = 0; frame < 10 && pool.size() > 0; frame++) {
            simulation.step(pool, 0.1f, sources, FxCollider.NONE, collect(deaths));
        }
        assertEquals(0, pool.size(), "gone within the fade");
        assertTrue(deaths.isEmpty(), "fading out is not dying: no pop");
    }

    @Test
    void particlesDieAtTheEndOfTheirLifeAndAreReportedWhere() {
        FxEffect.Particle shortLived = FxTestEffects.particle("\"lifetime\": 0.1");
        ParticlePool pool = new ParticlePool(4);
        ParticleSimulation simulation = new ParticleSimulation(4);
        for (int index = 0; index < 3; index++) {
            int slot = pool.add(shortLived, 0.1f);
            pool.x[slot] = index;
        }
        int longLived = pool.add(shortLived, 10.0f);
        pool.x[longLived] = 50.0f;
        List<float[]> deaths = new ArrayList<>();
        simulation.step(pool, 0.2f, FxSources.NONE, FxCollider.NONE, collect(deaths));
        assertEquals(1, pool.size());
        assertEquals(50.0f, pool.worldX(0), EPSILON);
        assertEquals(3, deaths.size());
    }

    @Test
    void deathsMaySpawnIntoTheSamePool() {
        FxEffect.Particle shortLived = FxTestEffects.particle("\"lifetime\": 0.1");
        FxEffect.Particle splash = FxTestEffects.particle("\"lifetime\": 1");
        ParticlePool pool = new ParticlePool(8);
        ParticleSimulation simulation = new ParticleSimulation(8);
        for (int index = 0; index < 4; index++) {
            pool.add(shortLived, 0.1f);
        }
        simulation.step(pool, 0.2f, FxSources.NONE, FxCollider.NONE, (particle, x, y, z, scale, tint) -> {
            pool.add(splash, 1.0f);
            pool.add(splash, 1.0f);
        });
        assertEquals(8, pool.size());
        for (int slot = 0; slot < pool.size(); slot++) {
            assertEquals(splash, pool.definition(slot));
        }
    }

    @Test
    void ribbonsRecordTrails() {
        FxEffect.Particle ribbon = FxTestEffects.particle(
                "\"type\": \"ribbon\", \"lifetime\": 5, \"ribbon\": {\"length\": 8}");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        int slot = pool.add(ribbon, 5.0f);
        pool.velocityX[slot] = 10.0f;
        for (int frame = 0; frame < 20; frame++) {
            simulation.step(pool, ParticleSimulation.TRAIL_INTERVAL, FxSources.NONE, FxCollider.NONE, IGNORE);
        }
        assertEquals(8, pool.trailLength(0));
        float[] newest = new float[3];
        float[] older = new float[3];
        pool.trailPoint(0, 0, newest, 0);
        pool.trailPoint(0, 7, older, 0);
        assertTrue(newest[0] > older[0]);
    }

    @Test
    void turbulenceStaysFiniteAndBounded() {
        FxEffect.Particle swirl = FxTestEffects.particle("\"lifetime\": 50, \"turbulence\": 4");
        ParticlePool pool = new ParticlePool(1);
        ParticleSimulation simulation = new ParticleSimulation(1);
        pool.add(swirl, 50.0f);
        for (int frame = 0; frame < 200; frame++) {
            simulation.step(pool, 0.05f, FxSources.NONE, FxCollider.NONE, IGNORE);
        }
        float speed = (float) Math.sqrt(pool.velocityX[0] * pool.velocityX[0]
                + pool.velocityY[0] * pool.velocityY[0] + pool.velocityZ[0] * pool.velocityZ[0]);
        assertTrue(Float.isFinite(speed));
        assertTrue(speed <= 4.0f * 0.05f * 200 * 1.8f);
    }
}
