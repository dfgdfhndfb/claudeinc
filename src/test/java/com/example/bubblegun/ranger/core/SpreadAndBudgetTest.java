package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link SpreadModel} and {@link SplitBudget}. */
class SpreadAndBudgetTest {

    @Test
    void aimingAccuracyMovementAndAirChangeTheCone() {
        RangerWeaponSpec rifle = RangerSpecs.get("bubble_carbine");
        float hip = SpreadModel.coneRadius(rifle, false, false, false, 0.0f, 1.0f);
        assertEquals(rifle.spread(), hip, 1.0e-6f);
        assertEquals(rifle.spread() * rifle.aimSpreadFactor(),
                SpreadModel.coneRadius(rifle, true, false, false, 0.0f, 1.0f), 1.0e-6f);
        assertEquals(hip / 2.0f, SpreadModel.coneRadius(rifle, false, false, false, 0.0f, 2.0f), 1.0e-6f);
        assertTrue(SpreadModel.coneRadius(rifle, false, true, true, 0.0f, 1.0f) > hip);
        assertEquals(hip + rifle.bloomMax(), SpreadModel.coneRadius(rifle, false, false, false, 1000.0f, 1.0f),
                1.0e-5f);
    }

    @Test
    void brokenInputsAreSafe() {
        RangerWeaponSpec rifle = RangerSpecs.get("bubble_carbine");
        float hip = SpreadModel.coneRadius(rifle, false, false, false, 0.0f, 1.0f);
        assertEquals(hip, SpreadModel.coneRadius(rifle, false, false, false, Float.NaN, Float.NaN), 1.0e-6f);
        assertEquals(hip, SpreadModel.coneRadius(rifle, false, false, false, -3.0f, 0.0f), 1.0e-6f);
        assertTrue(SpreadModel.coneRadius(rifle, false, true, true, 0.0f, 1.0e-9f) <= SpreadModel.MAX_SPREAD);
        float[] none = SpreadModel.sample(Float.NaN, new SplittableRandom(1));
        assertEquals(0.0f, none[0], 0.0f);
        assertEquals(0.0f, none[1], 0.0f);
        assertEquals(0.0f, SpreadModel.sample(0.0f, new SplittableRandom(1))[0], 0.0f);
        assertEquals(0.0f, SpreadModel.sample(-2.0f, new SplittableRandom(1))[1], 0.0f);
    }

    @Test
    void samplesStayInsideTheCone() {
        SplittableRandom random = new SplittableRandom(42);
        for (int i = 0; i < 2000; i++) {
            float[] offset = SpreadModel.sample(3.0f, random);
            assertTrue(Math.hypot(offset[0], offset[1]) <= 3.0f + 1.0e-4f);
        }
        float[] capped = SpreadModel.sample(1000.0f, random);
        assertTrue(Math.hypot(capped[0], capped[1]) <= SpreadModel.MAX_SPREAD + 1.0e-4f);
    }

    @Test
    void fanOffsetsAreEvenAndCentred() {
        assertEquals(0.0f, SpreadModel.fanOffset(0, 1, 30.0f), 0.0f);
        assertEquals(0.0f, SpreadModel.fanOffset(0, 0, 30.0f), 0.0f);
        assertEquals(-15.0f, SpreadModel.fanOffset(0, 5, 30.0f), 1.0e-6f);
        assertEquals(0.0f, SpreadModel.fanOffset(2, 5, 30.0f), 1.0e-6f);
        assertEquals(15.0f, SpreadModel.fanOffset(4, 5, 30.0f), 1.0e-6f);
        assertEquals(15.0f, SpreadModel.fanOffset(99, 5, 30.0f), 1.0e-6f);
        assertEquals(-15.0f, SpreadModel.fanOffset(-3, 5, 30.0f), 1.0e-6f);
        assertEquals(0.0f, SpreadModel.fanOffset(1, 3, Float.NaN), 0.0f);
    }

    @Test
    void budgetGrantsWithinGenerationsAndTotal() {
        SplitBudget budget = new SplitBudget(1, 5);
        assertEquals(3, budget.grant(1, 3));
        assertEquals(0, budget.grant(2, 3), "too deep");
        assertEquals(0, budget.grant(0, 3), "generation 0 is the shot itself");
        assertEquals(2, budget.grant(1, 3), "only two left");
        assertEquals(0, budget.grant(1, 1));
        assertEquals(0, budget.remaining());
    }

    @Test
    void budgetRespectsTheGlobalLimits() {
        SplitBudget huge = new SplitBudget(99, Integer.MAX_VALUE);
        assertEquals(RangerLimits.MAX_SPLIT_GENERATIONS, huge.maxGeneration());
        assertEquals(RangerLimits.MAX_EXTRA_PROJECTILES, huge.remaining());
        SplitBudget negative = new SplitBudget(-4, -10);
        assertEquals(0, negative.remaining());
        assertEquals(0, negative.grant(1, 5));
        assertEquals(0, SplitBudget.none().grantExtra(3));
        SplitBudget extras = new SplitBudget(0, 4);
        assertEquals(0, extras.grant(1, 2), "no split generations");
        assertEquals(3, extras.grantExtra(3));
        assertEquals(1, extras.grantExtra(3));
        assertEquals(0, extras.grantExtra(-1));
    }
}
