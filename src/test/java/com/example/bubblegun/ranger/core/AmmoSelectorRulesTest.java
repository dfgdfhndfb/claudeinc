package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which round a weapon fires, over every weapon and every stored pick (a stack may carry any id, from another
 * weapon or a command): never one the weapon cannot take, never a special charge the player did not pick, and the
 * ammunition switch never gets stuck.
 */
class AmmoSelectorRulesTest {

    private static final ToIntFunction<AmmoKind> NONE = kind -> 0;
    private static final ToIntFunction<AmmoKind> EVERYTHING = kind -> 64;

    private static List<AmmoKind> picks() {
        List<AmmoKind> picks = new ArrayList<>(List.of(AmmoKind.values()));
        picks.add(null);
        return picks;
    }

    @Test
    void theRoundFiredAlwaysFitsTheWeapon() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (AmmoKind picked : picks()) {
                for (boolean creative : new boolean[] {false, true}) {
                    AmmoKind fired = AmmoSelector.effective(spec, picked, EVERYTHING, creative);
                    assertTrue(fired != null && fired.fits(spec),
                            spec.id() + " with " + picked + " fires " + fired);
                }
            }
        }
    }

    @Test
    void aChargeThatRanOutFallsBackToTheBasicRoundNotToAnotherCharge() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            AmmoKind base = AmmoKind.base(spec.category());
            for (AmmoKind picked : AmmoKind.values()) {
                // The player has every kind but the picked one.
                AmmoKind fired = AmmoSelector.effective(spec, picked, kind -> kind == picked ? 0 : 64, false);
                if (picked != base) {
                    assertSame(base, fired, spec.id() + " picked " + picked.id());
                }
            }
        }
    }

    @Test
    void withNoRoundsAtAllNothingIsFiredOutsideCreative() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (AmmoKind picked : picks()) {
                assertNull(AmmoSelector.effective(spec, picked, NONE, false), spec.id() + " with " + picked);
            }
        }
    }

    @Test
    void theSwitchVisitsEveryCompatibleKindAndComesBack() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            List<AmmoKind> compatible = AmmoSelector.compatible(spec);
            Set<AmmoKind> seen = new HashSet<>();
            AmmoKind current = null;
            for (int step = 0; step < compatible.size(); step++) {
                current = AmmoSelector.next(spec, current, EVERYTHING, false);
                assertTrue(current.fits(spec), spec.id() + " switched to " + current.id());
                seen.add(current);
            }
            assertEquals(compatible.size(), seen.size(), spec.id() + " skipped a kind");
            assertSame(compatible.get(0), AmmoSelector.next(spec, current, EVERYTHING, false),
                    spec.id() + ": the switch goes round");
        }
    }

    @Test
    void theSwitchOnlyStopsAtKindsThePlayerHas() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            List<AmmoKind> compatible = AmmoSelector.compatible(spec);
            Map<AmmoKind, Integer> carried = new EnumMap<>(AmmoKind.class);
            // Every other compatible kind.
            for (int i = 0; i < compatible.size(); i += 2) {
                carried.put(compatible.get(i), 5);
            }
            AmmoKind current = null;
            for (int step = 0; step < compatible.size() * 2; step++) {
                current = AmmoSelector.next(spec, current, kind -> carried.getOrDefault(kind, 0), false);
                assertTrue(carried.containsKey(current), spec.id() + " stopped at " + current.id());
            }
        }
    }

    @Test
    void theSwitchNeverLandsOnAKindTheWeaponCannotTakeEvenFromAStrangePick() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (AmmoKind picked : picks()) {
                for (ToIntFunction<AmmoKind> carried : List.of(NONE, EVERYTHING)) {
                    AmmoKind next = AmmoSelector.next(spec, picked, carried, false);
                    assertTrue(next.fits(spec), spec.id() + " from " + picked + " to " + next.id());
                }
            }
        }
    }
}
