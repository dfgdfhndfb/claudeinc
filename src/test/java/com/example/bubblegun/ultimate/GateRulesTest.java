package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.GateArchetype;
import com.example.bubblegun.ultimate.core.GateTargeting;
import com.example.bubblegun.ultimate.core.GateTargeting.Candidate;
import com.example.bubblegun.ultimate.core.GateVolley;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Part;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Gate of a Thousand Bubbles' arsenal, volley budget and aiming rules. */
class GateRulesTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void sixWeaponsWithTheirOwnBehaviour() {
        assertEquals(6, GateArchetype.values().length);
        assertSame(ProjectileVisual.BUBBLE_LANCE, GateArchetype.LANCE.visual());
        assertSame(ProjectileVisual.CLUSTER_BUBBLE, GateArchetype.CLUSTER.visual());
        ProjectileTraits lance = GateArchetype.LANCE.traits(false, true, 40.0);
        assertEquals(GateArchetype.LANCE_PIERCE, lance.pierce());
        assertEquals(0.0f, lance.explosionRadius());
        ProjectileTraits orb = GateArchetype.PRISM.traits(false, true, 40.0);
        assertTrue(orb.explosionRadius() > lance.explosionRadius());
        assertNull(orb.hitSplit(), "only the Judgment's orbs break apart");
        assertNotNull(GateArchetype.PRISM.traits(true, true, 40.0).hitSplit());
        ProjectileTraits foam = GateArchetype.FOAM.traits(false, true, 40.0);
        assertEquals(GateArchetype.FOAM_CHILDREN, foam.hitSplit().count());
        assertTrue(foam.soak() > 0.0f);
        assertEquals(0.0f, GateArchetype.FOAM.traits(false, false, 40.0).soak(), "no puddles when the world says so");
        ProjectileTraits homing = GateArchetype.HOMING.traits(false, true, 40.0);
        assertEquals(GateArchetype.HOMING_TURN, homing.homingTurn());
        assertEquals(GateArchetype.HOMING_MAX_RANGE, homing.homingRange());
        assertTrue(homing.homingCone() < 180.0f, "it only sees what is ahead");
        assertEquals(10.0f, GateArchetype.HOMING.traits(false, true, 10.0).homingRange(), "never past the seek range");
        ProjectileTraits cluster = GateArchetype.CLUSTER.traits(false, true, 40.0);
        assertEquals(GateArchetype.CLUSTER_CHILDREN, cluster.flightSplit().count());
        assertEquals(GateArchetype.CLUSTER_SPLIT_TICKS, cluster.flightSplitDelay());
        assertTrue(GateArchetype.LANCE.speed() > GateArchetype.PRISM.speed());
        assertTrue(GateArchetype.ABYSS.speed() < GateArchetype.PRISM.speed());
        assertTrue(GateArchetype.FOAM.gravity(false) > 0.0f);
        assertEquals(0.0f, GateArchetype.FOAM.gravity(true), "held shots must not sink");
    }

    @Test
    void splitsAreCountedAndHeldShotsStayPut() {
        assertEquals(0, GateArchetype.LANCE.children(false));
        assertEquals(GateArchetype.FOAM_CHILDREN, GateArchetype.FOAM.children(false));
        assertEquals(0, GateArchetype.PRISM.children(false));
        assertEquals(GateArchetype.PRISM_JUDGMENT_CHILDREN, GateArchetype.PRISM.children(true));
        assertFalse(GateArchetype.HOMING.holdable());
        assertFalse(GateArchetype.CLUSTER.holdable());
        for (GateArchetype archetype : GateArchetype.values()) {
            if (!archetype.holdable()) {
                assertEquals(0, archetype.weight(Part.CHARGE));
                assertEquals(0, archetype.weight(Part.JUDGMENT));
            }
            int lifetime = archetype.lifetime(40.0);
            assertTrue(lifetime >= GateArchetype.MIN_LIFETIME && lifetime <= GateArchetype.MAX_LIFETIME);
            assertEquals(GateArchetype.MIN_LIFETIME, archetype.lifetime(Double.NaN));
        }
        assertTrue(GateArchetype.ABYSS.lifetime(40.0) > GateArchetype.LANCE.lifetime(40.0), "slow shots fly longer");
    }

    @Test
    void everyPatternPicksFromItsOwnMix() {
        for (Part part : Part.values()) {
            Set<GateArchetype> seen = EnumSet.noneOf(GateArchetype.class);
            for (int roll = 0; roll < 1000; roll++) {
                GateArchetype picked = GateArchetype.pick(part, roll / 1000.0);
                assertTrue(picked.weight(part) > 0, part + " never looses " + picked);
                seen.add(picked);
            }
            for (GateArchetype archetype : GateArchetype.values()) {
                assertEquals(archetype.weight(part) > 0, seen.contains(archetype), part + " " + archetype);
            }
        }
        assertSame(GateArchetype.pick(Part.BARRAGE, 0.0), GateArchetype.pick(Part.BARRAGE, Double.NaN));
        assertTrue(GateArchetype.pick(Part.RAIN, 1.0).weight(Part.RAIN) > 0);
    }

    @Test
    void theBudgetIsSharedAndSpreadOverTime() {
        int judgment = GateVolley.judgmentShots(320, 90, 4);
        assertEquals(80, judgment);
        assertEquals(40, GateVolley.judgmentShots(320, 40, 4), "never more than may fly at once");
        assertEquals(ThousandGatePlan.slotsWithin(GateVolley.FORMATION_RINGS),
                GateVolley.judgmentShots(2000, 400, 1), "never more than the formations hold");
        assertEquals(0, GateVolley.judgmentShots(0, 90, 4));
        int[] patterns = GateVolley.patternShots(320, judgment);
        assertEquals(4, patterns.length);
        int sum = 0;
        for (int shots : patterns) {
            assertTrue(shots >= 0);
            sum += shots;
        }
        assertEquals(240, sum);
        assertTrue(patterns[1] > patterns[0], "the barrage is the densest");
        assertEquals(0, GateVolley.patternShots(5, 9)[1]);

        int[] spread = GateVolley.timings(5, 60);
        assertEquals(5, spread.length);
        assertEquals(0, spread[0]);
        for (int index = 1; index < spread.length; index++) {
            assertEquals(12, spread[index] - spread[index - 1]);
        }
        int[] crowded = GateVolley.timings(150, 60);
        assertEquals(59, crowded[149]);
        assertEquals(0, GateVolley.timings(0, 60).length);
        assertEquals(0, GateVolley.timings(3, 0)[2], "a window of nothing still has its tick");
    }

    @Test
    void theLoadKeepsShotsInFlightUnderTheLimits() {
        GateVolley.Load load = new GateVolley.Load(10, 3);
        assertTrue(load.mayFire(0, 0, 1));
        assertTrue(load.mayFire(0, 3, 7));
        assertFalse(load.mayFire(0, 4, 7), "a foam bomb's children count before they exist");
        assertTrue(load.mayFire(0, 0, 50), "a heavy shot alone still goes");
        load.reserve(6, 20);
        assertEquals(6, load.reserved(19));
        assertFalse(load.mayFire(19, 4, 1));
        assertTrue(load.mayFire(20, 4, 1), "children are forgotten once they cannot fly any more");
        assertEquals(0, load.reserved(20));
        load.fired();
        load.fired();
        load.fired();
        assertEquals(3, load.firedCount());
        assertEquals(0, load.left());
        assertFalse(load.mayFire(30, 0, 1), "never more than the cast's shots");
    }

    @Test
    void shotsGoAfterFoesInSight() {
        List<Candidate> foes = List.of(new Candidate(1, 5.0, false, 0), new Candidate(2, 9.0, true, 2),
                new Candidate(3, 3.0, true, 0), new Candidate(4, 2.0, true, 0));
        assertEquals(1, GateTargeting.pick(foes, -1, false), "the best one in sight");
        assertEquals(2, GateTargeting.pick(foes, 3, false), "the chosen one, if in sight");
        assertEquals(1, GateTargeting.pick(foes, 1, false), "the chosen one hidden: the best one in sight");
        assertEquals(3, GateTargeting.pick(foes, -1, true), "spread: the fewest shots, the nearest");
        assertEquals(-1, GateTargeting.pick(List.of(new Candidate(1, 1.0, false, 0)), 1, true));
        assertEquals(-1, GateTargeting.pick(List.of(), -1, false));

        assertEquals(3, GateTargeting.primary(foes, 3), "keeps its foe");
        assertEquals(2, GateTargeting.primary(foes, 77), "its foe gone: the best in sight");
        assertEquals(1, GateTargeting.primary(List.of(new Candidate(1, 1.0, false, 0)), -1), "else the best at all");
        assertEquals(-1, GateTargeting.primary(List.of(), 5));
    }

    @Test
    void shotsStayInBoundsAndLeadImperfectly() {
        assertFalse(GateTargeting.outOfBounds(30.0, 50.0, 40.0), "started far out, still closing in");
        assertTrue(GateTargeting.outOfBounds(55.0, 50.0, 40.0), "flying away from the area");
        assertFalse(GateTargeting.outOfBounds(39.0, 2.0, 40.0));
        assertTrue(GateTargeting.outOfBounds(41.0, 2.0, 40.0));
        assertTrue(GateTargeting.outOfBounds(Double.NaN, 2.0, 40.0));

        Point foe = new Point(10.0, 64.0, 0.0);
        Point led = GateTargeting.lead(foe, new Point(0.2, 0.0, 0.0), 20.0, 2.0);
        assertEquals(10.0 + 0.2 * 10.0 * GateTargeting.LEAD_SHARE, led.x(), EPSILON);
        Point far = GateTargeting.lead(foe, new Point(0.2, 0.0, 0.0), 1000.0, 1.0);
        assertEquals(10.0 + 0.2 * GateTargeting.MAX_LEAD_TICKS * GateTargeting.LEAD_SHARE, far.x(), EPSILON);
        assertEquals(foe, GateTargeting.lead(foe, new Point(1.0, 0.0, 0.0), 10.0, 0.0));
    }

    @Test
    void lobbedShotsStillArrive() {
        Point from = new Point(0.0, 70.0, 0.0);
        Point to = new Point(16.0, 58.0, 0.0);
        double gravity = 0.02;
        Point velocity = GateTargeting.launchVelocity(from, to, 1.0, gravity, 100);
        // Fly it the way a ranger projectile does: gravity first, then the move; 20 blocks at 1 a tick.
        double x = from.x();
        double y = from.y();
        double vy = velocity.y();
        for (int tick = 0; tick < 20; tick++) {
            vy -= gravity;
            x += velocity.x();
            y += vy;
        }
        assertEquals(to.x(), x, 1.0e-9);
        assertEquals(to.y(), y, 1.0e-9);
        Point straight = GateTargeting.launchVelocity(from, to, 2.0, 0.0, 100);
        assertEquals(2.0, straight.length(), 1.0e-9);
        assertEquals(Point.ZERO, GateTargeting.launchVelocity(from, from, 1.0, 0.0, 100));
        assertEquals(Point.ZERO, GateTargeting.launchVelocity(from, to, 0.0, 0.0, 100));
        Point capped = GateTargeting.launchVelocity(from, to, 0.01, 0.0, 10);
        assertEquals(from.distanceTo(to) / 10.0, capped.length(), 1.0e-9);
    }
}
