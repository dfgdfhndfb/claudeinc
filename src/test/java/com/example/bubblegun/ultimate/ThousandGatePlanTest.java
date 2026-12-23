package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Part;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Phase;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Portal;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Gate of a Thousand Bubbles' portals and timeline, shared by the server and the clients. */
class ThousandGatePlanTest {

    private static final double EPSILON = 1.0e-9;
    private static final Point EYE = new Point(0.0, 65.6, 0.0);
    private static final Point TARGET = new Point(0.0, 64.0, 30.0);

    private static ThousandGatePlan plan(int seed, int large, int small) {
        return ThousandGatePlan.plan(seed, EYE, ThousandGatePlan.yawToward(EYE, TARGET), TARGET, 60, 30, large,
                small);
    }

    @Test
    void theSamePlanForTheSameNumbers() {
        ThousandGatePlan first = plan(1234, 4, 10);
        ThousandGatePlan second = plan(1234, 4, 10);
        assertEquals(first.portals(), second.portals());
        assertEquals(first.phases(), second.phases());
        ThousandGatePlan other = plan(99, 4, 10);
        assertFalse(first.portals().equals(other.portals()), "another seed, other portals");
    }

    @Test
    void largePortalsOpenFirstOneByOneThenTheSmallOnes() {
        ThousandGatePlan plan = plan(7, 4, 10);
        List<Portal> portals = plan.portals();
        assertEquals(14, portals.size());
        Set<Integer> openTicks = new HashSet<>();
        int previous = -1;
        for (int index = 0; index < portals.size(); index++) {
            Portal portal = portals.get(index);
            assertEquals(index, portal.index());
            assertEquals(index < 4, portal.large(), "large ones first");
            assertTrue(portal.openTick() > previous, "one after another");
            assertTrue(openTicks.add(portal.openTick()), "never two at once");
            previous = portal.openTick();
            assertEquals(1.0, portal.facing().length(), 1.0e-6);
            assertTrue(portal.radius() >= (portal.large() ? ThousandGatePlan.LARGE_RADIUS
                    : ThousandGatePlan.SMALL_RADIUS));
            assertTrue(portal.variant() >= 0 && portal.variant() < ThousandGatePlan.VARIANTS);
            assertTrue(portal.spin() == 1 || portal.spin() == -1);
        }
        assertEquals(ThousandGatePlan.FIRST_OPEN_TICK, portals.get(0).openTick());
        assertEquals(ThousandGatePlan.LARGE_OPEN_GAP, portals.get(1).openTick() - portals.get(0).openTick());
        assertEquals(ThousandGatePlan.SMALL_OPEN_GAP, portals.get(5).openTick() - portals.get(4).openTick());
        assertEquals(4, plan.largePortals().size());
        assertEquals(4, plan.formations());
        assertEquals(portals.get(13).openTick(), plan.lastOpenTick());
    }

    @Test
    void portalsHangOverTheCasterAndOverTheArea() {
        ThousandGatePlan plan = plan(5, 4, 9);
        int overCaster = 0;
        int overArea = 0;
        for (Portal portal : plan.portals()) {
            if (portal.anchor() == ThousandGatePlan.Anchor.CASTER) {
                overCaster++;
                assertTrue(portal.centre().distanceTo(EYE) < 9.0, "near the caster");
                assertTrue(portal.centre().z() < EYE.z(), "behind the caster, who faces +z");
                assertTrue(portal.facing().z() > 0.5, "facing the target");
            } else {
                overArea++;
                Point flat = new Point(portal.centre().x() - TARGET.x(), 0.0, portal.centre().z() - TARGET.z());
                assertTrue(flat.length() < 10.0, "round the area");
                assertTrue(portal.centre().y() > TARGET.y() + 8.0, "high over it");
                assertTrue(portal.facing().y() < -0.5, "facing down into it");
            }
        }
        assertEquals(2 + 6, overCaster);
        assertEquals(2 + 3, overArea);
    }

    @Test
    void patternsComeInOrderAfterTheLargePortalsAreOpen() {
        ThousandGatePlan plan = plan(3, 4, 10);
        List<Phase> phases = plan.phases();
        Part[] order = {Part.SINGLE, Part.BARRAGE, Part.SPIRAL, Part.RAIN, Part.CHARGE, Part.JUDGMENT};
        assertEquals(order.length, phases.size());
        for (int index = 0; index < order.length; index++) {
            assertSame(order[index], phases.get(index).part());
            if (index > 0) {
                assertEquals(phases.get(index - 1).endTick(), phases.get(index).startTick());
            }
        }
        assertEquals(plan.largePortals().get(3).readyTick(), plan.firstPatternTick());
        assertEquals(60, plan.phase(Part.BARRAGE).ticks());
        assertEquals(30, plan.phase(Part.CHARGE).ticks());
        assertEquals(ThousandGatePlan.JUDGMENT_TICKS, plan.phase(Part.JUDGMENT).ticks());
        assertEquals(plan.firstPatternTick() + 4 * 60, plan.chargeTick());
        assertEquals(plan.chargeTick() + 30, plan.judgmentTick());
        assertEquals(plan.judgmentTick() + ThousandGatePlan.JUDGMENT_TICKS, plan.endTick());
        assertNull(plan.phaseAt(plan.firstPatternTick() - 1));
        assertSame(Part.SPIRAL, plan.phaseAt(plan.firstPatternTick() + 130).part());
        assertNull(plan.phaseAt(plan.endTick()));
        assertSame(GateMode.RAIN, Part.RAIN.mode());
        assertNull(Part.CHARGE.mode());
        assertEquals(4, plan.readyPortals(plan.firstPatternTick(), null).size());
        assertEquals(14, plan.readyPortals(plan.chargeTick(), null).size());
    }

    @Test
    void portalsOpenSmoothly() {
        Portal portal = plan(11, 1, 0).portals().get(0);
        assertFalse(portal.visible(portal.openTick() - 1));
        assertTrue(portal.visible(portal.openTick()));
        assertFalse(portal.ready(portal.readyTick() - 1));
        assertTrue(portal.ready(portal.readyTick()));
        assertEquals(0.0, portal.openShare(portal.openTick()), EPSILON);
        assertEquals(0.5, portal.openShare(portal.openTick() + ThousandGatePlan.OPENING_TICKS / 2.0), EPSILON);
        assertEquals(1.0, portal.openShare(portal.readyTick() + 5.0), EPSILON);
    }

    @Test
    void formationsAreHexagonalRingsInFrontOfTheLargePortals() {
        ThousandGatePlan plan = plan(21, 3, 6);
        assertEquals(1, ThousandGatePlan.slotsWithin(0));
        assertEquals(7, ThousandGatePlan.slotsWithin(1));
        assertEquals(19, ThousandGatePlan.slotsWithin(2));
        for (int formation = 0; formation < plan.formations(); formation++) {
            Portal portal = plan.largePortals().get(formation);
            Point centre = plan.formationCentre(formation);
            assertEquals(portal.radius() + ThousandGatePlan.FORMATION_AHEAD, centre.distanceTo(portal.centre()),
                    1.0e-6);
            assertEquals(centre, plan.formationSlot(formation, 0));
            Set<Point> slots = new HashSet<>();
            for (int slot = 0; slot < ThousandGatePlan.slotsWithin(3); slot++) {
                Point at = plan.formationSlot(formation, slot);
                assertTrue(slots.add(at), "every slot its own place");
                Point offset = at.subtract(centre);
                double along = offset.x() * portal.facing().x() + offset.y() * portal.facing().y()
                        + offset.z() * portal.facing().z();
                assertEquals(0.0, along, 1.0e-6);
                int ring = slot == 0 ? 0 : slot < 7 ? 1 : slot < 19 ? 2 : 3;
                assertEquals(ring * ThousandGatePlan.FORMATION_SPACING, offset.length(), 1.0e-6);
            }
        }
    }

    @Test
    void spiralShotsLeaveOnATurningCone() {
        Point forward = new Point(0.0, 0.0, 5.0);
        Point first = ThousandGatePlan.spiralDirection(forward, 0, 40.0, 1);
        Point second = ThousandGatePlan.spiralDirection(forward, 1, 40.0, 1);
        Point mirrored = ThousandGatePlan.spiralDirection(forward, 1, 40.0, -1);
        for (Point direction : List.of(first, second, mirrored)) {
            assertEquals(1.0, direction.length(), 1.0e-9);
            assertEquals(Math.cos(Math.toRadians(40.0)), direction.z(), 1.0e-9);
        }
        assertFalse(first.equals(second));
        assertFalse(second.equals(mirrored));
        Point straight = ThousandGatePlan.spiralDirection(new Point(0.0, -1.0, 0.0), 3, 0.0, 1);
        assertEquals(-1.0, straight.y(), 1.0e-9);
    }

    @Test
    void brokenNumbersAreKeptSensible() {
        ThousandGatePlan plan = ThousandGatePlan.plan(1, new Point(Double.NaN, 0.0, 0.0), Float.NaN, TARGET, -5, 0,
                0, -3);
        assertEquals(1, plan.portals().size());
        assertTrue(plan.portals().get(0).centre().finite());
        assertEquals(1, plan.phase(Part.SINGLE).ticks());
        assertEquals(1, plan.phase(Part.CHARGE).ticks());
        ThousandGatePlan crowded = ThousandGatePlan.plan(1, EYE, 0.0f, TARGET, 20, 20, 100, 100);
        assertEquals(ThousandGatePlan.MAX_LARGE + ThousandGatePlan.MAX_SMALL, crowded.portals().size());
        assertEquals(0.0f, ThousandGatePlan.yawToward(EYE, EYE));
        assertEquals(0.0f, ThousandGatePlan.yawToward(EYE, TARGET), 1.0e-6f);
        assertEquals(90.0f, ThousandGatePlan.yawToward(EYE, new Point(-10.0, 64.0, 0.0)), 1.0e-4f);
    }
}
