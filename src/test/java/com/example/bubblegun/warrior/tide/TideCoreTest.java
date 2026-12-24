package com.example.bubblegun.warrior.tide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import org.junit.jupiter.api.Test;

/** The Tidal Breaker's pure rules: Ocean Pressure and the variants, sizes and timings of its moves. */
class TideCoreTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void pressureBuildsUpToItsLimitAndDrainsOutOfCombat() {
        OceanPressure pressure = OceanPressure.NONE;
        for (int hit = 0; hit < 8; hit++) {
            pressure = pressure.gain(100L + hit, 1);
        }
        assertEquals(OceanPressure.MAX_STACKS, pressure.at(107L));
        assertTrue(pressure.full(107L));
        long last = pressure.lastGain();
        assertEquals(5, pressure.at(last + OceanPressure.DECAY_DELAY_TICKS));
        assertEquals(4, pressure.at(last + OceanPressure.DECAY_DELAY_TICKS + 1));
        assertEquals(4, pressure.at(last + OceanPressure.DECAY_DELAY_TICKS + OceanPressure.DECAY_STEP_TICKS));
        assertEquals(3, pressure.at(last + OceanPressure.DECAY_DELAY_TICKS + OceanPressure.DECAY_STEP_TICKS + 1));
        assertEquals(0, pressure.at(Long.MAX_VALUE));
        assertTrue(pressure.empty(last + 100_000L));
        assertEquals(1.0f, pressure.share(last), 1.0e-6f);
    }

    @Test
    void spendingTakesWhatThereIsAndDrainsFromThen() {
        OceanPressure pressure = new OceanPressure(4, 0L);
        OceanPressure spent = pressure.spend(50L, 3);
        assertEquals(1, spent.at(50L));
        assertEquals(1, spent.at(50L + OceanPressure.DECAY_DELAY_TICKS));
        assertEquals(0, pressure.spend(10L, 99).at(10L));
        assertEquals(4, pressure.spend(10L, -2).at(10L), "a negative amount spends nothing");
        assertEquals(4, pressure.gain(10L, -2).at(10L), "a negative amount gains nothing");
        assertEquals(OceanPressure.MAX_STACKS, new OceanPressure(99, 0L).stacks());
        assertEquals(0, new OceanPressure(-3, 0L).stacks());
    }

    @Test
    void movesTakeTheirVariantsFromThePressure() {
        assertFalse(TideRules.landingWave(2.9, 5));
        assertFalse(TideRules.landingWave(10.0, 0));
        assertTrue(TideRules.landingWave(3.0, 1));
        assertEquals(0, TideRules.chargeBand(0.1f));
        assertEquals(0, TideRules.chargeBand(Float.NaN));
        assertEquals(1, TideRules.chargeBand(0.2f));
        assertEquals(2, TideRules.chargeBand(0.6f));
        assertEquals(3, TideRules.chargeBand(1.0f));
        assertEquals(0, TideRules.breakerVariant(2));
        assertEquals(1, TideRules.breakerVariant(3));
        assertEquals(2, TideRules.breakerVariant(4));
        assertEquals(3, TideRules.breakerVariant(5));
        assertEquals(3, TideRules.breakerVariant(99));
        assertTrue(TideRules.oceanBreaker(1.0f, 3));
        assertFalse(TideRules.oceanBreaker(0.99f, 5), "only a full charge");
        assertFalse(TideRules.oceanBreaker(1.0f, 2), "only with enough pressure");
        assertEquals(TideRules.BREAKER_LENGTH, TideRules.breakerLength(1), EPSILON);
        assertEquals(TideRules.BREAKER_LENGTH + 2 * TideRules.BREAKER_LENGTH_STEP, TideRules.breakerLength(7),
                EPSILON);
        assertEquals(TideRules.TIDAL_RADIUS, TideRules.tidalRadius(-1), EPSILON);
        assertEquals(TideRules.TIDAL_RADIUS + 5 * TideRules.TIDAL_RADIUS_STEP, TideRules.tidalRadius(50), EPSILON);
    }

    @Test
    void theWorldTidebreakerUnfoldsInOrder() {
        int previous = 0;
        for (int index = 0; index < TideRules.WORLD_BLASTS; index++) {
            int at = TideRules.worldBlastDelay(index);
            assertTrue(at > previous, "blast " + index + " after the one before");
            previous = at;
            Point blast = TideRules.worldBlast(77L, index, TideRules.WORLD_BLASTS);
            double distance = blast.length();
            assertTrue(distance >= TideRules.WORLD_BLAST_NEAR - EPSILON
                    && distance <= TideRules.WORLD_BLAST_FAR + EPSILON, "blast " + index + " inside the arena");
            assertTrue(distance < TideRules.WORLD_RADIUS, "within the ring wave");
        }
        double first = TideRules.worldBlast(77L, 0, TideRules.WORLD_BLASTS).length();
        double last = TideRules.worldBlast(77L, TideRules.WORLD_BLASTS - 1, TideRules.WORLD_BLASTS).length();
        assertTrue(last > first, "the chain races outwards");
        assertEquals(TideRules.WORLD_BLAST_NEAR, TideRules.worldBlast(1L, 0, 0).length(), EPSILON);
        assertTrue(TideRules.worldLength() > TideRules.WORLD_RAISE_TICKS + TideRules.worldColumnDelay(0));
        assertEquals(TideRules.WORLD_COOLDOWN_TICKS, TideRules.worldCooldown(1, 0.8f));
        assertEquals(Math.round(TideRules.WORLD_COOLDOWN_TICKS * 0.8f), TideRules.worldCooldown(2, 0.8f));
        assertTrue(TideRules.tidalJetDelay(1) > TideRules.tidalJetDelay(0));
    }

    @Test
    void oceanGodLayersAndBossControlAreBounded() {
        assertEquals(0, TideRules.oceanLayers(0));
        assertEquals(1, TideRules.oceanLayers(3));
        assertEquals(TideRules.MAX_OCEAN_LAYERS, TideRules.oceanLayers(5));
        assertEquals(60, TideRules.controlTicks(60, false));
        assertEquals(30, TideRules.controlTicks(60, true));
        assertEquals(0, TideRules.controlTicks(-5, false));
        assertEquals(2, TideRules.controlLevel(2, false));
        assertEquals(0, TideRules.controlLevel(2, true));
    }

    @Test
    void stagesRoundTrip() {
        for (TideStage stage : TideStage.values()) {
            assertSame(stage, TideStage.byIndex(stage.ordinal()));
        }
        assertNull(TideStage.byIndex(-1));
        assertNull(TideStage.byIndex(TideStage.values().length));
    }
}
