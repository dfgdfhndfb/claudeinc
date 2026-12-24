package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The numbers the server's critters and fields run on: a field's pulse divides its age (0 would crash the server
 * tick), creatures that bite again keep the ten-tick rule, nothing lives forever, and unknown indices from the
 * network fall back safely.
 */
class CritterAndFieldRulesTest {

    @Test
    void everyFieldPulsesAndEnds() {
        for (FieldKind kind : FieldKind.values()) {
            assertTrue(kind.pulseTicks() >= 1, kind.id() + ": pulse of " + kind.pulseTicks() + " ticks");
            assertTrue(kind.durationTicks() >= 1 && kind.durationTicks() <= RangerLimits.MAX_PROJECTILE_LIFETIME,
                    kind.id() + ": lasts " + kind.durationTicks() + " ticks");
            assertTrue(kind.radius() > 0.0f && Float.isFinite(kind.radius()), kind.id() + ": radius");
        }
    }

    @Test
    void crittersThatBiteAgainWaitTheRehitTime() {
        for (CritterKind kind : CritterKind.values()) {
            if (kind.attacks() > 1 && kind.movement() != CritterKind.Movement.HOVER) {
                assertTrue(kind.attackIntervalTicks() >= RangerLimits.REHIT_TICKS,
                        kind.id() + " bites every " + kind.attackIntervalTicks() + " ticks");
            }
        }
    }

    @Test
    void everyCritterCanFinishItsAttacksAndThenPops() {
        for (CritterKind kind : CritterKind.values()) {
            assertTrue(kind.attacks() >= 1, kind.id() + " never attacks");
            assertTrue(kind.lifetimeTicks() >= 1 && kind.lifetimeTicks() <= RangerLimits.MAX_PROJECTILE_LIFETIME,
                    kind.id() + " lives " + kind.lifetimeTicks() + " ticks");
            int busy = (kind.attacks() - 1) * Math.max(kind.attackIntervalTicks(), RangerLimits.REHIT_TICKS);
            assertTrue(busy < kind.lifetimeTicks(), kind.id() + " cannot fit its " + kind.attacks()
                    + " attacks in its life");
            assertTrue(kind.attackShare() > 0.0f && kind.attackShare() <= 1.0f, kind.id() + ": attack share");
            assertTrue(kind.speed() > 0.0 && kind.speed() < 2.0, kind.id() + ": speed " + kind.speed());
        }
    }

    @Test
    void unknownIndicesFromTheNetworkAreSafe() {
        assertNull(CritterKind.byIndex(-1));
        assertNull(CritterKind.byIndex(CritterKind.values().length));
        assertNull(CritterKind.byIndex(Integer.MIN_VALUE));
        assertNull(FieldKind.byIndex(FieldKind.values().length));
        assertEquals(Element.NONE, Element.byIndex(Integer.MAX_VALUE));
        assertEquals(ProjectileVisual.BUBBLE, ProjectileVisual.byIndex(-7));
        assertNull(RangerAction.byIndex(RangerAction.values().length));
        assertNull(RangerAction.byIndex(-1));
    }
}
