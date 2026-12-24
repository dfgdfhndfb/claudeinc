package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ammunition table and which weapons take what. */
class AmmoKindTest {

    @Test
    void thirtyOneKindsFourBasicTwentySevenSpecial() {
        assertEquals(31, AmmoKind.values().length);
        assertEquals(4, (int) java.util.Arrays.stream(AmmoKind.values()).filter(kind -> !kind.isSpecial()).count());
        Set<String> ids = new HashSet<>();
        for (AmmoKind kind : AmmoKind.values()) {
            assertTrue(ids.add(kind.id()), "duplicate id " + kind.id());
            assertEquals(kind, AmmoKind.byId(kind.id()).orElseThrow());
            assertFalse(kind.categories().isEmpty(), kind.id());
        }
    }

    @Test
    void basicRoundsBelongToTheirCategories() {
        assertSame(AmmoKind.FOAM_ARROW, AmmoKind.base(WeaponCategory.BOW));
        assertSame(AmmoKind.REINFORCED_BOLT, AmmoKind.base(WeaponCategory.CROSSBOW));
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, AmmoKind.base(WeaponCategory.PISTOL));
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, AmmoKind.base(WeaponCategory.RIFLE));
        assertSame(AmmoKind.DENSE_PEARL_ROUND, AmmoKind.base(WeaponCategory.SNIPER));
        assertFalse(AmmoKind.FOAM_ARROW.fits(WeaponCategory.RIFLE));
        assertFalse(AmmoKind.DENSE_PEARL_ROUND.fits(WeaponCategory.BOW));
    }

    @Test
    void compatibilityFollowsTheDesignTable() {
        Map<AmmoKind, Set<WeaponCategory>> expected = Map.of(
                AmmoKind.BOUNCING_BUBBLE_AMMO, EnumSet.of(WeaponCategory.PISTOL, WeaponCategory.RIFLE,
                        WeaponCategory.CROSSBOW),
                AmmoKind.PIERCING_BUBBLE_AMMO, EnumSet.of(WeaponCategory.BOW, WeaponCategory.CROSSBOW,
                        WeaponCategory.RIFLE, WeaponCategory.SNIPER),
                AmmoKind.GRAVITY_BUBBLE_AMMO, EnumSet.of(WeaponCategory.CROSSBOW, WeaponCategory.SNIPER),
                AmmoKind.FOAM_HOUND_AMMO, EnumSet.of(WeaponCategory.CROSSBOW, WeaponCategory.RIFLE),
                AmmoKind.MIMIC_PROJECTILE_AMMO, EnumSet.of(WeaponCategory.PISTOL, WeaponCategory.CROSSBOW),
                AmmoKind.BUBBLE_ARSENAL_AMMO, EnumSet.of(WeaponCategory.RIFLE, WeaponCategory.SNIPER,
                        WeaponCategory.CROSSBOW),
                AmmoKind.RAINBOW_AMMO, EnumSet.allOf(WeaponCategory.class),
                AmmoKind.FROST_BUBBLE_AMMO, EnumSet.allOf(WeaponCategory.class));
        expected.forEach((kind, categories) -> assertEquals(categories, kind.categories(), kind.id()));
    }

    @Test
    void innateWeaponsTakeNoSpecialCharges() {
        RangerWeaponSpec harpoon = RangerSpecs.get("bubble_harpoon");
        assertTrue(AmmoKind.REINFORCED_BOLT.fits(harpoon));
        assertFalse(AmmoKind.FROST_BUBBLE_AMMO.fits(harpoon));
        assertEquals(List.of(AmmoKind.REINFORCED_BOLT), AmmoSelector.compatible(harpoon));
        RangerWeaponSpec chainReaper = RangerSpecs.get("chain_reaper");
        assertTrue(AmmoKind.FROST_BUBBLE_AMMO.fits(chainReaper));
        assertFalse(AmmoKind.HOMING_BUBBLE_AMMO.fits(chainReaper));
    }

    @Test
    void unknownIdsAndIndicesAreEmpty() {
        assertFalse(AmmoKind.byId("").isPresent());
        assertFalse(AmmoKind.byId(null).isPresent());
        assertFalse(AmmoKind.byId("FROST_BUBBLE_AMMO").isPresent());
        assertNull(AmmoKind.byIndex(-1));
        assertNull(AmmoKind.byIndex(31));
        assertSame(AmmoKind.FOAM_ARROW, AmmoKind.byIndex(0));
    }

    @Test
    void recursiveAmmoMakesAtMostSevenProjectilesPerShot() {
        ProjectileTraits traits = AmmoKind.RECURSIVE_BUBBLE_AMMO.traits();
        assertEquals(6, traits.extraProjectileDemand());
        assertEquals(2, traits.splitGenerations());
        SplitBudget budget = SplitBudget.forTraits(traits);
        int made = 1;
        int generationOne = budget.grant(1, 2);
        made += generationOne;
        for (int i = 0; i < generationOne; i++) {
            made += budget.grant(2, 2);
        }
        assertEquals(0, budget.grant(3, 2), "no third generation");
        assertEquals(7, made);
    }

    @Test
    void everySpecialFitsSomeWeapon() {
        for (AmmoKind kind : AmmoKind.values()) {
            assertTrue(RangerSpecs.ALL.stream().anyMatch(kind::fits), kind.id() + " fits nothing");
        }
    }
}
