package com.example.bubblegun.ranger.core;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Sustained damage per second of a ranger weapon, measured by running its real {@link FireController} and
 * {@link ShotPlan} for a while with the trigger worked as fast as the weapon allows (bows drawn to full and loosed,
 * single shots clicked every tick, reloads as they come), with plenty of basic ammunition, no bonuses, and every
 * projectile hitting. Weapon mechanics on top (splits, fields, critters, chains) are not counted: this is the
 * baseline the progression is balanced on.
 */
public final class DpsEstimator {

    /** How long the weapon is fired, ticks: long enough for several reload cycles of every weapon. */
    public static final int SIMULATED_TICKS = 20 * 60;
    private static final int RESERVE = 100_000;
    private static final long SEED = 0x5EED_B0B_1EL;

    private DpsEstimator() {
    }

    /** Sustained damage per second in the weapon's default (first) mode. */
    public static float dps(RangerWeaponSpec spec) {
        return dps(spec, 0);
    }

    /** Sustained damage per second in the mode at {@code modeIndex}. */
    public static float dps(RangerWeaponSpec spec, int modeIndex) {
        SplittableRandom random = new SplittableRandom(SEED);
        FireController controller = new FireController(spec, spec.magazine(), modeIndex);
        RangerFireMode mode = controller.mode();
        List<FireController.Output> out = new ArrayList<>();
        double damage = 0.0;
        for (int tick = 0; tick < SIMULATED_TICKS; tick++) {
            // As on the server: the player's input arrives at the start of a tick, the weapon ticks at its end.
            if (mode.charges()) {
                if (controller.charging() && controller.charge() >= 1.0f) {
                    controller.release(0, random, out);
                } else if (!controller.charging()) {
                    controller.press(random, out);
                }
            } else if (mode == RangerFireMode.AUTO) {
                if (!controller.triggerHeld()) {
                    controller.press(random, out);
                }
            } else {
                controller.release(0, random, out);
                controller.press(random, out);
            }
            controller.tick(RESERVE, RangerStats.DEFAULT, random, out);
            boolean jammed = false;
            for (FireController.Output output : out) {
                if (output.isShot()) {
                    ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, mode, AmmoKind.base(spec.category()),
                            output.power(), output.event() == RangerEvent.FIRE_CHARGED, controller.shotsFired(),
                            output.variant(), RangerStats.DEFAULT, true, false, false, 0.0f), random);
                    damage += plan.totalDamage();
                } else if (output.event() == RangerEvent.JAM) {
                    jammed = true;
                }
            }
            out.clear();
            if (jammed) {
                controller.reload(RESERVE, RangerStats.DEFAULT, out);
                out.clear();
            }
        }
        return (float) (damage / (SIMULATED_TICKS / 20.0));
    }
}
