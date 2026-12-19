package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The pure side of the cinematic special attacks: view frames, formations, the hit ledger and virtual flights. */
class SpecialAttackMathTest {

    private static final double EPSILON = 1.0e-9;
    private static final SpecialGeometry.Point EYE = new SpecialGeometry.Point(0.0, 65.6, 0.0);
    private static final SpecialGeometry.Point TARGET = new SpecialGeometry.Point(0.0, 64.0, 20.0);

    @Test
    void theViewFrameFollowsTheGamesAngles() {
        SpecialGeometry.Frame south = SpecialGeometry.Frame.of(0.0f, 0.0f);
        assertEquals(1.0, south.forward().z(), EPSILON, "yaw 0 looks south");
        assertEquals(-1.0, south.right().x(), EPSILON, "with west on the right");
        assertEquals(1.0, south.up().y(), EPSILON);
        SpecialGeometry.Frame down = SpecialGeometry.Frame.of(90.0f, 60.0f);
        assertTrue(down.forward().y() < -0.8, "a positive pitch looks down");
        assertTrue(down.forward().x() < -0.4, "yaw 90 looks west");
        assertEquals(1.0, down.up().length(), 1.0e-9);
        SpecialGeometry.Frame broken = SpecialGeometry.Frame.of(Float.NaN, Float.POSITIVE_INFINITY);
        assertTrue(broken.forward().finite() && broken.up().finite());
    }

    @Test
    void everySpecialBelongsToOneLateWeapon() {
        Set<String> weapons = new HashSet<>();
        for (SpecialKind kind : SpecialKind.values()) {
            assertTrue(weapons.add(kind.weaponId()), kind + " shares a weapon");
            RangerRoster.Entry entry = RangerRoster.find(kind.weaponId()).orElseThrow();
            assertTrue(entry.rarity().ordinal() >= RangerRarity.MYTHIC.ordinal(), kind + " is on a late weapon");
            assertEquals(kind, SpecialKind.forWeapon(kind.weaponId()).orElseThrow());
        }
        assertTrue(SpecialKind.forWeapon("bubblewood_bow").isEmpty());
        assertEquals(GateMode.SINGLE, GateMode.JUDGMENT.next(), "modes cycle round");
    }

    @Test
    void gatePortalsOpenBehindOrAboveAndAimWhereTheModeSays() {
        for (GateMode mode : GateMode.values()) {
            List<GateFormation.Portal> portals = GateFormation.plan(mode, EYE, 0.0f, 0.0f, TARGET, 42L);
            assertEquals(GateFormation.count(mode), portals.size(), mode.toString());
            Set<GateForm> forms = new HashSet<>();
            for (GateFormation.Portal portal : portals) {
                assertTrue(portal.centre().finite() && portal.aim().finite(), mode + " finite");
                assertEquals(1.0, portal.facing().length(), 1.0e-9, mode + " facing is a direction");
                assertTrue(portal.fireTick() > portal.openTick(), mode + " a portal fires after it opens");
                if (mode == GateMode.RAIN) {
                    assertTrue(portal.centre().y() > TARGET.y() + 10.0, "rain portals open high over the target");
                    assertTrue(portal.facing().y() < -0.5, "and fire down");
                } else {
                    assertTrue(portal.centre().z() < EYE.z(), mode + " portals open behind the shooter");
                }
                forms.add(portal.form());
            }
            assertTrue(forms.size() >= 2, mode + " looses more than one kind of weapon: " + forms);
            assertEquals(portals, GateFormation.plan(mode, EYE, 0.0f, 0.0f, TARGET, 42L), "steady for its seed");
        }
        List<GateFormation.Portal> single = GateFormation.plan(GateMode.SINGLE, EYE, 0, 0, TARGET, 7L);
        assertTrue(single.stream().allMatch(portal -> portal.aim().equals(TARGET)), "single aims every portal at one");
        List<GateFormation.Portal> judgment = GateFormation.plan(GateMode.JUDGMENT, EYE, 0, 0, TARGET, 7L);
        assertTrue(judgment.stream().allMatch(portal -> portal.openTick() == 0
                && portal.fireTick() == judgment.get(0).fireTick()), "judgment opens and fires all together");
        assertTrue(GateFormation.lastShot(single) > GateFormation.lastShot(judgment), "a single volley takes longer");
    }

    @Test
    void theLedgerLetsEachStrikeHitATargetOnce() {
        HitLedger ledger = new HitLedger();
        assertTrue(ledger.first(1, 77));
        assertFalse(ledger.first(1, 77), "the same strike does not hit twice");
        assertTrue(ledger.first(2, 77), "another strike may");
        assertTrue(ledger.first(1, -5), "negative ids are kept apart");
        assertTrue(ledger.hit(1, 77) && !ledger.hit(3, 77));
        for (int id = 0; id < HitLedger.MAX_ENTRIES; id++) {
            ledger.first(9, id + 1000);
        }
        assertEquals(HitLedger.MAX_ENTRIES, ledger.size(), "bounded");
        assertFalse(ledger.first(10, 1), "a full ledger refuses");
    }

    @Test
    void virtualFlightsMoveFallAndTurnWithoutJumping() {
        VirtualFlight flight = new VirtualFlight(EYE, new SpecialGeometry.Point(0.0, 0.0, 2.0), 0.05);
        SpecialGeometry.Point from = flight.advance();
        assertEquals(EYE, from);
        assertEquals(2.0, flight.position().z(), EPSILON);
        assertTrue(flight.position().y() < EYE.y(), "it falls");
        VirtualFlight homing = new VirtualFlight(EYE, new SpecialGeometry.Point(0.0, 0.0, 1.0), 0.0);
        SpecialGeometry.Point behind = EYE.add(new SpecialGeometry.Point(0.0, 0.0, -10.0));
        homing.steer(behind, Math.toRadians(10.0));
        double turned = Math.toDegrees(Math.acos(homing.velocity().z() / homing.velocity().length()));
        assertEquals(10.0, turned, 1.0e-6, "a target behind is turned to at the allowed rate");
        assertEquals(1.0, homing.velocity().length(), 1.0e-9, "keeping its speed");
        homing.steer(EYE.add(homing.velocity().scale(5.0)), 1.0);
        assertThrows(IllegalArgumentException.class,
                () -> new VirtualFlight(EYE, new SpecialGeometry.Point(Double.NaN, 0, 0), 0.0));
    }

    @Test
    void theCrownRingsTheShootersHeadAndSharesItsTargets() {
        List<SpecialGeometry.Point> cores = CrownFormation.cores(EYE, CrownFormation.CORES, 0.3);
        assertEquals(CrownFormation.CORES, cores.size());
        for (SpecialGeometry.Point core : cores) {
            assertTrue(core.y() > EYE.y() + 2.0, "above the head");
            double across = Math.hypot(core.x() - EYE.x(), core.z() - EYE.z());
            assertTrue(across > 2.0 && across < 5.0, "round it, not on it");
        }
        assertEquals(0, CrownFormation.cores(EYE, -3, 0.0).size());
        assertEquals(CrownFormation.CORES, CrownFormation.cores(EYE, 500, 0.0).size(), "never more than a crown");
        assertEquals(-1, CrownFormation.targetOf(3, 0));
        assertEquals(1, CrownFormation.targetOf(4, 3), "round the targets");
        double first = SpecialGeometry.noise(9L, 1);
        assertEquals(first, SpecialGeometry.noise(9L, 1));
        assertTrue(first >= 0.0 && first < 1.0);
    }
}
