package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Playing parameters: checks, directions, density, live changes and shells. */
class FxParamsTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void rejectsValuesThatMakeNoSense() {
        assertThrows(IllegalArgumentException.class, () -> FxParams.DEFAULT.withScale(0.0f));
        assertThrows(IllegalArgumentException.class, () -> FxParams.DEFAULT.withStrength(-1.0f));
        assertThrows(IllegalArgumentException.class, () -> FxParams.DEFAULT.withDensity(Float.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new FxParams(1.0f, -1, 1.0f, 1.0f, Float.POSITIVE_INFINITY, 0.0f, 0.0f));
    }

    @Test
    void directionsAreNormalisedAndZeroMeansNone() {
        FxParams aimed = FxParams.DEFAULT.withDirection(0.0f, 3.0f, 4.0f);
        assertTrue(aimed.hasDirection());
        assertEquals(0.6f, aimed.directionY(), EPSILON);
        assertEquals(0.8f, aimed.directionZ(), EPSILON);
        assertFalse(FxParams.DEFAULT.withDirection(0.0f, 0.0f, 0.0f).hasDirection());
        assertFalse(FxParams.DEFAULT.withDirection(Float.NaN, 1.0f, 0.0f).hasDirection());
    }

    @Test
    void densityThinsEmission() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"count\": 100, \"particle\": {\"lifetime\": 1}}]}");
        ParticlePool pool = new ParticlePool(200);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT.withDensity(0.5f))
                .update(0.1f, pool, new FxRandom(3), FxSources.NONE, 1.0f);
        assertEquals(50, pool.size());
    }

    @Test
    void paramsCanChangeWhileAnAuraRuns() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"mode\": \"stream\", \"rate\": 100, "
                + "\"particle\": {\"lifetime\": 50}}]}");
        ParticlePool pool = new ParticlePool(1000);
        FxInstance aura = new FxInstance(effect, 0, 0, 0, null, true, FxParams.DEFAULT.withDensity(0.0f));
        FxRandom random = new FxRandom(1);
        aura.update(0.2f, pool, random, FxSources.NONE, 1.0f);
        assertEquals(0, pool.size());
        aura.setParams(FxParams.DEFAULT.withScale(2.0f));
        aura.update(0.2f, pool, random, FxSources.NONE, 1.0f);
        assertEquals(20.0f, pool.size(), 1.0f);
        assertEquals(2.0f, pool.scale(0), EPSILON);
    }

    @Test
    void particlesKeepTheDirectionTheyWereAimedAlong() {
        FxEffect effect = FxTestEffects.effect("{\"emitters\": [{\"particle\": {\"type\": \"shell\", "
                + "\"lifetime\": 0.3, \"size\": 2.4}}]}");
        assertEquals(FxEffect.Kind.SHELL, effect.emitters().get(0).particle().kind());
        assertEquals(FxEffect.Material.IRIDESCENT, effect.emitters().get(0).particle().look().material());
        ParticlePool pool = new ParticlePool(4);
        new FxInstance(effect, 0, 0, 0, null, false, FxParams.DEFAULT.withDirection(1.0f, 0.0f, 0.0f))
                .update(0.05f, pool, new FxRandom(2), FxSources.NONE, 1.0f);
        float[] direction = new float[3];
        pool.direction(0, direction);
        assertEquals(1.0f, direction[0], EPSILON);
        pool.add(effect.emitters().get(0).particle(), 1.0f);
        pool.direction(1, direction);
        assertEquals(0.0f, direction[0], EPSILON, "a reused slot is not aimed");
    }

    @Test
    void anchorsNeedABone() {
        assertThrows(IllegalArgumentException.class, () -> new FxAnchor(new Object(), ""));
        Object owner = new Object();
        assertEquals(new FxAnchor(owner, "shield_anchor"), new FxAnchor(owner, "shield_anchor"));
    }
}
