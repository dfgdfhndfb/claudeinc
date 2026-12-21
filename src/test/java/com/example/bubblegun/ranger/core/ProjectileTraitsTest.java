package com.example.bubblegun.ranger.core;

import com.example.bubblegun.ranger.core.ProjectileTraits.CritterSpawn;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Composing traits and building them safely. */
class ProjectileTraitsTest {

    @Test
    void mergeMultipliesAddsAndKeepsTheStronger() {
        ProjectileTraits weapon = ProjectileTraits.builder().damage(1.2f).pierce(1, 0.1f).bounces(1)
                .element(Element.FROST).field(new FieldSpawn(FieldKind.FROST_ZONE, 3.0f, 80, 0.0f)).build();
        ProjectileTraits ammo = ProjectileTraits.builder().damage(0.5f).pierce(3, 0.0f).bounces(3)
                .critBonus(0.1f).field(new FieldSpawn(FieldKind.RIFT, 1.5f, 20, 0.1f))
                .field(new FieldSpawn(FieldKind.FROST_ZONE, 4.0f, 80, 0.0f)).build();
        ProjectileTraits merged = weapon.merge(ammo);
        assertEquals(0.6f, merged.damage(), 1.0e-6f);
        assertEquals(4, merged.pierce());
        assertEquals(0.1f, merged.pierceFalloff(), 1.0e-6f);
        assertEquals(3, merged.bounces());
        assertEquals(Element.FROST, merged.element(), "NONE does not replace an element");
        assertEquals(2, merged.fields().size());
        assertEquals(4.0f, merged.fields().stream().filter(f -> f.kind() == FieldKind.FROST_ZONE).findFirst()
                .orElseThrow().radius(), 0.0f);
        assertSame(weapon, weapon.merge(ProjectileTraits.NONE));
        assertSame(ammo, ProjectileTraits.NONE.merge(ammo));
    }

    @Test
    void mergeNeverOverflowsPierce() {
        ProjectileTraits a = ProjectileTraits.builder().pierce(Integer.MAX_VALUE, 0.0f).build();
        assertEquals(Integer.MAX_VALUE, a.merge(a).pierce());
    }

    @Test
    void childrenDropWhatWouldMultiply() {
        ProjectileTraits traits = ProjectileTraits.builder().element(Element.EMBER).hitSplit(2, 0.5f, 2)
                .flightSplit(5, 0.4f, 20.0f, 5).starfall(3, 0.3f).innerShots(1, 0.6f).miniBubbles(4, 0.25f)
                .critter(new CritterSpawn(CritterKind.BEE, 1, 0)).field(FieldSpawn.of(FieldKind.RIFT, 0.1f))
                .portalDive().harpoon().converge().scale(2.0f).build();
        ProjectileTraits children = traits.forChildren();
        assertEquals(Element.EMBER, children.element());
        assertTrue(children.hitSplit() != null);
        assertNull(children.flightSplit());
        assertEquals(0, children.starfall());
        assertEquals(0, children.innerShots());
        assertEquals(0, children.miniBubbles());
        assertTrue(children.critters().isEmpty());
        assertTrue(children.fields().isEmpty());
        assertFalse(children.portalDive() || children.harpoon() || children.converge());
        assertEquals(1.0f, children.scale(), 0.0f);
    }

    @Test
    void demandCountsSplitsInFlightAndOnHits() {
        ProjectileTraits flightThenHit = ProjectileTraits.builder().flightSplit(5, 0.4f, 20.0f, 5)
                .hitSplit(3, 0.4f, 1).build();
        assertEquals(5 * (1 + 3), flightThenHit.extraProjectileDemand());
        assertEquals(2, flightThenHit.splitGenerations());
        assertEquals(0, ProjectileTraits.NONE.extraProjectileDemand());
        assertEquals(0, ProjectileTraits.NONE.splitGenerations());
        ProjectileTraits explosive = ProjectileTraits.builder().hitSplit(1000, 0.1f, 3).build();
        assertTrue(explosive.extraProjectileDemand() > 0, "a huge demand does not overflow");
    }

    @Test
    void builderRejectsBrokenValues() {
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().damage(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().damage(-1.0f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().pierce(1, 1.0f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().explosion(0.0f, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().explosion(2.0f, 50.0f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().sticky(0));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().barrage(1, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().hitSplit(2, 0.5f, 0));
        assertThrows(IllegalArgumentException.class,
                () -> ProjectileTraits.builder().flightSplit(5, 0.4f, 20.0f, 0));
        assertThrows(IllegalArgumentException.class, () -> new FieldSpawn(FieldKind.RIFT, -1.0f, 20, 0.1f));
        assertThrows(IllegalArgumentException.class, () -> new CritterSpawn(CritterKind.BEE, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().homing(0.0f, 10.0f, 30.0f));
        assertEquals(180.0f, ProjectileTraits.builder().homing(5.0f, 10.0f, 999.0f).build().homingCone(), 0.0f);
        assertEquals(1.0f, ProjectileTraits.builder().critBonus(7.0f).build().critBonus(), 0.0f);
    }

    @Test
    void crittersInFlightAreRecognised() {
        assertTrue(AmmoKind.HYDRA_BURST_AMMO.traits().turnsIntoCritters());
        assertFalse(AmmoKind.BUBBLE_BEE_AMMO.traits().turnsIntoCritters());
    }

    @Test
    void onlyTheShotItselfDigsACrater() {
        ProjectileTraits shot = ProjectileTraits.builder().crater(3.0f).soak(5.0f).build();
        assertEquals(3.0f, shot.crater(), 0.0f);
        assertEquals(0.0f, shot.forChildren().crater(), 0.0f, "splits do not dig");
        assertEquals(2.0f, shot.forChildren().soak(), 1.0e-6f, "but still soak");
        assertEquals(3.0f, ProjectileTraits.builder().crater(1.0f).build().merge(shot).crater(), 0.0f);
        assertEquals(0.0f, ProjectileTraits.NONE.crater(), 0.0f);
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().crater(-1.0f));
        assertThrows(IllegalArgumentException.class, () -> ProjectileTraits.builder().crater(Float.NaN));
    }

    @Test
    void theTidebreakerDigsASmallCrater() {
        ProjectileTraits charged = RangerSpecs.find("divine_tidebreaker").orElseThrow().fullChargeTraits();
        assertTrue(charged.crater() > 0.0f && charged.crater() <= 4.0f, "a small crater, was " + charged.crater());
    }
}
