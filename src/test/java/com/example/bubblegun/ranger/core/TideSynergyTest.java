package com.example.bubblegun.ranger.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** The capped hooks other systems may change the Divine Tidebreaker's arrows through. */
class TideSynergyTest {

    /** An augment that changes nothing (each instance its own). */
    private static final class Unchanged implements TideSynergy.Augment {
        @Override
        public ProjectileTraits augment(TideChargeStages.Arrow arrow, ProjectileTraits traits) {
            return traits;
        }
    }

    @Test
    void withNothingRegisteredTheArrowIsTheBows() {
        ProjectileTraits own = ProjectileTraits.builder().pierce(2, 0.1f).build();
        assertFalse(TideSynergy.active());
        assertSame(own, TideSynergy.augment(TideChargeStages.Arrow.TIDE_ARROW, own));
    }

    @Test
    void augmentsAreCappedAndLimited() {
        ProjectileTraits own = ProjectileTraits.builder().explosion(2.0f, 0.5f).build();
        TideSynergy.Augment greedy = (arrow, traits) -> traits.toBuilder().damage(5.0f).scale(4.0f)
                .hitSplit(30, 0.5f, 3).build();
        List<TideSynergy.Augment> registered = new ArrayList<>();
        try {
            assertTrue(TideSynergy.register(greedy));
            registered.add(greedy);
            assertFalse(TideSynergy.register(greedy), "once");
            ProjectileTraits boosted = TideSynergy.augment(TideChargeStages.Arrow.PRISMATIC_TIDE, own);
            assertEquals(TideSynergy.MAX_DAMAGE_BOOST, boosted.damage(), 1.0e-6f);
            assertEquals(TideSynergy.MAX_SCALE_BOOST, boosted.scale(), 1.0e-6f);
            assertEquals(1 + TideSynergy.MAX_EXTRA_PROJECTILES, boosted.shotCap());
            for (int index = 1; index < TideSynergy.MAX_AUGMENTS; index++) {
                TideSynergy.Augment other = new Unchanged();
                assertTrue(TideSynergy.register(other));
                registered.add(other);
            }
            assertFalse(TideSynergy.register(new Unchanged()), "never more than the limit");
        } finally {
            registered.forEach(TideSynergy::unregister);
        }
        assertFalse(TideSynergy.active());
    }

    @Test
    void fusionBoostsStayWithinReach() {
        assertEquals(1.0f, TideSynergy.fusionBoost(0.2f), 1.0e-6f);
        assertEquals(1.2f, TideSynergy.fusionBoost(1.2f), 1.0e-6f);
        assertEquals(TideSynergy.MAX_DAMAGE_BOOST, TideSynergy.fusionBoost(40.0f), 1.0e-6f);
        assertEquals(1.0f, TideSynergy.fusionBoost(Float.NaN), 1.0e-6f);
    }
}
