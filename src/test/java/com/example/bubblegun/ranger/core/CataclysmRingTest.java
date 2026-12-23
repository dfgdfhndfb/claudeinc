package com.example.bubblegun.ranger.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/** The Oceanic Cataclysm's ring of secondary blasts, which the server and the clients must place alike. */
class CataclysmRingTest {

    @Test
    void theSamePointGivesTheSameTurnOnEverySide() {
        double first = CataclysmRing.turn(12.5, 64.0, -3.25);
        assertEquals(first, CataclysmRing.turn(12.5, 64.0, -3.25), 0.0);
        assertTrue(first >= 0.0 && first < Math.PI * 2.0, "turn " + first);
    }

    @Test
    void nearbyImpactsTurnTheRingDifferently() {
        Set<Long> turns = new HashSet<>();
        for (int step = 0; step < 32; step++) {
            double turn = CataclysmRing.turn(100.0 + step * 0.37, 70.0, 40.0 - step * 0.11);
            assertTrue(Double.isFinite(turn) && turn >= 0.0 && turn < Math.PI * 2.0, "turn " + turn);
            turns.add(Math.round(turn * 100.0));
        }
        assertTrue(turns.size() >= 24, "turns repeat too often: " + turns.size());
    }

    @Test
    void blastsAreAThirdOfATurnApartAndOneAfterAnother() {
        double turn = 1.0;
        for (int index = 1; index < CataclysmRing.BLASTS; index++) {
            assertEquals(Math.PI * 2.0 / CataclysmRing.BLASTS,
                    CataclysmRing.angle(turn, index) - CataclysmRing.angle(turn, index - 1), 1.0e-9);
            assertTrue(CataclysmRing.blastDelayTicks(index) > CataclysmRing.blastDelayTicks(index - 1));
        }
        assertTrue(CataclysmRing.blastDelayTicks(0) > CataclysmRing.COLUMN_DELAY_TICKS);
        assertEquals(CataclysmRing.blastDelayTicks(0), CataclysmRing.blastDelayTicks(-4));
        assertEquals(CataclysmRing.blastDelayTicks(CataclysmRing.BLASTS - 1), CataclysmRing.blastDelayTicks(99));
    }
}
