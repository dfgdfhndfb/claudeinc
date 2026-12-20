package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;
import com.example.bubblegun.ultimate.core.CascadeBudget;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.GravityPull;
import com.example.bubblegun.ultimate.core.SingularityTimeline;
import com.example.bubblegun.ultimate.core.SpillFlow;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The pure rules of the two ultimates. */
class UltimateCoreTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void kindsAndStagesRoundTrip() {
        assertSame(UltimateKind.BUBBLE_APOCALYPSE, UltimateKind.byId(" Bubble_Apocalypse "));
        assertSame(UltimateKind.ABYSSAL_SINGULARITY, UltimateKind.byIndex(1));
        assertNull(UltimateKind.byId("nope"));
        assertNull(UltimateKind.byIndex(7));
        assertTrue(UltimateKind.BUBBLE_APOCALYPSE.cinematic());
        assertFalse(UltimateKind.ABYSSAL_SINGULARITY.cinematic());
        for (UltimateStage stage : UltimateStage.values()) {
            assertSame(stage, UltimateStage.byIndex(stage.ordinal()));
        }
        assertEquals("shatter_hit", UltimateStage.SHATTER_HIT.key());
    }

    @Test
    void theMeteorFallsFasterAndFasterOntoItsTarget() {
        ApocalypseTimeline timeline = new ApocalypseTimeline(40, 40, 50, 45.0, 8.0);
        assertEquals(80, timeline.fallTick());
        assertEquals(130, timeline.impactTick());
        assertEquals(114, timeline.approachTick());
        assertEquals(0.0, timeline.fallShare(0.0), EPSILON);
        assertEquals(1.0, timeline.fallShare(50.0), EPSILON);
        assertEquals(1.0, timeline.fallShare(500.0), EPSILON);
        double previousStep = 0.0;
        double previous = 0.0;
        for (int tick = 1; tick <= 50; tick++) {
            double share = timeline.fallShare(tick);
            double step = share - previous;
            assertTrue(step > previousStep - EPSILON, "speeds up at tick " + tick);
            previousStep = step;
            previous = share;
        }
        Point target = new Point(10.0, 64.0, -5.0);
        Point start = timeline.start(target, 3.0, 4.0);
        assertEquals(64.0 + 45.0, start.y(), EPSILON);
        assertEquals(10.0 + 0.6 * 45.0 * ApocalypseTimeline.SLANT, start.x(), EPSILON);
        Point landed = timeline.meteorAt(start, target, 50.0);
        assertEquals(10.0, landed.x(), EPSILON);
        assertEquals(64.0 + 8.0 * ApocalypseTimeline.LANDING_LIFT, landed.y(), EPSILON);
        Point straightUp = timeline.start(target, 0.0, 0.0);
        assertEquals(target.x(), straightUp.x(), EPSILON);
    }

    @Test
    void brokenTimelineValuesAreKeptSensible() {
        ApocalypseTimeline timeline = new ApocalypseTimeline(-3, 0, 0, Double.NaN, -2.0);
        assertEquals(3, timeline.impactTick());
        assertEquals(45.0, timeline.height(), EPSILON);
        assertEquals(1.0, timeline.radius(), EPSILON);
    }

    @Test
    void theSingularitySwellsPullsAndCollapses() {
        SingularityTimeline timeline = new SingularityTimeline(16, 24, 50, 12, 6.0);
        assertEquals(102, timeline.eruptionTick());
        assertEquals(0.0, timeline.radiusAt(-1.0), EPSILON);
        assertEquals(6.0 * SingularityTimeline.SEED_SHARE, timeline.radiusAt(16.0), EPSILON);
        assertEquals(6.0, timeline.radiusAt(40.0), 6.0 * SingularityTimeline.WOBBLE_SHARE);
        assertTrue(timeline.radiusAt(101.9) < 6.0 * 0.08);
        assertEquals(0.0, timeline.radiusAt(102.0), EPSILON);
        assertTrue(timeline.radiusAt(92.0) > timeline.radiusAt(98.0), "collapsing");
        assertEquals(0.0, timeline.pullAt(10.0), EPSILON);
        assertEquals(1.0, timeline.pullAt(95.0), EPSILON);
        assertTrue(timeline.pullAt(30.0) > 0.0 && timeline.pullAt(30.0) < 0.36);
    }

    @Test
    void theCraterIsABowlWithALiningAndASplashRing() {
        CraterShape crater = new CraterShape(9.0, 4.0, 5.0, 0.5, 42L);
        assertEquals(CraterShape.Cell.BREAK, crater.at(0, 0, 0));
        assertEquals(CraterShape.Cell.BREAK, crater.at(0, -3, 0));
        assertEquals(CraterShape.Cell.LINE, crater.at(0, -4, 0));
        assertEquals(CraterShape.Cell.KEEP, crater.at(0, -8, 0));
        assertEquals(CraterShape.Cell.BREAK, crater.at(0, 4, 0));
        assertEquals(CraterShape.Cell.KEEP, crater.at(0, 9, 0));
        assertEquals(CraterShape.Cell.KEEP, crater.at(40, 0, 0));
        int splash = 0;
        int changedOutside = 0;
        for (int dx = -crater.reach() - 3; dx <= crater.reach() + 3; dx++) {
            for (int dz = -crater.reach() - 3; dz <= crater.reach() + 3; dz++) {
                for (int dy = crater.bottom() - 3; dy <= crater.top() + 3; dy++) {
                    CraterShape.Cell cell = crater.at(dx, dy, dz);
                    boolean outside = Math.abs(dx) > crater.reach() || Math.abs(dz) > crater.reach()
                            || dy < crater.bottom() || dy > crater.top();
                    if (cell != CraterShape.Cell.KEEP && outside) {
                        changedOutside++;
                    }
                    if (cell == CraterShape.Cell.SPLASH) {
                        splash++;
                    }
                }
            }
        }
        assertEquals(0, changedOutside, "reach, bottom and top bound every change");
        assertTrue(splash > 20, "a splash ring");
        assertEquals(crater.at(5, -1, 3), new CraterShape(9.0, 4.0, 5.0, 0.5, 42L).at(5, -1, 3));
    }

    @Test
    void cratersDifferBySeedAndShardsAreRare() {
        CraterShape one = new CraterShape(9.0, 4.0, 5.0, 0.5, 1L);
        CraterShape two = new CraterShape(9.0, 4.0, 5.0, 0.5, 2L);
        int differences = 0;
        int shards = 0;
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                if (one.at(dx, 0, dz) != two.at(dx, 0, dz)) {
                    differences++;
                }
                if (one.shard(dx, dz)) {
                    shards++;
                    int height = one.shardHeight(dx, dz);
                    assertTrue(height >= 1 && height <= 3);
                }
            }
        }
        assertTrue(differences > 10, "ragged edges differ");
        assertTrue(shards < 40, "shards stay rare: " + shards);
    }

    @Test
    void aSpillFillsTheHollowFirstAndNeverClimbs() {
        // A flat floor at y 0, a hollow at y -1 two columns east, and a wall (no floor reachable) at x = -2.
        SpillFlow.Floor floor = (x, z, y, up, down) -> {
            int height = x == 2 && z == 0 ? -1 : 0;
            if (x <= -2) {
                height = 5;
            }
            return height <= y + up && height >= y - down ? height : null;
        };
        List<SpillFlow.Cell> wet = SpillFlow.spread(floor, 0, 0, 0, 30, 6.0);
        assertEquals(30, wet.size());
        assertEquals(0, wet.get(0).x());
        Set<String> columns = new HashSet<>();
        int hollowIndex = -1;
        for (int index = 0; index < wet.size(); index++) {
            SpillFlow.Cell cell = wet.get(index);
            assertTrue(columns.add(cell.x() + "," + cell.z()), "each column once");
            assertTrue(cell.x() > -2, "it does not climb the wall");
            if (cell.x() == 2 && cell.z() == 0) {
                hollowIndex = index;
                assertEquals(-1, cell.y());
            }
        }
        assertTrue(hollowIndex >= 0 && hollowIndex < 6, "the hollow fills early: " + hollowIndex);
        assertTrue(wet.stream().anyMatch(SpillFlow.Cell::thin));
        assertFalse(wet.get(0).thin());
        assertTrue(SpillFlow.spread((x, z, y, up, down) -> null, 0, 0, 0, 10, 4.0).isEmpty());
        assertTrue(SpillFlow.spread(floor, 0, 0, 0, 0, 4.0).isEmpty());
    }

    @Test
    void theCascadeBudgetRunsOut() {
        CascadeBudget budget = new CascadeBudget(10);
        assertEquals(6, budget.take(6));
        assertEquals(4, budget.take(6));
        assertEquals(0, budget.take(3));
        assertEquals(0, budget.take(-1));
        assertEquals(10, budget.used());
        assertEquals(0, new CascadeBudget(-5).take(2));
    }

    @Test
    void thePullDrawsInSwirlsAndNeverFlings() {
        Point still = Point.ZERO;
        Point near = GravityPull.velocity(new Point(3.0, 0.0, 0.0), still, 0.3, 18.0, 1.5, 1.0);
        Point far = GravityPull.velocity(new Point(15.0, 0.0, 0.0), still, 0.3, 18.0, 1.5, 1.0);
        assertTrue(near.x() > far.x() && far.x() > 0.0, "stronger when nearer, always inwards");
        assertTrue(Math.abs(near.z()) > 0.0, "it swirls");
        Point heavy = GravityPull.velocity(new Point(3.0, 0.0, 0.0), still, 0.3, 18.0, 1.5, 4.0);
        assertTrue(heavy.x() < near.x(), "heavy bodies are pulled less");
        assertSame(still, GravityPull.velocity(new Point(30.0, 0.0, 0.0), still, 0.3, 18.0, 1.5, 1.0));
        Point fast = GravityPull.velocity(new Point(2.0, 0.0, 0.0), new Point(5.0, 5.0, 5.0), 3.0, 18.0, 1.5, 1.0);
        assertTrue(fast.length() <= GravityPull.MAX_SPEED + EPSILON);
        Point held = GravityPull.velocity(new Point(0.5, 0.0, 0.0), new Point(0.8, 0.0, 0.0), 0.3, 18.0, 1.5, 1.0);
        assertTrue(held.x() < 0.8, "held in the core");
        Point blast = GravityPull.blast(new Point(0.0, 0.0, 4.0), 2.0, 12.0, 0.6);
        assertTrue(blast.z() > 0.0 && blast.y() > 0.0);
        assertSame(Point.ZERO, GravityPull.blast(new Point(0.0, 0.0, 20.0), 2.0, 12.0, 0.6));
    }
}
