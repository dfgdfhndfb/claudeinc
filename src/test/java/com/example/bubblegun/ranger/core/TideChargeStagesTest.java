package com.example.bubblegun.ranger.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.TideChargeStages.Arrow;
import com.example.bubblegun.ranger.core.TideChargeStages.Stage;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

/** The Divine Tidebreaker's five draw stages and the arrows they loose. */
class TideChargeStagesTest {

    @Test
    void fiveStagesOfAFifthEach() {
        assertSame(Stage.CONDENSATION, TideChargeStages.stageOf(0.0f));
        assertSame(Stage.CONDENSATION, TideChargeStages.stageOf(0.19f));
        assertSame(Stage.BUBBLE_FORMATION, TideChargeStages.stageOf(0.2f));
        assertSame(Stage.TIDAL_COMPRESSION, TideChargeStages.stageOf(0.4f));
        assertSame(Stage.TIDAL_COMPRESSION, TideChargeStages.stageOf(0.59f));
        assertSame(Stage.ABYSSAL_PRESSURE, TideChargeStages.stageOf(0.6f));
        assertSame(Stage.DIVINE_AWAKENING, TideChargeStages.stageOf(0.8f));
        assertSame(Stage.DIVINE_AWAKENING, TideChargeStages.stageOf(1.0f));
        assertSame(Stage.DIVINE_AWAKENING, TideChargeStages.stageOf(7.0f));
        assertSame(Stage.CONDENSATION, TideChargeStages.stageOf(Float.NaN));
        assertEquals(0.6f, Stage.ABYSSAL_PRESSURE.from(), 1.0e-6f);
        assertEquals("tidal_compression", Stage.TIDAL_COMPRESSION.id());
        assertNull(Stage.byIndex(5));
        assertEquals(0, TideChargeStages.stageIndex(0.9f, 0), "a weapon without stages stays at the first");
        assertEquals(2, TideChargeStages.stageIndex(0.75f, 3));
    }

    @Test
    void aDrawOfStepsReachesEveryStageAtItsBoundary() {
        // 32 charge ticks at draw speed 1: stage boundaries fall at ticks 7, 13, 20 and 26.
        int[] firstTick = new int[TideChargeStages.STAGES];
        Arrays.fill(firstTick, -1);
        for (int tick = 0; tick <= 32; tick++) {
            int stage = TideChargeStages.stageIndex(tick / 32.0f, TideChargeStages.STAGES);
            if (firstTick[stage] < 0) {
                firstTick[stage] = tick;
            }
        }
        assertEquals(0, firstTick[0]);
        assertEquals(7, firstTick[1]);
        assertEquals(13, firstTick[2]);
        assertEquals(20, firstTick[3]);
        assertEquals(26, firstTick[4]);
    }

    @Test
    void progressWithinAStage() {
        assertEquals(0.0f, TideChargeStages.progressInStage(0.4f), 1.0e-3f);
        assertEquals(0.5f, TideChargeStages.progressInStage(0.5f), 1.0e-3f);
        assertEquals(1.0f, TideChargeStages.progressInStage(1.0f), 1.0e-6f);
        assertEquals(0.0f, TideChargeStages.progressInStage(Float.NaN), 1.0e-6f);
    }

    @Test
    void arrowsByTheDrawAtRelease() {
        assertSame(Arrow.TIDE_ARROW, TideChargeStages.arrowOf(0.15f));
        assertSame(Arrow.TIDE_ARROW, TideChargeStages.arrowOf(0.39f));
        assertSame(Arrow.PRISMATIC_TIDE, TideChargeStages.arrowOf(0.4f));
        assertSame(Arrow.PRISMATIC_TIDE, TideChargeStages.arrowOf(TideChargeStages.SPILL_POWER),
                "a spilled charge looses a prismatic arrow");
        assertSame(Arrow.ABYSSAL_PIERCE, TideChargeStages.arrowOf(0.8f));
        assertSame(Arrow.ABYSSAL_PIERCE, TideChargeStages.arrowOf(0.99f));
        assertSame(Arrow.TIDEBREAKER_SPEAR, TideChargeStages.arrowOf(1.0f));
        assertSame(Arrow.TIDE_ARROW, TideChargeStages.arrowOf(Float.NaN));
        for (Arrow arrow : Arrow.values()) {
            assertSame(arrow, Arrow.byVisual(arrow.visual()));
        }
        assertNull(Arrow.byVisual(ProjectileVisual.BUBBLE));
    }

    @Test
    void holdingFullTooLongSpillsBack() {
        assertFalse(TideChargeStages.spilled(TideChargeStages.OVERHOLD_TICKS));
        assertTrue(TideChargeStages.spilled(TideChargeStages.OVERHOLD_TICKS + 1));
        assertSame(Stage.ABYSSAL_PRESSURE, TideChargeStages.stageOf(TideChargeStages.SPILL_POWER));
    }
}
