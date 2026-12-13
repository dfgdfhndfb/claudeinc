package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Attributes, recoil, ammunition choice and the weapons' own counters. */
class RangerMechanicsTest {

    @Test
    void statsAreCleanedOnTheWayIn() {
        RangerStats broken = new RangerStats(Float.NaN, Float.POSITIVE_INFINITY, 0.0f, -2.0f, 0.0f, Float.NaN, -3,
                5.0f, Float.NaN, -1.0f);
        assertEquals(1.0f, broken.rangedDamage(), 0.0f);
        assertEquals(RangerStats.BASE_CRIT_CHANCE, broken.critChance(), 0.0f);
        assertEquals(0.25f, broken.velocity(), 0.0f);
        assertEquals(0.1f, broken.reloadSpeed(), 0.0f);
        assertEquals(0.1f, broken.drawSpeed(), 0.0f);
        assertEquals(1.0f, broken.accuracy(), 0.0f);
        assertEquals(0, broken.penetration());
        assertEquals(RangerStats.MAX_AMMO_EFFICIENCY, broken.ammoEfficiency(), 0.0f);
        assertEquals(1.0f, broken.specialAmmoDamage(), 0.0f);
        assertEquals(0.0f, broken.chargedShotDamage(), 0.0f);
        assertEquals(1, RangerStats.DEFAULT.reloadTicks(0));
        assertEquals(1, RangerStats.DEFAULT.reloadTicks(-50));
        assertEquals(400, broken.reloadTicks(40));
    }

    @Test
    void recoilStaysComfortable() {
        RecoilProfile wild = RecoilProfile.SNIPER.scaled(100.0f);
        assertEquals(RecoilProfile.MAX_PITCH_KICK, wild.pitchKick(), 0.0f);
        assertTrue(wild.shake() <= 1.0f);
        assertEquals(RecoilProfile.PISTOL, RecoilProfile.PISTOL.scaled(Float.NaN));
        assertEquals(0.0f, RecoilProfile.PISTOL.scaled(-1.0f).pitchKick(), 0.0f);
        assertEquals(RecoilProfile.BOW.pitchKick(), RecoilProfile.BOW.pitchFor(false, 1.0f), 0.0f);
        assertEquals(RecoilProfile.BOW.pitchKick() * RecoilProfile.BOW.chargedScale(),
                RecoilProfile.BOW.pitchFor(true, 1.0f), 1.0e-6f);
        assertEquals(RecoilProfile.BOW.pitchKick(), RecoilProfile.BOW.pitchFor(true, Float.NaN), 1.0e-6f);
        assertTrue(RecoilProfile.SNIPER.scaled(1.4f).pitchFor(true, 1.0f) <= RecoilProfile.MAX_PITCH_KICK);
        assertEquals(0.0f, RecoilProfile.RIFLE.withEnergyPulse(Float.NaN).energyPulse(), 0.0f);
        assertEquals(1.0f, RecoilProfile.RIFLE.withEnergyPulse(9.0f).energyPulse(), 0.0f);
        assertThrows(IllegalArgumentException.class,
                () -> new RecoilProfile(Float.NaN, 0, 0, 0, 100, 10, 0, 0, 1));
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            assertTrue(spec.recoil().pitchFor(true, 1.0f) <= RecoilProfile.MAX_PITCH_KICK, spec.id());
        }
    }

    @Test
    void ammoSelectionFallsBackToBasicAndNeverSpendsUnpickedCharges() {
        RangerWeaponSpec rifle = RangerSpecs.get("bubble_carbine");
        Map<AmmoKind, Integer> bag = new EnumMap<>(AmmoKind.class);
        bag.put(AmmoKind.FROST_BUBBLE_AMMO, 5);
        assertNull(AmmoSelector.effective(rifle, null, k -> bag.getOrDefault(k, 0), false),
                "only an unpicked special charge: nothing to fire");
        assertSame(AmmoKind.FROST_BUBBLE_AMMO,
                AmmoSelector.effective(rifle, AmmoKind.FROST_BUBBLE_AMMO, k -> bag.getOrDefault(k, 0), false));
        bag.put(AmmoKind.STANDARD_BUBBLE_AMMO, 10);
        bag.put(AmmoKind.FROST_BUBBLE_AMMO, 0);
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO,
                AmmoSelector.effective(rifle, AmmoKind.FROST_BUBBLE_AMMO, k -> bag.getOrDefault(k, 0), false));
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO,
                AmmoSelector.effective(rifle, AmmoKind.FOAM_ARROW, k -> bag.getOrDefault(k, 0), false),
                "a kind the rifle cannot take is ignored");
        assertSame(AmmoKind.GRAVITY_BUBBLE_AMMO.fits(rifle) ? AmmoKind.GRAVITY_BUBBLE_AMMO
                        : AmmoKind.STANDARD_BUBBLE_AMMO,
                AmmoSelector.effective(rifle, AmmoKind.GRAVITY_BUBBLE_AMMO, k -> 0, true));
    }

    @Test
    void ammoSwitchCyclesThroughWhatThePlayerHas() {
        RangerWeaponSpec rifle = RangerSpecs.get("bubble_carbine");
        Map<AmmoKind, Integer> bag = new EnumMap<>(AmmoKind.class);
        bag.put(AmmoKind.STANDARD_BUBBLE_AMMO, 10);
        bag.put(AmmoKind.EMBER_BUBBLE_AMMO, 3);
        bag.put(AmmoKind.HOMING_BUBBLE_AMMO, 2);
        bag.put(AmmoKind.PHANTOM_AMMO, 9);
        AmmoKind first = AmmoSelector.next(rifle, AmmoKind.STANDARD_BUBBLE_AMMO, k -> bag.getOrDefault(k, 0), false);
        assertSame(AmmoKind.EMBER_BUBBLE_AMMO, first);
        AmmoKind second = AmmoSelector.next(rifle, first, k -> bag.getOrDefault(k, 0), false);
        assertSame(AmmoKind.HOMING_BUBBLE_AMMO, second, "phantom rounds do not fit a rifle");
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, AmmoSelector.next(rifle, second, k -> bag.getOrDefault(k, 0),
                false));
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, AmmoSelector.next(rifle, null, k -> 0, false));
        RangerWeaponSpec harpoon = RangerSpecs.get("bubble_harpoon");
        assertSame(AmmoKind.REINFORCED_BOLT, AmmoSelector.next(harpoon, AmmoKind.REINFORCED_BOLT, k -> 50, true));
    }

    @Test
    void chaosFollowsItsWeights() {
        SplittableRandom random = new SplittableRandom(11);
        Map<ChaosEffect, Integer> counts = new EnumMap<>(ChaosEffect.class);
        int rolls = 20_000;
        for (int i = 0; i < rolls; i++) {
            counts.merge(ChaosEffect.roll(random), 1, Integer::sum);
        }
        float total = 0.0f;
        for (ChaosEffect effect : ChaosEffect.values()) {
            float share = counts.getOrDefault(effect, 0) / (float) rolls;
            assertEquals(effect.chance(), share, 0.02f, effect.name());
            total += effect.chance();
        }
        assertEquals(1.0f, total, 1.0e-5f);
        assertEquals(2, ChaosEffect.VOLLEY.extraProjectiles());
    }

    @Test
    void revolverChambersGoRound() {
        assertEquals(0, RevolverChambers.chamber(0));
        assertEquals(5, RevolverChambers.chamber(-1));
        assertEquals(1, RevolverChambers.chamber(7));
        assertSame(ProjectileTraits.NONE, RevolverChambers.traits(6));
        assertEquals(2, RevolverChambers.traits(1).bounces());
        assertTrue(RevolverChambers.traits(2).sticky());
        assertEquals(Element.FROST, RevolverChambers.traits(4).element());
        assertEquals(Element.ELECTRIC, RevolverChambers.traits(-1).element());
    }

    @Test
    void hitStreaksCountExpireAndStayBounded() {
        HitStreaks<UUID> streaks = new HitStreaks<>(40);
        UUID target = UUID.randomUUID();
        assertEquals(1, streaks.hit(target, 0));
        assertEquals(2, streaks.hit(target, 30));
        assertEquals(2, streaks.count(target, 60));
        assertEquals(0, streaks.count(target, 71));
        assertEquals(1, streaks.hit(target, 100), "a new streak after a pause");
        for (int i = 0; i < HitStreaks.MAX_TARGETS * 3; i++) {
            streaks.hit(UUID.randomUUID(), 100 + i);
        }
        assertTrue(streaks.size() <= HitStreaks.MAX_TARGETS);
        streaks.prune(100_000);
        assertEquals(0, streaks.size());
        assertEquals(1, new HitStreaks<String>(0).hit("x", 5));
    }

    @Test
    void draconicEnergyFillsBoostsAndDrains() {
        DraconicEnergy energy = new DraconicEnergy();
        assertFalse(energy.activate());
        for (int i = 0; i < 100; i++) {
            energy.hit();
        }
        assertEquals(1.0f, energy.gauge(), 0.0f);
        assertTrue(energy.ready());
        assertTrue(energy.activate());
        assertTrue(energy.boosted());
        energy.hit();
        for (int i = 0; i < DraconicEnergy.BOOST_TICKS / 2; i++) {
            energy.tick();
        }
        assertEquals(0.5f, energy.gauge(), 1.0e-6f);
        for (int i = 0; i < DraconicEnergy.BOOST_TICKS; i++) {
            energy.tick();
        }
        assertFalse(energy.boosted());
        assertEquals(0.0f, energy.gauge(), 0.0f);
        energy.hit();
        energy.reset();
        assertEquals(0.0f, energy.gauge(), 0.0f);
    }

    @Test
    void enumLookupsAreSafe() {
        assertNull(RangerFireMode.byIndex(-1));
        assertNull(RangerFireMode.byIndex(RangerFireMode.values().length));
        assertNull(CritterKind.byIndex(99));
        assertNull(FieldKind.byIndex(-3));
        assertEquals(Element.NONE, Element.byIndex(1234));
        assertEquals(ProjectileVisual.BUBBLE, ProjectileVisual.byIndex(-1));
        assertEquals(Element.FROST, Element.rainbowCycle(Integer.MIN_VALUE));
        for (CritterKind kind : CritterKind.values()) {
            assertTrue(kind.lifetimeTicks() > 0 && kind.attacks() > 0 && kind.speed() > 0.0, kind.id());
        }
        for (FieldKind kind : FieldKind.values()) {
            assertTrue(kind.radius() > 0.0f && kind.durationTicks() > 0 && kind.pulseTicks() > 0, kind.id());
        }
    }
}
