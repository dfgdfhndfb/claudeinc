package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a shot sends out. */
class ShotPlanTest {

    private static ShotPlan plan(String weapon, RangerFireMode mode, AmmoKind ammo, float power, boolean charged,
                                 RangerStats stats) {
        return plan(weapon, mode, ammo, power, charged, stats, 0, 0);
    }

    private static ShotPlan plan(String weapon, RangerFireMode mode, AmmoKind ammo, float power, boolean charged,
                                 RangerStats stats, int shotIndex, int barrel) {
        RangerWeaponSpec spec = RangerSpecs.get(weapon);
        return ShotPlan.plan(new ShotPlan.Request(spec, mode, ammo, power, charged, shotIndex, barrel, stats, true,
                false, false, 0.0f), new SplittableRandom(3));
    }

    @Test
    void plainShotIsOneProjectileWithTheWeaponsDamage() {
        ShotPlan plan = plan("soapshot", RangerFireMode.SINGLE, AmmoKind.STANDARD_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT);
        assertEquals(1, plan.projectiles().size());
        ShotPlan.Projectile projectile = plan.projectiles().get(0);
        assertEquals(RangerSpecs.get("soapshot").damage(), projectile.damage(), 1.0e-5f);
        assertEquals(1.0f, projectile.traits().damage(), 0.0f);
        assertTrue(projectile.lifetimeTicks() >= 1 && projectile.lifetimeTicks() <= RangerLimits.MAX_PROJECTILE_LIFETIME);
    }

    @Test
    void spreadModeFansEvenlyAndSharesDamage() {
        RangerWeaponSpec spec = RangerSpecs.get("tri_bubble_rifle");
        ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, RangerFireMode.SPREAD,
                AmmoKind.STANDARD_BUBBLE_AMMO, 1, false, 0, 0, RangerStats.DEFAULT, true, false, false, 0.0f),
                new SplittableRandom(1));
        assertEquals(spec.spreadCount(), plan.projectiles().size());
        assertTrue(plan.projectiles().get(0).yaw() < plan.projectiles().get(4).yaw());
        assertEquals(spec.damage() * RangerWeaponSpec.FAN_TOTAL_SHARE, plan.totalDamage(), 1.0e-3f);
    }

    @Test
    void volleyArrowsConvergeAndAlternateSides() {
        ShotPlan plan = plan("hydra_splitter", RangerFireMode.CHARGED, AmmoKind.FOAM_ARROW, 1, true,
                RangerStats.DEFAULT);
        assertEquals(3, plan.projectiles().size());
        assertFalse(plan.projectiles().get(0).traits().converge());
        assertTrue(plan.projectiles().get(1).traits().converge());
        assertTrue(plan.projectiles().get(1).yaw() > 0.0f);
        assertTrue(plan.projectiles().get(2).yaw() < 0.0f);
    }

    @Test
    void twinBarrelsSitOnTheirSides() {
        assertEquals(-1, plan("double_trouble", RangerFireMode.SINGLE, AmmoKind.STANDARD_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT, 0, 0).projectiles().get(0).side());
        assertEquals(1, plan("double_trouble", RangerFireMode.SINGLE, AmmoKind.STANDARD_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT, 1, 1).projectiles().get(0).side());
    }

    @Test
    void specialAmmoAddsItsTraitsAndTheAttributeScalesIt() {
        RangerStats stats = new RangerStats(1.0f, 0.04f, 1, 1, 1, 1, 0, 0, 2.0f, 1);
        ShotPlan plan = plan("bubble_carbine", RangerFireMode.AUTO, AmmoKind.PIERCING_BUBBLE_AMMO, 1, false, stats);
        ShotPlan.Projectile projectile = plan.projectiles().get(0);
        assertEquals(3, projectile.traits().pierce());
        assertEquals(RangerSpecs.get("bubble_carbine").damage() * 0.9f * 2.0f, projectile.damage(), 1.0e-4f);
    }

    @Test
    void penetrationAddsUp() {
        RangerStats stats = new RangerStats(1, 0.04f, 1, 1, 1, 1, 2, 0, 1, 1);
        ShotPlan plan = plan("pearlshot", RangerFireMode.SINGLE, AmmoKind.PIERCING_BUBBLE_AMMO, 1, false, stats);
        assertEquals(1 + 3 + 2, plan.projectiles().get(0).traits().pierce());
    }

    @Test
    void innateWeaponsIgnoreSpecialAmmo() {
        ShotPlan plan = plan("bubble_harpoon", RangerFireMode.SINGLE, AmmoKind.EXPLOSIVE_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT);
        assertSame(AmmoKind.REINFORCED_BOLT, plan.ammo());
        assertEquals(0.0f, plan.projectiles().get(0).traits().explosionRadius(), 0.0f);
        assertTrue(plan.projectiles().get(0).traits().harpoon());
    }

    @Test
    void ammoTheWeaponCannotTakeCountsAsBasic() {
        ShotPlan plan = plan("soapshot", RangerFireMode.SINGLE, AmmoKind.FOAM_ARROW, 1, false, RangerStats.DEFAULT);
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, plan.ammo());
        ShotPlan nullAmmo = plan("soapshot", RangerFireMode.SINGLE, null, 1, false, RangerStats.DEFAULT);
        assertSame(AmmoKind.STANDARD_BUBBLE_AMMO, nullAmmo.ammo());
    }

    @Test
    void rainbowRoundsCycleTheirElement() {
        Element[] expected = {Element.FROST, Element.EMBER, Element.VENOM, Element.ELECTRIC, Element.FROST};
        for (int shot = 0; shot < expected.length; shot++) {
            ShotPlan plan = plan("soapshot", RangerFireMode.SINGLE, AmmoKind.RAINBOW_AMMO, 1, false,
                    RangerStats.DEFAULT, shot, 0);
            assertEquals(expected[shot], plan.projectiles().get(0).traits().element());
        }
    }

    @Test
    void drawScalesDamageAndOnlyAFullDrawAddsTheBowsTrick() {
        RangerWeaponSpec bow = RangerSpecs.get("celestial_starbow");
        ShotPlan full = plan("celestial_starbow", RangerFireMode.CHARGED, AmmoKind.FOAM_ARROW, 1, true,
                RangerStats.DEFAULT);
        ShotPlan weak = plan("celestial_starbow", RangerFireMode.CHARGED, AmmoKind.FOAM_ARROW, bow.minCharge(), true,
                RangerStats.DEFAULT);
        assertEquals(bow.damage(), full.projectiles().get(0).damage(), 1.0e-4f);
        assertEquals(bow.damage() * bow.chargeFloor(), weak.projectiles().get(0).damage(), 1.0e-4f);
        assertTrue(full.fullCharge());
        assertEquals(3, full.projectiles().get(0).traits().starfall());
        assertEquals(ProjectileVisual.STAR, full.projectiles().get(0).visual());
        assertEquals(0, weak.projectiles().get(0).traits().starfall());
        assertTrue(full.projectiles().get(0).speed() > weak.projectiles().get(0).speed());
    }

    @Test
    void brokenPowerCountsAsFull() {
        ShotPlan plan = plan("bubblewood_bow", RangerFireMode.CHARGED, AmmoKind.FOAM_ARROW, Float.NaN, true,
                RangerStats.DEFAULT);
        assertTrue(plan.fullCharge());
        assertTrue(Float.isFinite(plan.projectiles().get(0).damage()));
    }

    @Test
    void barrageStaysWithinThePerShotLimit() {
        ShotPlan single = plan("soapshot", RangerFireMode.SINGLE, AmmoKind.BUBBLE_BARRAGE_AMMO, 1, false,
                RangerStats.DEFAULT);
        assertEquals(8, single.projectiles().size());
        assertEquals(ProjectileVisual.MINI_BUBBLE, single.projectiles().get(0).visual());
        assertEquals(0, single.projectiles().get(0).traits().barrage());
        RangerWeaponSpec tri = RangerSpecs.get("tri_bubble_rifle");
        ShotPlan fan = ShotPlan.plan(new ShotPlan.Request(tri, RangerFireMode.SPREAD, AmmoKind.BUBBLE_BARRAGE_AMMO,
                1, false, 0, 0, RangerStats.DEFAULT, false, true, true, 99.0f), new SplittableRandom(5));
        assertTrue(fan.projectiles().size() <= RangerLimits.MAX_PROJECTILES_PER_SHOT);
        float roundDamage = tri.damage() * tri.spreadDamageShare() * 5;
        assertEquals(roundDamage * 8 * 0.18f, fan.totalDamage(), roundDamage * 0.02f);
    }

    @Test
    void budgetCoversTheShotsSplits() {
        ShotPlan plan = plan("draconic_cataclysm", RangerFireMode.SINGLE, AmmoKind.RECURSIVE_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT);
        SplitBudget budget = plan.newBudget();
        // The bolt's own split into eight is stronger than the recursive charge's, so it is the one kept.
        assertEquals(8, budget.remaining());
        assertEquals(1, budget.maxGeneration());
        assertEquals(0, plan("soapshot", RangerFireMode.SINGLE, AmmoKind.STANDARD_BUBBLE_AMMO, 1, false,
                RangerStats.DEFAULT).newBudget().remaining());
    }

    @Test
    void chargeMultiplierHandlesEdges() {
        RangerWeaponSpec rail = RangerSpecs.get("bubble_rail");
        assertEquals(1.0f, ShotPlan.chargeMultiplier(rail, true, 0.2f), 0.0f);
        RangerWeaponSpec bow = RangerSpecs.get("bubblewood_bow");
        assertEquals(1.0f, ShotPlan.chargeMultiplier(bow, false, 0.0f), 0.0f);
        assertEquals(bow.chargeFloor(), ShotPlan.chargeMultiplier(bow, true, 0.0f), 1.0e-6f);
        assertEquals(1.0f, ShotPlan.chargeMultiplier(bow, true, 1.0f), 1.0e-6f);
    }
}
