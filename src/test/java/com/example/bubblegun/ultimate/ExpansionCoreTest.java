package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.GraspPlan;
import com.example.bubblegun.ultimate.core.GraspScript;
import com.example.bubblegun.ultimate.core.GraspTarget;
import com.example.bubblegun.ultimate.core.GraspType;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandRole;
import com.example.bubblegun.ultimate.core.MassKnockback;
import com.example.bubblegun.ultimate.core.OceanTimeline;
import com.example.bubblegun.ultimate.core.OceanWave;
import com.example.bubblegun.ultimate.core.RegrabTimers;
import com.example.bubblegun.ultimate.core.TickHits;
import org.junit.jupiter.api.Test;

import java.util.List;

/** The pure rules of Ocean God and Hands of the Abyss. */
class ExpansionCoreTest {

    private static final double EPSILON = 1.0e-9;

    // ------------------------------------------------------------------------------------------------ Mass.

    @Test
    void heavyBodiesAndResistantOnesArePushedLess() {
        assertEquals(1.0, MassKnockback.mass(0.6, 1.8), EPSILON);
        assertEquals(1.0, MassKnockback.mass(0.3, 0.4), EPSILON, "small bodies count as a player");
        double golem = MassKnockback.mass(1.4, 2.7);
        assertTrue(golem > 5.0, "an iron golem is heavy");
        assertEquals(MassKnockback.MAX_MASS, MassKnockback.mass(16.0, 8.0), EPSILON);
        assertEquals(1.0, MassKnockback.mass(Double.NaN, 2.0), EPSILON);
        assertEquals(1.0, MassKnockback.mass(-1.0, 2.0), EPSILON);
        assertEquals(1.6, MassKnockback.push(1.6, 1.0, 0.0), EPSILON);
        assertEquals(0.8, MassKnockback.push(1.6, 4.0, 0.0), EPSILON);
        assertEquals(0.4, MassKnockback.push(1.6, 4.0, 0.5), EPSILON);
        assertEquals(0.0, MassKnockback.push(1.6, 1.0, 1.0), EPSILON);
        assertEquals(0.0, MassKnockback.push(1.6, 1.0, 7.0), EPSILON, "resistance over 1 counts as 1");
        assertEquals(0.0, MassKnockback.push(-2.0, 1.0, 0.0), EPSILON);
        assertEquals(1.0, MassKnockback.share(Double.NaN, Double.NaN), EPSILON);
    }

    // ------------------------------------------------------------------------------------------------ Wave.

    @Test
    void theWaveFrameTurnsBothWays() {
        Point heading = OceanTimeline.heading(0.0, -1.0);
        OceanWave.Local local = OceanWave.local(2.0, -5.0, heading);
        assertEquals(5.0, local.along(), EPSILON);
        assertEquals(2.0, local.lateral(), EPSILON, "east is to the right of north");
        Point back = OceanWave.world(local.along(), local.lateral(), heading);
        assertEquals(2.0, back.x(), EPSILON);
        assertEquals(-5.0, back.z(), EPSILON);
    }

    @Test
    void theCrestSweepsABandBehindTheFront() {
        OceanWave.Local inside = new OceanWave.Local(9.0, 6.5);
        assertTrue(OceanWave.underCrest(inside, 10.0, 7.0, 0.3));
        assertFalse(OceanWave.underCrest(new OceanWave.Local(5.0, 0.0), 10.0, 7.0, 0.3), "behind the crest");
        assertFalse(OceanWave.underCrest(new OceanWave.Local(11.0, 0.0), 10.0, 7.0, 0.3), "ahead of the front");
        assertTrue(OceanWave.underCrest(new OceanWave.Local(10.2, 0.0), 10.0, 7.0, 0.3), "touching the front");
        assertFalse(OceanWave.underCrest(new OceanWave.Local(9.0, 7.5), 10.0, 7.0, 0.3), "beside the wave");
    }

    @Test
    void theWakeFoamsBehindTheCrestAndDriesUpAfterTheStop() {
        assertTrue(OceanWave.inWake(new OceanWave.Local(4.0, 0.0), 10.0, 2.0, 7.0));
        assertFalse(OceanWave.inWake(new OceanWave.Local(8.0, 0.0), 10.0, 2.0, 7.0), "still under the crest");
        assertFalse(OceanWave.inWake(new OceanWave.Local(1.0, 0.0), 10.0, 2.0, 7.0), "foam long gone");
        assertFalse(OceanWave.inWake(new OceanWave.Local(8.0, 0.0), 10.0, 9.0, 7.0), "nothing left of it");
        OceanTimeline timeline = new OceanTimeline(10, 10, 40, 14.0, 9.0);
        assertEquals(0.0, OceanWave.frontDistance(timeline, 36.0, 5.0, -1, 0.0), EPSILON);
        assertEquals(18.0, OceanWave.frontDistance(timeline, 36.0, 40.0, -1, 0.0), EPSILON);
        assertEquals(12.0, OceanWave.frontDistance(timeline, 36.0, 400.0, 30, 12.0), EPSILON, "stuck at a wall");
        assertEquals(36.0 * 9.0 / 40.0, OceanWave.frontDistance(timeline, 36.0, 29.0, 30, 12.0), EPSILON,
                "rolling until the stop");
    }

    @Test
    void aWallMustBlockHalfTheMiddleOfTheFront() {
        double[] offsets = OceanWave.middleOffsets(14.0);
        assertTrue(offsets.length >= 3);
        assertEquals(-offsets[offsets.length - 1], offsets[0], EPSILON);
        assertTrue(offsets[offsets.length - 1] <= 14.0 / 6.0 + EPSILON, "only the middle third");
        assertEquals(1, OceanWave.middleOffsets(0.0).length);
        assertEquals(0.0, OceanWave.middleOffsets(Double.NaN)[0], EPSILON);
        assertTrue(OceanWave.stopped(3, 5));
        assertTrue(OceanWave.stopped(2, 4));
        assertFalse(OceanWave.stopped(1, 4));
        assertFalse(OceanWave.stopped(0, 0));
    }

    @Test
    void jetsRingTheCrashTheSameForTheSameSeed() {
        Point[] jets = OceanWave.jetOffsets(42L, 5, 9.0);
        assertEquals(5, jets.length);
        Point[] again = OceanWave.jetOffsets(42L, 5, 9.0);
        for (int index = 0; index < jets.length; index++) {
            double distance = jets[index].length();
            assertTrue(distance >= 9.0 * OceanWave.JET_NEAR - EPSILON && distance <= 9.0 * OceanWave.JET_FAR
                    + EPSILON, "jet " + index + " on the ring");
            assertEquals(jets[index].x(), again[index].x(), EPSILON);
        }
        assertEquals(0, OceanWave.jetOffsets(1L, 0, 9.0).length);
        assertEquals(0, OceanWave.jetOffsets(1L, -3, 9.0).length);
        double unit = OceanWave.unit(7L, 3, -4, 1);
        assertTrue(unit >= 0.0 && unit < 1.0);
        assertEquals(unit, OceanWave.unit(7L, 3, -4, 1), EPSILON);
    }

    @Test
    void noCreatureIsHurtTwiceOnOneTick() {
        TickHits hits = new TickHits();
        assertTrue(hits.first(5, 1));
        assertFalse(hits.first(5, 1));
        assertTrue(hits.first(5, 2));
        assertTrue(hits.hurt(5, 1));
        assertTrue(hits.first(6, 1), "a new tick forgets the last");
        assertFalse(hits.hurt(5, 2));
    }

    // ----------------------------------------------------------------------------------------------- Hands.

    @Test
    void handBytesFollowTheContract() {
        assertEquals(0, HandAction.EMERGE.id());
        assertEquals(11, HandAction.BREAK.id());
        assertEquals(6, HandRole.CAGE.id());
        for (HandAction action : HandAction.values()) {
            assertSame(action, HandAction.byId(action.id()));
        }
        for (HandRole role : HandRole.values()) {
            assertSame(role, HandRole.byId(role.id()));
        }
        assertNull(HandAction.byId(12));
        assertNull(HandRole.byId(-1));
        assertTrue(HandAction.HOLD.loops());
        assertFalse(HandAction.SLAM.loops());
        assertEquals(2, GraspType.TWIN.hands());
        assertEquals(2, GraspType.CLASH.targets());
    }

    @Test
    void aGripHoldsLiftsSlamsAndSinks() {
        GraspScript script = GraspScript.of(GraspType.GRIP, GraspTarget.CREATURE, 24, GraspScript.NO_LIMIT);
        assertEquals(12 + GraspScript.CONTACT_DELAY, script.contactTick());
        int slamEnd = 12 + 7 + 24 + 16 + 10;
        assertEquals(slamEnd, script.releaseTick());
        assertTrue(script.strikes());
        assertEquals(slamEnd + HandAction.SINK.ticks(), script.length());
        assertSame(HandAction.EMERGE, script.phaseAt(0).action());
        assertSame(HandAction.GRAB, script.phaseAt(12).action());
        assertSame(HandAction.HOLD, script.phaseAt(19).action());
        assertSame(HandAction.LIFT, script.phaseAt(43).action());
        assertSame(HandAction.SLAM, script.phaseAt(59).action());
        assertSame(HandAction.SINK, script.phaseAt(slamEnd).action());
        assertNull(script.phaseAt(script.length()));
        assertTrue(script.holding(16));
        assertFalse(script.holding(15));
        assertFalse(script.holding(slamEnd));
        assertEquals(0.0, script.riseAt(40.0, 3.0, 3.2), EPSILON);
        assertEquals(3.0, script.riseAt(59.0, 3.0, 3.2), EPSILON);
        assertEquals(-3.2, script.riseAt(slamEnd, 3.0, 3.2), EPSILON, "the slam drives it down");
        assertEquals(-3.2, script.riseAt(slamEnd + 10, 3.0, 3.2), EPSILON, "a buried hand stays down");
    }

    @Test
    void everyGraspEndsAndLetsGo() {
        for (GraspType type : GraspType.values()) {
            for (GraspTarget target : GraspTarget.values()) {
                GraspScript script = GraspScript.of(type, target, 24, 30);
                assertTrue(script.controlTicks() <= 30, type + " on " + target + " within the limit");
                assertTrue(script.releaseTick() < script.length(), type + " lets go before it ends");
                assertSame(HandAction.SINK, script.phases().get(script.phases().size() - 1).action());
                assertEquals(target.effect(), script.effect(), EPSILON);
            }
        }
    }

    @Test
    void playersAndBossesAreHeldOnlyBriefly() {
        GraspScript player = GraspScript.of(GraspType.GRIP, GraspTarget.PLAYER, 24, 30);
        assertEquals(30, player.controlTicks());
        assertTrue(player.strikes(), "a shortened hold still ends with the slam");
        assertTrue(player.first(HandAction.HOLD).ticks() < 24, "the hold is cut first");
        GraspScript boss = GraspScript.of(GraspType.GRIP, GraspTarget.BOSS, 24, 15);
        assertEquals(15, boss.controlTicks());
        assertFalse(boss.strikes(), "a boss tears free before the slam");
        assertEquals(0.0, boss.effect(), EPSILON);
        GraspScript never = GraspScript.of(GraspType.CRUSHING, GraspTarget.PLAYER, 24, 0);
        assertEquals(0, never.controlTicks());
        GraspScript crushing = GraspScript.of(GraspType.CRUSHING, GraspTarget.CREATURE, 24, GraspScript.NO_LIMIT);
        assertEquals(24 * GraspScript.CRUSH_HOLD_FACTOR, crushing.first(HandAction.HOLD).ticks());
        assertFalse(crushing.strikes());
    }

    @Test
    void aClashSwingsTheHandsTogetherAndBack() {
        GraspScript clash = GraspScript.of(GraspType.CLASH, GraspTarget.CREATURE, 24, GraspScript.NO_LIMIT);
        GraspScript.Phase swing = clash.first(HandAction.CLASH);
        assertNotNull(swing);
        assertEquals(swing.start() + GraspScript.CLASH_CONTACT, clash.releaseTick());
        assertEquals(0.0, clash.clashAt(swing.start() - 1), EPSILON);
        assertEquals(1.0, clash.clashAt(swing.start() + GraspScript.CLASH_CONTACT), EPSILON);
        assertEquals(0.0, clash.clashAt(swing.end()), EPSILON);
        GraspScript rising = GraspScript.of(GraspType.RISING, GraspTarget.CREATURE, 24, GraspScript.NO_LIMIT);
        assertEquals(rising.first(HandAction.LIFT).end(), rising.releaseTick(), "tossed at the top of the lift");
        assertEquals(0.0, rising.clashAt(30), EPSILON);
    }

    @Test
    void graspsRotateClashNearbyCreaturesAndSpareTheBudget() {
        GraspTarget[] targets = {GraspTarget.CREATURE, GraspTarget.CREATURE, GraspTarget.PLAYER, GraspTarget.BOSS,
                GraspTarget.CREATURE};
        double[] x = {0.0, 3.0, 20.0, -20.0, 40.0};
        double[] z = {0.0, 0.0, 0.0, 0.0, 40.0};
        List<GraspPlan.Assignment> plan = GraspPlan.assign(targets, x, z, 0L, 6, 12);
        assertSame(GraspType.CLASH, plan.get(0).type());
        assertEquals(0, plan.get(0).first());
        assertEquals(1, plan.get(0).second());
        assertSame(GraspType.GRIP, plan.get(2).type(), "a boss gets a single grip");
        int clashes = 0;
        for (GraspPlan.Assignment assignment : plan) {
            if (assignment.type() == GraspType.CLASH) {
                clashes++;
            }
        }
        assertEquals(1, clashes);
        assertEquals(4, plan.size());

        List<GraspPlan.Assignment> tight = GraspPlan.assign(targets, x, z, 1L, 6, 1);
        assertEquals(1, tight.size());
        assertEquals(1, tight.get(0).type().hands(), "one hand left: a grip");
        assertEquals(2, GraspPlan.assign(targets, x, z, 3L, 2, 12).stream()
                .mapToInt(assignment -> assignment.type().targets()).sum(), "no more foes than allowed");
        assertTrue(GraspPlan.assign(targets, x, z, 3L, 0, 12).isEmpty());
        assertTrue(GraspPlan.assign(new GraspTarget[0], new double[0], new double[0], 3L, 6, 12).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> GraspPlan.assign(targets, new double[1], z, 0L, 6, 12));
    }

    @Test
    void farCreaturesAreNotClashed() {
        GraspTarget[] targets = {GraspTarget.CREATURE, GraspTarget.CREATURE};
        List<GraspPlan.Assignment> plan = GraspPlan.assign(targets, new double[]{0.0, 30.0},
                new double[]{0.0, 0.0}, 5L, 6, 12);
        assertEquals(2, plan.size());
        for (GraspPlan.Assignment assignment : plan) {
            assertFalse(assignment.type() == GraspType.CLASH);
            assertEquals(-1, assignment.second());
        }
    }

    @Test
    void aFoeLetGoWaitsBeforeItCanBeGrabbedAgain() {
        RegrabTimers timers = new RegrabTimers();
        assertTrue(timers.ready(1, 0));
        timers.release(1, 10, 60);
        assertFalse(timers.ready(1, 69));
        assertTrue(timers.ready(1, 70));
        timers.release(2, 10, 0);
        assertTrue(timers.ready(2, 10));
        for (int id = 100; id < 100 + RegrabTimers.MAX_ENTRIES + 50; id++) {
            timers.release(id, 10, 60);
        }
        assertTrue(timers.size() <= RegrabTimers.MAX_ENTRIES, "bounded");
        timers.release(5000, 100, 60);
        assertFalse(timers.ready(5000, 120), "expired entries make room");
        timers.prune(1000);
        assertEquals(0, timers.size());
    }
}
