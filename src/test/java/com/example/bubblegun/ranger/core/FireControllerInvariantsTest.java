package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rules of the fire controller that must hold for every one of the fifty weapons whatever the client sends, in
 * any order: the server runs exactly this controller on players' raw inputs, so a broken rule is a dupe, a fire
 * rate exploit or a desync. Inputs are random but seeded, so a failure always repeats.
 */
class FireControllerInvariantsTest {

    private static final int SEEDS_PER_WEAPON = 20;
    private static final int TICKS_PER_RUN = 500;
    /** At most this many inputs reach the controller in one tick (the server's per-tick limit). */
    private static final int MAX_INPUTS_PER_TICK = RangerLimits.MAX_ACTIONS_PER_TICK;
    /** A generator that never jams (its floats are always just below 1). */
    private static final RandomGenerator NEVER_JAMS = () -> -1L;
    private static final int PLENTY = 10_000;

    /** What the server would do with the controller's shots: spend a round from the inventory per shot. */
    private static final class Shooter {
        final RangerWeaponSpec spec;
        final FireController controller;
        int inventory;
        int shots;

        Shooter(RangerWeaponSpec spec, FireController controller, int inventory) {
            this.spec = spec;
            this.controller = controller;
            this.inventory = inventory;
        }

        /** Spends a round per shot like {@code RangerCombat.shoot}; a shot with no round left is a missing one. */
        void settle(List<FireController.Output> out) {
            for (FireController.Output output : out) {
                if (!output.isShot()) {
                    continue;
                }
                if (inventory > 0) {
                    inventory--;
                    shots++;
                } else {
                    controller.roundMissing();
                }
            }
        }
    }

    private static String describe(RangerWeaponSpec spec, long seed, int tick) {
        return spec.id() + " (seed " + seed + ", tick " + tick + ")";
    }

    @Test
    void randomInputsNeverBreakTheMagazineReloadAndJamRules() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (long seed = 0; seed < SEEDS_PER_WEAPON; seed++) {
                SplittableRandom random = new SplittableRandom(seed * 7919L + spec.id().hashCode());
                RandomGenerator jams = random::nextLong;
                // Stored values straight from a stack, broken ones included.
                FireController controller = new FireController(spec, random.nextInt(-2, spec.magazine() + 3),
                        random.nextInt(-1, spec.modes().size() + 2));
                Shooter shooter = new Shooter(spec, controller, random.nextInt(0, 80));
                for (int tick = 0; tick < TICKS_PER_RUN; tick++) {
                    int inputs = random.nextInt(MAX_INPUTS_PER_TICK + 1);
                    for (int i = 0; i <= inputs; i++) {
                        boolean isTick = i == inputs;
                        boolean busy = controller.reloading() || controller.jammed();
                        List<FireController.Output> out = new ArrayList<>();
                        if (isTick) {
                            controller.tick(shooter.inventory, RangerStats.DEFAULT, jams, out);
                        } else {
                            randomInput(controller, shooter, random, jams, out);
                        }
                        String where = describe(spec, seed, tick);
                        if (busy && !isTick) {
                            assertFalse(out.stream().anyMatch(FireController.Output::isShot),
                                    where + ": fired while reloading or jammed");
                        }
                        if (busy && isTick && controller.jammed()) {
                            assertFalse(out.stream().anyMatch(FireController.Output::isShot),
                                    where + ": fired while jammed");
                        }
                        for (FireController.Output output : out) {
                            if (output.event() == RangerEvent.RELOAD_END) {
                                assertTrue(controller.magazine() <= shooter.inventory,
                                        where + ": a reload loaded more rounds than the player carries");
                            }
                        }
                        shooter.settle(out);
                        assertTrue(controller.magazine() >= 0 && controller.magazine() <= controller.magazineSize(),
                                where + ": magazine " + controller.magazine() + " of " + controller.magazineSize());
                        assertTrue(controller.reloadLeft() >= 0 && controller.reloadLeft() <= controller.reloadTotal(),
                                where + ": reload countdown out of range");
                        assertTrue(controller.specialLeft() >= 0, where + ": negative special cooldown");
                        assertTrue(Float.isFinite(controller.bloom()) && controller.bloom() >= 0.0f
                                && controller.bloom() <= spec.bloomMax(), where + ": bloom out of range");
                        assertTrue(controller.charge() >= 0.0f && controller.charge() <= 1.0f,
                                where + ": charge out of range");
                    }
                }
            }
        }
    }

    private static void randomInput(FireController controller, Shooter shooter, SplittableRandom random,
                                     RandomGenerator jams, List<FireController.Output> out) {
        switch (random.nextInt(9)) {
            case 0, 1, 2 -> controller.press(jams, out);
            case 3, 4 -> controller.release(random.nextInt(-5, 80), jams, out);
            case 5 -> controller.reload(shooter.inventory, RangerStats.DEFAULT, out);
            case 6 -> controller.cycleMode(out);
            case 7 -> controller.trySpecial(random.nextFloat() * 3.0f, out);
            default -> {
                // The player drops some rounds or picks some up between two inputs.
                if (random.nextBoolean()) {
                    shooter.inventory = Math.max(0, shooter.inventory - random.nextInt(10));
                } else {
                    shooter.inventory += random.nextInt(10);
                }
            }
        }
    }

    @Test
    void mashingTheTriggerNeverBeatsTheFireInterval() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            for (int mode = 0; mode < spec.modes().size(); mode++) {
                RangerFireMode fireMode = spec.mode(mode);
                if (fireMode == RangerFireMode.BURST || fireMode.charges()) {
                    continue;
                }
                FireController controller = new FireController(spec, spec.magazine(), mode);
                List<FireController.Output> ignored = new ArrayList<>();
                for (int i = 0; i < spec.equipTicks(); i++) {
                    controller.tick(PLENTY, RangerStats.DEFAULT, NEVER_JAMS, ignored);
                }
                // Press and release several times every tick until the magazine runs dry and the reload starts.
                List<FireController.Output> out = new ArrayList<>();
                int ticks = 0;
                while (ticks < TICKS_PER_RUN && !controller.reloading()) {
                    for (int i = 0; i < MAX_INPUTS_PER_TICK / 2; i++) {
                        controller.press(NEVER_JAMS, out);
                        controller.release(0, NEVER_JAMS, out);
                    }
                    controller.tick(PLENTY, RangerStats.DEFAULT, NEVER_JAMS, out);
                    ticks++;
                }
                long shots = out.stream().filter(FireController.Output::isShot).count();
                int interval = spec.intervalFor(fireMode);
                long allowed = ticks / interval + 1L;
                assertTrue(shots <= allowed, spec.id() + " " + fireMode + ": " + shots + " shots in " + ticks
                        + " ticks, at most " + allowed + " allowed by its interval of " + interval);
            }
        }
    }

    @Test
    void aBurstFiresItsCountAndNoMorePerPress() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            if (!spec.hasMode(RangerFireMode.BURST) || spec.magazine() < spec.burstCount() * 2) {
                continue;
            }
            int mode = spec.modes().indexOf(RangerFireMode.BURST);
            FireController controller = new FireController(spec, spec.magazine(), mode);
            List<FireController.Output> ignored = new ArrayList<>();
            for (int i = 0; i < spec.equipTicks(); i++) {
                controller.tick(PLENTY, RangerStats.DEFAULT, NEVER_JAMS, ignored);
            }
            List<FireController.Output> out = new ArrayList<>();
            controller.press(NEVER_JAMS, out);
            int ticks = 0;
            while (controller.bursting() && ticks < TICKS_PER_RUN) {
                // Pressing again mid-burst must not lengthen the running burst.
                controller.press(NEVER_JAMS, out);
                controller.tick(PLENTY, RangerStats.DEFAULT, NEVER_JAMS, out);
                ticks++;
            }
            long burst = out.stream().filter(FireController.Output::isShot).count();
            assertEquals(spec.burstCount(), (int) burst, spec.id() + ": one press, one burst");
            controller.release(0, NEVER_JAMS, out);
            for (int i = 0; i < spec.fireIntervalTicks() + FireController.PRESS_BUFFER_TICKS + 1; i++) {
                controller.tick(PLENTY, RangerStats.DEFAULT, NEVER_JAMS, out);
            }
            long total = out.stream().filter(FireController.Output::isShot).count();
            assertTrue(total <= 2L * spec.burstCount(), spec.id() + ": presses during a burst buy one more at most");
        }
    }

    @Test
    void aBowWithNoArrowsNeverShoots() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            if (!spec.directFeed()) {
                continue;
            }
            FireController controller = new FireController(spec, spec.magazine(), 0);
            List<FireController.Output> out = new ArrayList<>();
            for (int tick = 0; tick < 200; tick++) {
                controller.press(NEVER_JAMS, out);
                controller.tick(0, RangerStats.DEFAULT, NEVER_JAMS, out);
                if (tick % 7 == 6) {
                    controller.release(tick, NEVER_JAMS, out);
                }
            }
            assertFalse(out.stream().anyMatch(FireController.Output::isShot), spec.id() + " shot without arrows");
            assertEquals(0, controller.magazine(), spec.id() + ": an empty quiver shows no arrow");
        }
    }

    @Test
    void aMissingRoundStopsTheBurstAndEmptiesTheMagazine() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            if (spec.directFeed()) {
                continue;
            }
            FireController controller = new FireController(spec, spec.magazine(), 0);
            controller.roundMissing();
            assertEquals(0, controller.magazine(), spec.id());
            assertFalse(controller.bursting(), spec.id());
        }
    }

    @Test
    void theSpecialCooldownHoldsWhateverScaleTheCallerPasses() {
        RangerWeaponSpec spec = RangerSpecs.ALL.stream().filter(RangerWeaponSpec::hasSpecial).findFirst()
                .orElseThrow();
        for (float scale : new float[] {Float.NaN, Float.NEGATIVE_INFINITY, -5.0f, 0.0f, 1.0e9f}) {
            FireController controller = new FireController(spec, spec.magazine(), 0);
            List<FireController.Output> out = new ArrayList<>();
            assertTrue(controller.trySpecial(scale, out), spec.id() + " special with scale " + scale);
            assertTrue(controller.specialTotal() >= 1, "a cooldown of at least one tick, scale " + scale);
            assertFalse(controller.trySpecial(scale, out), "no second special at once, scale " + scale);
        }
    }
}
