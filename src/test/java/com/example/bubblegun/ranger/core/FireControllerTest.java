package com.example.bubblegun.ranger.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The trigger, magazine, reload, charge and jam state machine. */
class FireControllerTest {

    /** A generator that never jams (its floats are always just below 1). */
    private static final RandomGenerator NEVER = () -> -1L;
    /** A generator that always jams (its floats are always 0). */
    private static final RandomGenerator ALWAYS = () -> 0L;
    private static final int PLENTY = 1000;

    private final List<FireController.Output> out = new ArrayList<>();

    private static FireController ready(RangerWeaponSpec spec, int magazine, int mode) {
        return ready(spec, magazine, mode, PLENTY);
    }

    /** A controller past its equip time, the player having {@code reserve} rounds all along. */
    private static FireController ready(RangerWeaponSpec spec, int magazine, int mode, int reserve) {
        FireController controller = new FireController(spec, magazine, mode);
        List<FireController.Output> ignored = new ArrayList<>();
        for (int i = 0; i < spec.equipTicks(); i++) {
            controller.tick(reserve, RangerStats.DEFAULT, NEVER, ignored);
        }
        return controller;
    }

    private void ticks(FireController controller, int count, int reserve) {
        for (int i = 0; i < count; i++) {
            controller.tick(reserve, RangerStats.DEFAULT, NEVER, out);
        }
    }

    private int shots() {
        return (int) out.stream().filter(FireController.Output::isShot).count();
    }

    private boolean saw(RangerEvent event) {
        return out.stream().anyMatch(output -> output.event() == event);
    }

    @Test
    void cannotFireWhileBeingDrawn() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = new FireController(spec, spec.magazine(), 0);
        controller.press(NEVER, out);
        assertEquals(0, shots());
        ticks(controller, spec.equipTicks() + 1, PLENTY);
        assertEquals(0, shots(), "a press long before the weapon is ready is forgotten");
        controller.release(0, NEVER, out);
        controller.press(NEVER, out);
        assertEquals(1, shots());
    }

    @Test
    void singleShotFiresOncePerPressAndWaitsItsInterval() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.press(NEVER, out);
        assertEquals(1, shots());
        assertEquals(spec.magazine() - 1, controller.magazine());
        ticks(controller, 20, PLENTY);
        assertEquals(1, shots(), "holding the trigger does not fire again");
        controller.release(0, NEVER, out);
        controller.press(NEVER, out);
        assertEquals(2, shots());
        ticks(controller, spec.fireIntervalTicks() - 2, PLENTY);
        controller.release(0, NEVER, out);
        controller.press(NEVER, out);
        assertEquals(2, shots(), "too soon after the last shot");
        ticks(controller, 2, PLENTY);
        assertEquals(2, shots(), "a press fires at the start of a tick, which does not count towards the wait");
        ticks(controller, 1, PLENTY);
        assertEquals(3, shots(), "the early press fires as soon as the weapon is ready");
    }

    @Test
    void emptyMagazineClicksAndReloadsByItself() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = new FireController(spec, 0, 0);
        ticks(controller, spec.equipTicks(), PLENTY);
        assertTrue(controller.reloading());
        assertTrue(saw(RangerEvent.RELOAD_START));
        assertEquals(1, out.stream().filter(o -> o.event() == RangerEvent.RELOAD_START).findFirst().orElseThrow()
                .variant(), "a reload from empty");
        ticks(controller, spec.reloadTicks(), PLENTY);
        assertTrue(saw(RangerEvent.RELOAD_END));
        assertEquals(spec.magazine(), controller.magazine());
    }

    @Test
    void reloadLoadsNoMoreThanThePlayerHas() {
        RangerWeaponSpec spec = RangerSpecs.get("bubble_carbine");
        FireController controller = ready(spec, 0, 0);
        ticks(controller, spec.reloadTicks() + 2, 7);
        assertEquals(7, controller.magazine());
        out.clear();
        controller.reload(7, RangerStats.DEFAULT, out);
        assertTrue(saw(RangerEvent.EMPTY), "nothing more to load");
        assertFalse(controller.reloading());
    }

    @Test
    void noAmmoMeansNoReloadAndAClick() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = ready(spec, 0, 0, 0);
        ticks(controller, 5, 0);
        assertFalse(controller.reloading());
        controller.press(NEVER, out);
        assertTrue(saw(RangerEvent.EMPTY));
        assertEquals(0, shots());
    }

    @Test
    void reloadSpeedShortensTheReload() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = ready(spec, 1, 0);
        RangerStats fast = new RangerStats(1, 0.04f, 1, 2.0f, 1, 1, 0, 0, 1, 1);
        controller.reload(PLENTY, fast, out);
        assertEquals(Math.round(spec.reloadTicks() / 2.0f), controller.reloadTotal());
    }

    @Test
    void burstFiresItsCountAtItsInterval() {
        RangerWeaponSpec spec = RangerSpecs.get("foamstorm");
        FireController controller = ready(spec, spec.magazine(), 0);
        assertEquals(RangerFireMode.BURST, controller.mode());
        controller.press(NEVER, out);
        controller.release(0, NEVER, out);
        assertEquals(1, shots());
        ticks(controller, (spec.burstCount() - 1) * spec.burstIntervalTicks(), PLENTY);
        assertEquals(spec.burstCount(), shots());
        ticks(controller, 20, PLENTY);
        assertEquals(spec.burstCount(), shots(), "one burst per press");
    }

    @Test
    void burstWithNoIntervalFiresTogetherFromBothBarrels() {
        RangerWeaponSpec spec = RangerSpecs.get("twinshot_crossbow");
        FireController controller = ready(spec, spec.magazine(), 1);
        assertEquals(RangerFireMode.BURST, controller.mode());
        controller.press(NEVER, out);
        assertEquals(2, shots());
        assertEquals(0, out.get(0).variant());
        assertEquals(1, out.get(1).variant());
        assertEquals(0, controller.magazine());
    }

    @Test
    void automaticFireRunsWhileHeld() {
        RangerWeaponSpec spec = RangerSpecs.get("bubble_carbine");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.press(NEVER, out);
        // The press fires at once, at the start of a tick; that tick does not count towards the interval.
        ticks(controller, spec.autoIntervalTicks() * 4, PLENTY);
        assertEquals(4, shots());
        ticks(controller, 1, PLENTY);
        assertEquals(5, shots());
        controller.release(0, NEVER, out);
        ticks(controller, 20, PLENTY);
        assertEquals(5, shots());
    }

    @Test
    void bowDrawsFiresAndCancels() {
        RangerWeaponSpec spec = RangerSpecs.get("bubblewood_bow");
        FireController controller = ready(spec, 0, 0);
        assertEquals(1, controller.magazine());
        controller.press(NEVER, out);
        assertTrue(saw(RangerEvent.DRAW_START));
        ticks(controller, spec.chargeTicks(), PLENTY);
        assertTrue(saw(RangerEvent.CHARGE_FULL));
        assertEquals(1.0f, controller.charge(), 1.0e-6f);
        controller.release(0, NEVER, out);
        FireController.Output shot = out.stream().filter(FireController.Output::isShot).findFirst().orElseThrow();
        assertEquals(RangerEvent.FIRE_CHARGED, shot.event());
        assertEquals(1.0f, shot.power(), 1.0e-6f);
        out.clear();
        ticks(controller, spec.fireIntervalTicks(), PLENTY);
        controller.press(NEVER, out);
        ticks(controller, 1, PLENTY);
        controller.release(0, NEVER, out);
        assertTrue(saw(RangerEvent.CHARGE_CANCEL), "a barely drawn bow does not fire");
        assertEquals(0, shots());
    }

    @Test
    void bowWithoutArrowsClicks() {
        RangerWeaponSpec spec = RangerSpecs.get("bubblewood_bow");
        FireController controller = ready(spec, 0, 0);
        ticks(controller, 1, 0);
        assertEquals(0, controller.magazine());
        controller.press(NEVER, out);
        assertTrue(saw(RangerEvent.EMPTY));
        assertFalse(controller.charging());
    }

    @Test
    void drawSpeedAndTheClientsShorterDrawAreHonoured() {
        RangerWeaponSpec spec = RangerSpecs.get("bubblewood_bow");
        FireController controller = ready(spec, 0, 0);
        RangerStats quick = new RangerStats(1, 0.04f, 1, 1, 2.0f, 1, 0, 0, 1, 1);
        controller.press(NEVER, out);
        for (int i = 0; i < spec.chargeTicks() / 2; i++) {
            controller.tick(PLENTY, quick, NEVER, out);
        }
        assertEquals(1.0f, controller.charge(), 1.0e-6f, "twice the draw speed: full in half the time");
        controller.release(spec.chargeTicks() / 4, NEVER, out);
        FireController.Output shot = out.stream().filter(FireController.Output::isShot).findFirst().orElseThrow();
        assertEquals(0.5f, shot.power(), 1.0e-4f);
    }

    @Test
    void railNeedsAFullCharge() {
        RangerWeaponSpec spec = RangerSpecs.get("bubble_rail");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.press(NEVER, out);
        ticks(controller, spec.chargeTicks() - 2, PLENTY);
        controller.release(0, NEVER, out);
        assertTrue(saw(RangerEvent.CHARGE_CANCEL));
        assertEquals(spec.magazine(), controller.magazine(), "a cancelled charge keeps its round");
    }

    @Test
    void jamsStopTheWeaponUntilReloaded() {
        RangerWeaponSpec spec = RangerSpecs.get("foam_repeater");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.press(ALWAYS, out);
        assertTrue(saw(RangerEvent.JAM));
        assertTrue(controller.jammed());
        out.clear();
        controller.release(0, NEVER, out);
        ticks(controller, 30, PLENTY);
        controller.press(NEVER, out);
        assertEquals(0, shots());
        assertTrue(saw(RangerEvent.JAM));
        controller.reload(PLENTY, RangerStats.DEFAULT, out);
        ticks(controller, spec.reloadTicks(), PLENTY);
        assertFalse(controller.jammed());
        assertEquals(spec.magazine(), controller.magazine());
    }

    @Test
    void modeSwitchWrapsAndCancelsACharge() {
        RangerWeaponSpec spec = RangerSpecs.get("sovereign_handcannon");
        FireController controller = ready(spec, spec.magazine(), 1);
        assertEquals(RangerFireMode.CHARGED, controller.mode());
        controller.press(NEVER, out);
        ticks(controller, 5, PLENTY);
        controller.cycleMode(out);
        assertTrue(saw(RangerEvent.CHARGE_CANCEL));
        assertEquals(0, controller.modeIndex());
        assertFalse(controller.charging());
        FireController single = ready(RangerSpecs.get("soapshot"), 12, 0);
        out.clear();
        single.cycleMode(out);
        assertTrue(out.isEmpty(), "a weapon with one mode has nothing to switch");
    }

    @Test
    void specialHasItsCooldown() {
        RangerWeaponSpec spec = RangerSpecs.get("chaotic_bubble_rifle");
        FireController controller = ready(spec, spec.magazine(), 0);
        assertTrue(controller.trySpecial(1.0f, out));
        assertFalse(controller.trySpecial(1.0f, out));
        assertEquals(spec.specialCooldownTicks(), controller.specialLeft());
        ticks(controller, spec.specialCooldownTicks(), PLENTY);
        assertTrue(controller.trySpecial(0.5f, out));
        assertEquals(spec.specialCooldownTicks() / 2, controller.specialTotal());
        assertFalse(ready(RangerSpecs.get("soapshot"), 12, 0).trySpecial(1.0f, out), "no special at all");
        assertTrue(ready(spec, spec.magazine(), 0).trySpecial(Float.NaN, out), "a broken scale counts as 1");
    }

    @Test
    void storedStateIsClamped() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        assertEquals(spec.magazine(), new FireController(spec, 9999, 0).magazine());
        assertEquals(0, new FireController(spec, -5, 0).magazine());
        assertEquals(0, new FireController(spec, 3, 42).modeIndex());
        assertEquals(0, new FireController(spec, 3, -1).modeIndex());
    }

    @Test
    void bloomBuildsUnderFireAndFades() {
        RangerWeaponSpec spec = RangerSpecs.get("bubble_carbine");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.press(NEVER, out);
        ticks(controller, spec.autoIntervalTicks() * 10, PLENTY);
        assertTrue(controller.bloom() > 0.0f);
        assertTrue(controller.bloom() <= spec.bloomMax());
        controller.release(0, NEVER, out);
        ticks(controller, 200, PLENTY);
        assertEquals(0.0f, controller.bloom(), 1.0e-6f);
    }

    @Test
    void pressedShotsKeepTheFullInterval() {
        RangerWeaponSpec spec = RangerSpecs.get("pearlshot");
        FireController controller = ready(spec, spec.magazine(), 0);
        int firstShotTick = -1;
        int secondShotTick = -1;
        for (int tick = 0; tick < 100 && secondShotTick < 0; tick++) {
            // As on the server: input at the start of a tick, the weapon at its end.
            controller.release(0, NEVER, out);
            controller.press(NEVER, out);
            controller.tick(PLENTY, RangerStats.DEFAULT, NEVER, out);
            if (shots() == 1 && firstShotTick < 0) {
                firstShotTick = tick;
            } else if (shots() == 2) {
                secondShotTick = tick;
            }
        }
        assertEquals(spec.fireIntervalTicks(), secondShotTick - firstShotTick);
    }

    @Test
    void restoredStateSurvivesDrawingAgain() {
        RangerWeaponSpec spec = RangerSpecs.get("chaotic_bubble_rifle");
        FireController first = ready(spec, spec.magazine(), 0);
        assertTrue(first.trySpecial(1.0f, out));
        ticks(first, 100, PLENTY);
        FireController drawn = new FireController(spec, first.magazine(), first.modeIndex());
        drawn.restore(40, first.specialLeft(), first.specialTotal(), true);
        assertEquals(first.specialLeft(), drawn.specialLeft(), "switching slots does not reset the special");
        assertTrue(drawn.jammed(), "nor clear a jam");
        assertEquals(40, drawn.cooldownLeft(), "nor skip the wait before the next shot");
        out.clear();
        assertFalse(drawn.trySpecial(1.0f, out));
        FireController quick = new FireController(spec, spec.magazine(), 0);
        quick.restore(1, -5, 0, false);
        assertEquals(spec.equipTicks(), quick.cooldownLeft(), "the equip time still applies when longer");
        assertEquals(0, quick.specialLeft());
        assertEquals(1, quick.specialTotal());
    }

    @Test
    void missingRoundForcesAReload() {
        RangerWeaponSpec spec = RangerSpecs.get("soapshot");
        FireController controller = ready(spec, spec.magazine(), 0);
        controller.roundMissing();
        assertEquals(0, controller.magazine());
        ticks(controller, 1, PLENTY);
        assertTrue(controller.reloading());
    }

    @Test
    void seededRunsAgree() {
        RangerWeaponSpec spec = RangerSpecs.get("foamstorm_ar");
        List<FireController.Output> first = run(spec, new SplittableRandom(7));
        List<FireController.Output> second = run(spec, new SplittableRandom(7));
        assertEquals(first, second);
    }

    private static List<FireController.Output> run(RangerWeaponSpec spec, RandomGenerator random) {
        List<FireController.Output> outputs = new ArrayList<>();
        FireController controller = new FireController(spec, spec.magazine(), 1);
        for (int tick = 0; tick < 2000; tick++) {
            if (tick % 50 == 0) {
                controller.press(random, outputs);
            }
            if (tick % 50 == 30) {
                controller.release(0, random, outputs);
            }
            controller.tick(PLENTY, RangerStats.DEFAULT, random, outputs);
            if (controller.jammed()) {
                controller.reload(PLENTY, RangerStats.DEFAULT, outputs);
            }
        }
        return outputs;
    }
}
