package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every weapon has a valid spec, and the progression holds. */
class RangerSpecsTest {

    /** Weapons whose design gives them a special attack. */
    private static final Set<String> WITH_SPECIAL = Set.of("draconic_annihilator", "bubble_singularity_bow",
            "draconic_cataclysm", "sovereign_handcannon", "draconic_assault", "chaotic_bubble_rifle",
            "draconic_obliterator", "bubble_singularity_cannon", "divine_tidebreaker");

    @Test
    void everyRosterWeaponHasExactlyOneSpecInRosterOrder() {
        assertEquals(51, RangerRoster.ALL.size());
        assertEquals(RangerRoster.ALL.size(), RangerSpecs.ALL.size());
        for (int i = 0; i < RangerRoster.ALL.size(); i++) {
            RangerRoster.Entry entry = RangerRoster.ALL.get(i);
            RangerWeaponSpec spec = RangerSpecs.ALL.get(i);
            assertEquals(entry.id(), spec.id());
            assertEquals(entry.category(), spec.category());
            assertEquals(entry.stage(), spec.stage());
            assertEquals(entry.rarity(), spec.rarity());
            assertEquals(spec, RangerSpecs.get(entry.id()));
        }
    }

    @Test
    void tenWeaponsPerCategory() {
        for (WeaponCategory category : WeaponCategory.values()) {
            // Bows have one more: the legendary Divine Tidebreaker, beyond the line of ten.
            int expected = category == WeaponCategory.BOW ? 11 : 10;
            assertEquals(expected, (int) RangerSpecs.ALL.stream().filter(spec -> spec.category() == category)
                    .count(), category.id());
        }
    }

    @Test
    void everySpecIsSane() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            String id = spec.id();
            assertTrue(spec.damage() > 0.0f && Float.isFinite(spec.damage()), id);
            assertTrue(spec.durability() > 0, id);
            assertTrue(spec.fireIntervalTicks() >= 1 && spec.autoIntervalTicks() >= 1, id);
            assertTrue(spec.lifetimeTicks() >= 1 && spec.lifetimeTicks() <= RangerLimits.MAX_PROJECTILE_LIFETIME,
                    id);
            assertFalse(spec.modes().isEmpty(), id);
            assertTrue(spec.recoil().pitchKick() <= RecoilProfile.MAX_PITCH_KICK, id);
            if (spec.category() == WeaponCategory.BOW) {
                assertTrue(spec.directFeed(), id + " should feed arrows straight from the inventory");
                assertEquals(List.of(RangerFireMode.CHARGED), spec.modes());
            } else {
                assertTrue(spec.magazine() >= 1 && spec.reloadTicks() >= 1, id);
            }
            if (spec.charges()) {
                assertTrue(spec.chargeTicks() >= 1, id);
            }
            if (spec.category() == WeaponCategory.SNIPER) {
                assertTrue(spec.scope().scoped(), id + " should have a real scope");
                assertTrue(spec.pierce() >= 1 || spec.traits().pierce() >= 1, id + " should pierce");
            }
        }
    }

    @Test
    void specialAttacksMatchTheDesign() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            assertEquals(WITH_SPECIAL.contains(spec.id()), spec.hasSpecial(), spec.id());
        }
    }

    @Test
    void sniperScopesAreAllDifferent() {
        Set<ScopeType> scopes = new HashSet<>();
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            if (spec.category() == WeaponCategory.SNIPER) {
                assertTrue(scopes.add(spec.scope()), spec.id() + " shares its scope");
            }
        }
        assertEquals(10, scopes.size());
    }

    @Test
    void innateWeaponsAreTheHarpoonAndTheBeastLauncher() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            boolean innate = spec.id().equals("bubble_harpoon") || spec.id().equals("bubble_beast_launcher");
            assertEquals(innate ? AmmoPolicy.INNATE : AmmoPolicy.ANY, spec.ammoPolicy(), spec.id());
        }
    }

    @Test
    void everyWeaponIsWithinItsStageDps() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            float dps = DpsEstimator.dps(spec);
            float target = RangerSpecs.stageDps(spec.stage());
            assertTrue(Math.abs(dps / target - 1.0f) <= RangerSpecs.DPS_TOLERANCE,
                    spec.id() + " deals " + dps + " per second, stage " + spec.stage() + " wants " + target);
        }
    }

    @Test
    void dpsGrowsStageByStageInEveryCategory() {
        for (WeaponCategory category : WeaponCategory.values()) {
            float previousStageMax = 0.0f;
            for (int stage = 1; stage <= 5; stage++) {
                float min = Float.MAX_VALUE;
                float max = 0.0f;
                for (RangerWeaponSpec spec : RangerSpecs.ALL) {
                    if (spec.category() == category && spec.stage() == stage) {
                        float dps = DpsEstimator.dps(spec);
                        min = Math.min(min, dps);
                        max = Math.max(max, dps);
                    }
                }
                assertTrue(max > 0.0f, category + " has no weapon at stage " + stage);
                assertTrue(min > previousStageMax, category + " stage " + stage + " is not stronger than the last");
                previousStageMax = max;
            }
        }
    }

    @Test
    void otherModesStayNearTheDefault() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            float base = DpsEstimator.dps(spec);
            for (int mode = 1; mode < spec.modes().size(); mode++) {
                float ratio = DpsEstimator.dps(spec, mode) / base;
                assertTrue(ratio >= 0.4f && ratio <= 1.6f, spec.id() + " mode " + spec.mode(mode) + " is " + ratio);
            }
        }
    }

    @Test
    void categoriesKeepTheirCharacter() {
        for (int stage = 1; stage <= 5; stage++) {
            float sniperHit = maxDamage(WeaponCategory.SNIPER, stage);
            float rifleHit = maxDamage(WeaponCategory.RIFLE, stage);
            float pistolInterval = minInterval(WeaponCategory.PISTOL, stage);
            float sniperInterval = minInterval(WeaponCategory.SNIPER, stage);
            assertTrue(sniperHit > rifleHit * 3.0f, "snipers hit far harder than rifles at stage " + stage);
            assertTrue(pistolInterval < sniperInterval, "pistols fire faster than snipers at stage " + stage);
        }
    }

    private static float maxDamage(WeaponCategory category, int stage) {
        return (float) RangerSpecs.ALL.stream().filter(s -> s.category() == category && s.stage() == stage)
                .mapToDouble(RangerWeaponSpec::damage).max().orElse(0.0);
    }

    private static float minInterval(WeaponCategory category, int stage) {
        return (float) RangerSpecs.ALL.stream().filter(s -> s.category() == category && s.stage() == stage)
                .mapToInt(RangerWeaponSpec::fireIntervalTicks).min().orElse(Integer.MAX_VALUE);
    }

    @Test
    void unknownWeaponsAreRejected() {
        assertFalse(RangerSpecs.find("no_such_weapon").isPresent());
        assertFalse(RangerSpecs.find(null).isPresent());
        assertThrows(IllegalArgumentException.class, () -> RangerSpecs.get("no_such_weapon"));
        assertThrows(IllegalArgumentException.class, () -> RangerWeaponSpec.builder("no_such_weapon"));
    }

    @Test
    void builderRejectsBrokenNumbers() {
        assertThrows(IllegalArgumentException.class, () -> RangerWeaponSpec.builder("soapshot").build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("soapshot").damage(Float.NaN).build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("soapshot").damage(2.0f).fireInterval(0).build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("soapshot").damage(2.0f).modes().build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("soapshot").damage(2.0f).magazine(0, 10).build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("bubblewood_bow").damage(2.0f).modes(RangerFireMode.AUTO).build());
        assertThrows(IllegalArgumentException.class,
                () -> RangerWeaponSpec.builder("soapshot").damage(2.0f).jam(0.5f).build());
        assertThrows(IllegalArgumentException.class, () -> RangerWeaponSpec.builder("soapshot").damage(2.0f)
                .modes(RangerFireMode.SINGLE, RangerFireMode.SINGLE).build());
    }

    @Test
    void modeLookupFallsBackToTheFirst() {
        RangerWeaponSpec spec = RangerSpecs.get("tri_bubble_rifle");
        assertEquals(RangerFireMode.SINGLE, spec.mode(-1));
        assertEquals(RangerFireMode.SINGLE, spec.mode(99));
        assertEquals(RangerFireMode.SPREAD, spec.mode(2));
        assertEquals(RangerFireMode.AUTO, RangerSpecs.get("foamstorm").mode(1));
        assertEquals(3, RangerSpecs.get("foamstorm").intervalFor(RangerFireMode.AUTO));
        assertEquals(8, RangerSpecs.get("foamstorm").intervalFor(RangerFireMode.BURST));
    }
}
