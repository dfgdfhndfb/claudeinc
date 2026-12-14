package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Limits every planned shot keeps, checked over every weapon, every ammunition it takes, every fire mode, charged
 * or not, and extreme attributes: what the server spawns per shot stays bounded and never carries NaN into the
 * world.
 */
class ShotPlanInvariantsTest {

    private static final float FLOAT_MAX = Float.MAX_VALUE;
    /** Attributes from nothing to absurd, broken ones included (the stats clean them on the way in). */
    private static final List<RangerStats> STATS = List.of(
            RangerStats.DEFAULT,
            new RangerStats(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0, 0.0f, 0.0f, 0.0f),
            new RangerStats(FLOAT_MAX, FLOAT_MAX, FLOAT_MAX, FLOAT_MAX, FLOAT_MAX, FLOAT_MAX, Integer.MAX_VALUE,
                    FLOAT_MAX, FLOAT_MAX, FLOAT_MAX),
            new RangerStats(Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, -5, Float.NaN,
                    Float.NaN, Float.POSITIVE_INFINITY));
    private static final float[] POWERS = {0.0f, 0.5f, 1.0f, Float.NaN};

    /** One planned shot and how it was asked for, for messages. */
    private record Planned(String what, ShotPlan plan) {
    }

    private static void forEveryShot(Consumer<Planned> check) {
        SplittableRandom random = new SplittableRandom(42);
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            List<AmmoKind> ammo = new ArrayList<>(AmmoSelector.compatible(spec));
            for (RangerFireMode mode : spec.modes()) {
                for (AmmoKind kind : ammo) {
                    for (boolean charged : new boolean[] {false, true}) {
                        for (float power : POWERS) {
                            for (RangerStats stats : STATS) {
                                ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, mode, kind, power, charged,
                                        random.nextInt(), random.nextInt(2), stats, random.nextBoolean(),
                                        random.nextBoolean(), random.nextBoolean(), random.nextFloat() * 20.0f),
                                        random::nextLong);
                                check.accept(new Planned(spec.id() + "/" + kind.id() + "/" + mode + "/charged="
                                        + charged + "/power=" + power, plan));
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyShotIsOneToTwelveSaneProjectiles() {
        forEveryShot(shot -> {
            List<ShotPlan.Projectile> projectiles = shot.plan().projectiles();
            assertFalse(projectiles.isEmpty(), shot.what() + ": no projectile");
            assertTrue(projectiles.size() <= RangerLimits.MAX_PROJECTILES_PER_SHOT,
                    shot.what() + ": " + projectiles.size() + " projectiles");
            for (ShotPlan.Projectile projectile : projectiles) {
                assertTrue(Float.isFinite(projectile.damage()) && projectile.damage() >= 0.0f,
                        shot.what() + ": damage " + projectile.damage());
                assertTrue(Float.isFinite(projectile.speed()) && projectile.speed() > 0.0f,
                        shot.what() + ": speed " + projectile.speed());
                assertTrue(Float.isFinite(projectile.yaw()) && Float.isFinite(projectile.pitch()),
                        shot.what() + ": broken angles");
                assertTrue(Float.isFinite(projectile.gravity()) && projectile.gravity() >= 0.0f,
                        shot.what() + ": gravity " + projectile.gravity());
                assertTrue(Float.isFinite(projectile.scale()) && projectile.scale() > 0.0f,
                        shot.what() + ": scale " + projectile.scale());
                assertTrue(projectile.lifetimeTicks() >= 1
                                && projectile.lifetimeTicks() <= RangerLimits.MAX_PROJECTILE_LIFETIME,
                        shot.what() + ": lifetime " + projectile.lifetimeTicks());
            }
            float power = shot.plan().power();
            assertTrue(power >= 0.0f && power <= 1.0f, shot.what() + ": power " + power);
        });
    }

    @Test
    void everyShotsSplitsStayWithinTheGlobalLimits() {
        forEveryShot(shot -> {
            SplitBudget budget = shot.plan().newBudget();
            assertTrue(budget.remaining() <= RangerLimits.MAX_EXTRA_PROJECTILES,
                    shot.what() + ": budget " + budget.remaining());
            assertTrue(budget.maxGeneration() <= RangerLimits.MAX_SPLIT_GENERATIONS,
                    shot.what() + ": generations " + budget.maxGeneration());
        });
    }

    @Test
    void noShotMakesMoreCrittersOrFieldsThanAPlayerMayKeep() {
        // Past the limit the oldest pop: a shot making more than the limit would pop its own creatures at once.
        forEveryShot(shot -> {
            int critters = 0;
            int fields = 0;
            for (ShotPlan.Projectile projectile : shot.plan().projectiles()) {
                for (ProjectileTraits.CritterSpawn critter : projectile.traits().critters()) {
                    critters += critter.count();
                }
                fields += projectile.traits().fields().size();
            }
            assertTrue(critters <= RangerLimits.MAX_CRITTERS, shot.what() + ": " + critters + " critters");
            assertTrue(fields <= RangerLimits.MAX_FIELDS, shot.what() + ": " + fields + " fields");
        });
    }

    @Test
    void basicRoundsAddNothingOfASpecialCharge() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            AmmoKind base = AmmoKind.base(spec.category());
            ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, spec.mode(0), base, 1.0f, false, 1, 0,
                    RangerStats.DEFAULT, false, false, false, 0.0f), new SplittableRandom(1)::nextLong);
            ProjectileTraits own = spec.traits().merge(spec.modeTraits(spec.mode(0)));
            for (ShotPlan.Projectile projectile : plan.projectiles()) {
                assertEquals(own.critters().size(), projectile.traits().critters().size(), spec.id());
                assertEquals(own.fields().size(), projectile.traits().fields().size(), spec.id());
            }
        }
    }

    @Test
    void childrenOfAnyShotCarryNothingThatMultiplies() {
        forEveryShot(shot -> {
            for (ShotPlan.Projectile projectile : shot.plan().projectiles()) {
                ProjectileTraits children = projectile.traits().forChildren();
                assertTrue(children.critters().isEmpty(), shot.what() + ": children hatch critters");
                assertTrue(children.fields().isEmpty(), shot.what() + ": children open fields");
                assertEquals(0, children.starfall(), shot.what() + ": children call stars");
                assertEquals(0, children.innerShots(), shot.what() + ": children release shots");
                assertEquals(0, children.miniBubbles(), shot.what() + ": children release mini bubbles");
                assertEquals(0, children.barrage(), shot.what() + ": children burst into barrages");
                assertTrue(children.flightSplit() == null, shot.what() + ": children split in flight");
                assertFalse(children.portalDive() || children.harpoon(), shot.what() + ": children keep tricks");
            }
        });
    }

    @Test
    void aSharedBudgetNeverGrantsMoreThanItHolds() {
        forEveryShot(shot -> {
            SplitBudget budget = shot.plan().newBudget();
            int start = budget.remaining();
            int granted = 0;
            for (int generation = 0; generation <= RangerLimits.MAX_SPLIT_GENERATIONS + 1; generation++) {
                for (int ask = 0; ask < 10; ask++) {
                    granted += budget.grant(generation, 3);
                    granted += budget.grantExtra(2);
                }
            }
            assertTrue(granted <= start, shot.what() + ": granted " + granted + " of " + start);
            assertEquals(0, budget.grant(RangerLimits.MAX_SPLIT_GENERATIONS + 1, 1),
                    shot.what() + ": a generation past the limit");
        });
    }
}
