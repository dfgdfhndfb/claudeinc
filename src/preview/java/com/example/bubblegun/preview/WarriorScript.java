package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponSpec;

import java.util.ArrayList;
import java.util.List;

/**
 * The scripted fight the warrior weapon previews play, laid out from the weapon's real timings: drawing it, a
 * pause, walking, the whole combo, a charge held to full and released, a block that parries and a counter, an air
 * attack and the special. Each move starts as the previous one ends (plus a short gap), as a player chaining
 * moves would.
 */
final class WarriorScript {

    /** One scripted move. */
    record Step(float start, WarriorMove move, float length, float power) {
    }

    private static final float GAP = 3.0f;
    private static final float IDLE = 10.0f;
    private static final float WALK = 24.0f;
    private static final float BLOCK_HOLD = 14.0f;

    private final WarriorWeaponSpec spec;
    private final List<Step> steps = new ArrayList<>();
    private final float walkStart;
    private final float walkEnd;
    private final float length;

    private WarriorScript(WarriorWeaponSpec spec) {
        this.spec = spec;
        float t = 0.0f;
        t = add(t, WarriorMove.EQUIP, 1.0f) + IDLE;
        walkStart = t;
        walkEnd = t + WALK;
        t = walkEnd + GAP;
        for (int i = 0; i < spec.comboLength(); i++) {
            t = add(t, WarriorMove.comboStep(i), 1.0f) + 1.0f;
        }
        t += GAP;
        if (spec.chargeFullTicks() > 0) {
            steps.add(new Step(t, WarriorMove.CHARGE, spec.chargeFullTicks() + 8.0f, 0.0f));
            t += spec.chargeFullTicks() + 8.0f;
            t = add(t, WarriorMove.CHARGED, 1.0f) + GAP;
        }
        if (spec.block().canBlock()) {
            steps.add(new Step(t, WarriorMove.BLOCK, BLOCK_HOLD, 0.0f));
            t += BLOCK_HOLD;
            steps.add(new Step(t, WarriorMove.PARRY, 10.0f, 1.0f));
            t += 6.0f;
            if (spec.has(WarriorMove.COUNTER)) {
                t = add(t, WarriorMove.COUNTER, 1.0f) + GAP;
            }
        }
        if (spec.has(WarriorMove.AIR)) {
            t = add(t, WarriorMove.AIR, 1.0f) + GAP;
        }
        if (spec.has(WarriorMove.SPECIAL)) {
            t = add(t, WarriorMove.SPECIAL, 1.0f) + GAP;
        }
        length = t + IDLE;
    }

    /** The script for a weapon. */
    static WarriorScript of(WarriorWeaponSpec spec) {
        return new WarriorScript(spec);
    }

    private float add(float t, WarriorMove move, float power) {
        WarriorWeaponSpec.MoveTiming timing = spec.timing(move);
        if (timing == null) {
            return t;
        }
        steps.add(new Step(t, move, timing.duration(), power));
        return t + timing.duration();
    }

    /** Length in ticks. */
    float length() {
        return length;
    }

    /** The step playing at a time, or {@code null}. */
    Step stepAt(float t) {
        Step current = null;
        for (Step step : steps) {
            if (step.start() <= t && t < step.start() + step.length()) {
                current = step;
            }
        }
        return current;
    }

    /** The motion input at a time. */
    WeaponMotion.Input input(float t) {
        Step step = stepAt(t);
        float walk = t >= walkStart && t < walkEnd ? (float) Math.sin((t - walkStart) / (walkEnd - walkStart) * Math.PI)
                : 0.0f;
        float charge = step != null && step.move() == WarriorMove.CHARGE
                ? Math.min(1.0f, (t - step.start()) / Math.max(1, spec.chargeFullTicks())) : 0.0f;
        float power = step == null ? 0.0f : step.move() == WarriorMove.CHARGED ? 1.0f : step.power();
        return new WeaponMotion.Input(step == null ? null : step.move(), step == null ? 0.0f : step.start(),
                step == null ? 0.0f : t - step.start(), step == null ? 1.0f : step.length(), power, charge, false,
                t * 0.6f, walk, 0.0f, false, t);
    }

    /** A short name of what happens at a time, for frame labels. */
    String label(float t) {
        Step step = stepAt(t);
        if (step != null) {
            return step.move().name().toLowerCase().replace('_', ' ');
        }
        return t >= walkStart && t < walkEnd ? "walk" : "idle";
    }

    /** Marks every step on a curve plot. */
    void mark(CurvePlot plot) {
        for (Step step : steps) {
            plot.mark(step.start(), step.move().name().toLowerCase().replace('_', ' '));
        }
    }
}
