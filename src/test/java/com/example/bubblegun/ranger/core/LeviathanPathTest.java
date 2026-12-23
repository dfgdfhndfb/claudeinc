package com.example.bubblegun.ranger.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

/** The Leviathan Tide's body along its head's path, its steering and its breath. */
class LeviathanPathTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void theBodyLiesAlongTheWayTheHeadCame() {
        LeviathanPath path = new LeviathanPath();
        for (int step = 0; step <= 20; step++) {
            path.record(new Point(step, 64.0, 0.0));
        }
        assertEquals(20.0, path.length(), EPSILON);
        assertEquals(new Point(20.0, 64.0, 0.0), path.head());
        List<Point> body = path.segments(4, 1.5);
        assertEquals(4, body.size());
        assertEquals(18.5, body.get(0).x(), EPSILON);
        assertEquals(17.0, body.get(1).x(), EPSILON);
        assertEquals(14.0, body.get(3).x(), EPSILON);
    }

    @Test
    void theBodyFollowsATurn() {
        LeviathanPath path = new LeviathanPath();
        path.record(new Point(0.0, 0.0, 0.0));
        path.record(new Point(4.0, 0.0, 0.0));
        path.record(new Point(4.0, 0.0, 4.0));
        List<Point> body = path.segments(3, 2.0);
        assertEquals(new Point(4.0, 0.0, 2.0), body.get(0));
        assertEquals(new Point(4.0, 0.0, 0.0), body.get(1));
        assertEquals(new Point(2.0, 0.0, 0.0), body.get(2));
    }

    @Test
    void aShortPathGathersTheTailWhereTheDragonFormed() {
        LeviathanPath path = new LeviathanPath();
        assertTrue(path.segments(3, 1.0).isEmpty());
        assertNull(path.head());
        path.record(new Point(0.0, 0.0, 0.0));
        path.record(new Point(1.0, 0.0, 0.0));
        List<Point> body = path.segments(LeviathanPath.SEGMENTS, LeviathanPath.SPACING);
        assertEquals(LeviathanPath.SEGMENTS, body.size());
        assertEquals(new Point(0.0, 0.0, 0.0), body.get(LeviathanPath.SEGMENTS - 1));
    }

    @Test
    void tinyStepsAndBrokenPointsAreLeftOutAndThePathStaysBounded() {
        LeviathanPath path = new LeviathanPath();
        path.record(new Point(0.0, 0.0, 0.0));
        path.record(new Point(0.001, 0.0, 0.0));
        path.record(new Point(Double.NaN, 0.0, 0.0));
        path.record(null);
        assertEquals(1, path.size());
        for (int step = 1; step <= LeviathanPath.MAX_POINTS * 2; step++) {
            path.record(new Point(step, 0.0, 0.0));
        }
        assertEquals(LeviathanPath.MAX_POINTS, path.size());
        assertEquals(LeviathanPath.MAX_POINTS - 1.0, path.length(), 1.0e-6);
        path.clear();
        assertEquals(0, path.size());
        assertEquals(0.0, path.length(), EPSILON);
    }

    @Test
    void itSteersOnlyALittleEachTick() {
        Point velocity = new Point(1.1, 0.0, 0.0);
        Point turned = LeviathanPath.steer(velocity, new Point(0.0, 0.0, 1.0), 2.5);
        assertEquals(1.1, turned.length(), 1.0e-9);
        assertEquals(Math.toRadians(2.5), Math.atan2(turned.z(), turned.x()), 1.0e-9);
        Point close = LeviathanPath.steer(velocity, new Point(1.0, 0.0, 0.01), 2.5);
        assertEquals(Math.atan2(0.01, 1.0), Math.atan2(close.z(), close.x()), 1.0e-9);
        Point capped = LeviathanPath.steer(velocity, new Point(0.0, 1.0, 0.0), 90.0);
        assertEquals(Math.toRadians(LeviathanPath.MAX_TURN_DEGREES), Math.atan2(capped.y(), capped.x()), 1.0e-9);
        assertSame(velocity, LeviathanPath.steer(velocity, Point.ZERO, 2.5));
        assertEquals(Point.ZERO, LeviathanPath.steer(Point.ZERO, velocity, 2.5));
    }

    @Test
    void theBreathIsACone() {
        Point mouth = new Point(0.0, 0.0, 0.0);
        Point axis = new Point(0.0, 0.0, 7.0);
        assertTrue(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, new Point(0.0, 0.0, 5.0)));
        assertTrue(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, new Point(2.0, 0.0, 5.0)));
        assertFalse(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, new Point(4.0, 0.0, 5.0)), "too wide");
        assertFalse(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, new Point(0.0, 0.0, 7.5)), "too far");
        assertFalse(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, new Point(0.0, 0.0, -2.0)), "behind");
        assertFalse(LeviathanPath.inCone(mouth, Point.ZERO, 7.0, 28.0, new Point(0.0, 0.0, 2.0)));
        assertTrue(LeviathanPath.inCone(mouth, axis, 7.0, 28.0, mouth));
    }

    @Test
    void phasesAndTheirLimits() {
        assertEquals(98, LeviathanPhase.longestRun());
        for (LeviathanPhase phase : LeviathanPhase.values()) {
            assertSame(phase, LeviathanPhase.byId(phase.id()));
            assertTrue(phase.maxTicks() > 0);
        }
        assertNull(LeviathanPhase.byId(9));
    }
}
