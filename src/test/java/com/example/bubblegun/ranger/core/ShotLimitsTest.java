package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What one shot may come to: projectiles over its whole life, critters, and critters per second. */
class ShotLimitsTest {

    private static ShotPlan plan(RangerWeaponSpec spec, RangerFireMode mode, AmmoKind ammo, boolean charged) {
        return ShotPlan.plan(new ShotPlan.Request(spec, mode, ammo, 1.0f, charged, 1, 0, RangerStats.DEFAULT,
                false, false, false, 0.0f), new SplittableRandom(9));
    }

    @Test
    void aRecursiveFanStaysAtSevenProjectiles() {
        RangerWeaponSpec tri = RangerSpecs.get("tri_bubble_rifle");
        ShotPlan fan = plan(tri, RangerFireMode.SPREAD, AmmoKind.RECURSIVE_BUBBLE_AMMO, false);
        assertEquals(5, fan.projectiles().size());
        SplitBudget budget = fan.newBudget();
        assertEquals(7, fan.lifetimeCap());
        assertEquals(2, budget.remaining());
    }

    @Test
    void recursiveAmmoNeverPassesSevenOnAnyWeapon() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            if (!AmmoKind.RECURSIVE_BUBBLE_AMMO.fits(spec)) {
                continue;
            }
            for (RangerFireMode mode : spec.modes()) {
                ShotPlan shot = plan(spec, mode, AmmoKind.RECURSIVE_BUBBLE_AMMO, mode.charges());
                int total = shot.projectiles().size() + shot.newBudget().remaining();
                assertTrue(total <= Math.max(7, shot.projectiles().size()), spec.id() + " " + mode + ": " + total);
            }
        }
    }

    @Test
    void everyShotStaysWithinItsLifetimeCap() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (AmmoKind ammo : AmmoKind.values()) {
                if (!ammo.fits(spec)) {
                    continue;
                }
                for (RangerFireMode mode : spec.modes()) {
                    ShotPlan shot = plan(spec, mode, ammo, mode.charges());
                    int total = shot.projectiles().size() + shot.newBudget().remaining();
                    assertTrue(total <= Math.max(shot.projectiles().size(), 1 + RangerLimits.MAX_EXTRA_PROJECTILES),
                            spec.id() + " with " + ammo.id());
                    assertTrue(total <= shot.lifetimeCap(), spec.id() + " with " + ammo.id());
                }
            }
        }
    }

    @Test
    void aSingleSplittingBoltKeepsAllItsSplits() {
        ShotPlan cataclysm = plan(RangerSpecs.get("draconic_cataclysm"), RangerFireMode.SINGLE,
                AmmoKind.REINFORCED_BOLT, false);
        assertEquals(8, cataclysm.newBudget().remaining());
    }

    @Test
    void oneShotMakesAtMostSixCritters() {
        SplitBudget budget = new SplitBudget(0, 0);
        assertEquals(3, budget.grantCritters(3));
        assertEquals(3, budget.grantCritters(9));
        assertEquals(0, budget.grantCritters(1));
        assertEquals(0, budget.grantCritters(-2));
        assertEquals(0, budget.crittersLeft());
        assertEquals(RangerLimits.MAX_CRITTERS_PER_SHOT, SplitBudget.none().crittersLeft());
    }

    @Test
    void critterRateResetsEverySecond() {
        RateBudget rate = new RateBudget(RangerLimits.MAX_CRITTERS_PER_SECOND, 20);
        for (int i = 0; i < RangerLimits.MAX_CRITTERS_PER_SECOND; i++) {
            assertTrue(rate.tryTake(100));
        }
        assertFalse(rate.tryTake(105));
        assertFalse(rate.idle(119));
        assertTrue(rate.idle(120));
        assertTrue(rate.tryTake(120));
        assertTrue(new RateBudget(1, 0).tryTake(0), "a broken window counts as one tick");
        assertFalse(new RateBudget(-3, 20).tryTake(0));
        RateBudget rewound = new RateBudget(1, 20);
        assertTrue(rewound.tryTake(500));
        assertTrue(rewound.tryTake(10), "a clock that went back starts a new window");
    }
}
