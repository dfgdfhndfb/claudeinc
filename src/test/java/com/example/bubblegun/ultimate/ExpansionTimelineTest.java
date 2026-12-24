package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.HandsTimeline;
import com.example.bubblegun.ultimate.core.OceanTimeline;
import org.junit.jupiter.api.Test;

/** The timelines of Ocean God and Hands of the Abyss, shared by the server and the clients. */
class ExpansionTimelineTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void theWaveStartsShortOfTheTargetAndRollsLinearly() {
        OceanTimeline timeline = new OceanTimeline(32, 36, 60, 14.0, 9.0);
        assertEquals(32, timeline.gateTick());
        assertEquals(68, timeline.surgeTick());
        assertEquals(128, timeline.plannedBreakTick());
        Point heading = OceanTimeline.heading(3.0, 4.0);
        assertEquals(1.0, heading.length(), EPSILON);
        assertEquals(0.0, heading.y(), EPSILON);
        Point target = new Point(100.0, 64.0, 50.0);
        Point start = OceanTimeline.start(target, heading, 36.0);
        assertEquals(36.0 * OceanTimeline.START_SHARE, start.distanceTo(target), EPSILON);
        assertEquals(64.0, start.y(), EPSILON);
        Point travel = heading.scale(36.0);
        assertEquals(start.x(), timeline.front(start, travel, 0.0).x(), EPSILON);
        assertEquals(start.x(), timeline.front(start, travel, 68.0).x(), EPSILON);
        Point half = timeline.front(start, travel, 98.0);
        assertEquals(18.0, half.distanceTo(start), EPSILON);
        Point end = timeline.front(start, travel, 500.0);
        assertEquals(36.0, end.distanceTo(start), EPSILON);
        assertEquals(0.0, timeline.frontShare(Double.NaN), EPSILON);
        Point gate = timeline.gateCentre(start);
        assertEquals(64.0 + 9.0 * OceanTimeline.GATE_LIFT, gate.y(), EPSILON);
    }

    @Test
    void aWaveWithNoHeadingRollsAlongX() {
        Point heading = OceanTimeline.heading(0.0, 0.0);
        assertEquals(1.0, heading.x(), EPSILON);
        Point odd = OceanTimeline.heading(Double.NaN, 1.0);
        assertEquals(1.0, odd.length(), EPSILON);
    }

    @Test
    void travelTimeFollowsTheSpeedAndNeverReachesZero() {
        assertEquals(60, OceanTimeline.travelTicks(36.0, 12.0));
        assertEquals(1, OceanTimeline.travelTicks(0.0, 12.0));
        assertEquals(1, OceanTimeline.travelTicks(-5.0, 12.0));
        assertTrue(OceanTimeline.travelTicks(10.0, 0.0) > 0);
        assertTrue(OceanTimeline.travelTicks(Double.NaN, Double.NaN) > 0);
    }

    @Test
    void theWaveRisesWithTheGate() {
        OceanTimeline timeline = new OceanTimeline(20, 20, 40, 10.0, 8.0);
        assertEquals(0.0, timeline.heightShare(5.0), EPSILON);
        assertEquals(0.5, timeline.heightShare(30.0), EPSILON);
        assertEquals(1.0, timeline.heightShare(40.0), EPSILON);
        assertEquals(1.0, timeline.heightShare(400.0), EPSILON);
    }

    @Test
    void jetsFollowTheCrashOneTickApartAtLeast() {
        for (int collapse : new int[]{1, 5, 20, 80}) {
            int crash = OceanTimeline.crashDelay(collapse);
            assertTrue(crash >= 1 && crash <= collapse, "crash inside the collapse of " + collapse);
            int previous = crash;
            for (int jet = 0; jet < 16; jet++) {
                int at = OceanTimeline.jetDelay(jet, 16, collapse);
                assertTrue(at > previous, "jet " + jet + " after the one before");
                previous = at;
            }
            assertTrue(OceanTimeline.settleDelay(16, collapse) > previous, "settles after the last jet");
            assertTrue(OceanTimeline.settleDelay(0, collapse) >= collapse, "settles after the collapse");
        }
    }

    @Test
    void brokenOceanValuesAreKeptSensible() {
        OceanTimeline timeline = new OceanTimeline(0, -4, 0, Double.NaN, -1.0);
        assertEquals(1, timeline.awakenTicks());
        assertEquals(1, timeline.gateTicks());
        assertEquals(1, timeline.travelTicks());
        assertEquals(14.0, timeline.width(), EPSILON);
        assertEquals(1.0, timeline.height(), EPSILON);
    }

    @Test
    void theClutchGathersRisesClosesAndCrushesInOrder() {
        HandsTimeline timeline = new HandsTimeline(24, 120, 40, 12.0, 12);
        assertEquals(24, timeline.graspTick());
        assertEquals(144, timeline.clutchTick());
        assertEquals(184, timeline.crushTick());
        assertEquals(176, timeline.clutchCloseTick());
        assertEquals(160, timeline.clutchRaiseTick());
        assertEquals(204, timeline.sinkEndTick());
        assertEquals(24, timeline.riseTick(0));
        assertEquals(26, timeline.riseTick(1));
        assertEquals(24 + HandsTimeline.MAX_STAGGER, timeline.riseTick(100));
        assertEquals(0.0, timeline.clutchLiftAt(150.0), EPSILON);
        assertEquals(HandsTimeline.CLUTCH_LIFT, timeline.clutchLiftAt(176.0), EPSILON);
        assertEquals(0.0, timeline.clutchLiftAt(184.0), EPSILON);
        assertEquals(HandsTimeline.gatherRadius(12), timeline.ringRadiusAt(170.0, 12), EPSILON);
        assertEquals(HandsTimeline.closedRadius(12), timeline.ringRadiusAt(184.0, 12), EPSILON);
        assertTrue(HandsTimeline.closedRadius(12) < HandsTimeline.gatherRadius(12));
    }

    @Test
    void evenTheShortestClutchKeepsItsOrder() {
        for (int clutch = -2; clutch <= 60; clutch++) {
            HandsTimeline timeline = new HandsTimeline(10, 20, clutch, 8.0, 4);
            assertTrue(timeline.clutchRaiseTick() > timeline.clutchTick(), "gathers first, clutch " + clutch);
            assertTrue(timeline.clutchCloseTick() > timeline.clutchRaiseTick(), "rises, clutch " + clutch);
            assertTrue(timeline.crushTick() > timeline.clutchCloseTick(), "closes, clutch " + clutch);
        }
    }

    @Test
    void ringsMakeRoomForEveryHand() {
        assertEquals(HandsTimeline.GATHER_MIN, HandsTimeline.gatherRadius(0), EPSILON);
        assertEquals(HandsTimeline.CLOSE_MIN, HandsTimeline.closedRadius(-3), EPSILON);
        assertTrue(HandsTimeline.gatherRadius(40) > HandsTimeline.GATHER_MIN);
        double first = HandsTimeline.ringAngle(0, 4, 12345L);
        double second = HandsTimeline.ringAngle(1, 4, 12345L);
        assertEquals(Math.PI / 2.0, second - first, EPSILON);
        assertEquals(first, HandsTimeline.ringAngle(0, 0, 12345L), EPSILON);
    }

    @Test
    void brokenHandsValuesAreKeptSensible() {
        HandsTimeline timeline = new HandsTimeline(0, 0, 0, Double.NaN, -5);
        assertEquals(1, timeline.markTicks());
        assertEquals(1, timeline.graspTicks());
        assertEquals(3, timeline.clutchTicks());
        assertEquals(12.0, timeline.radius(), EPSILON);
        assertEquals(0, timeline.hands());
    }
}
