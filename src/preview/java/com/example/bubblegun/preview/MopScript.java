package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.motion.MopMotion;
import com.example.bubblegun.mop.MopAnimation;

import java.util.ArrayList;
import java.util.List;

/**
 * A scripted fight with the mop for the preview: a sequence of moves with pauses, played back as the inputs the
 * game would feed {@link MopMotion} (charges, swings and hit kicks computed the way the game counts them).
 */
final class MopScript {

    /** One step of the script. */
    private record Step(String label, MopAnimation move, float ticks, float power, boolean swing, boolean sprint,
                        boolean walk, float start) {
    }

    /** Vanilla hand swing length of a player, in ticks. */
    private static final float SWING_TICKS = 6.0f;
    private static final float HIT_TICKS = 8.0f;
    private static final float HIT_DELAY = 2.0f;
    private static final int THRUST_MIN_CHARGE = 4;
    private static final int THRUST_FULL_CHARGE = 30;
    private static final int STRIKE_FULL_CHARGE = 60;
    private static final float WALK_SPEED = 0.9f;

    private final List<Step> steps = new ArrayList<>();
    private float length;

    /** The standard script: every move once, a double swing, walking and sprinting. */
    static MopScript standard() {
        MopScript script = new MopScript();
        script.idle(10).swing().idle(8).move("thrust charge", MopAnimation.THRUST_CHARGE, 22, 0)
                .thrust(MopAnimation.THRUST).idle(10)
                .move("slam raise", MopAnimation.SLAM_RAISE, 10, 0).move("slam", MopAnimation.SLAM_IMPACT, 12, 0)
                .idle(6).move("sweep", MopAnimation.SWEEP, 16, 16).idle(8)
                .move("strike charge", MopAnimation.STRIKE_CHARGE, 40, 0).thrust(MopAnimation.STRIKE).idle(12)
                .swing().swingAgain().idle(10).walk(24).sprint(20).idle(10);
        return script;
    }

    /** Length in ticks. */
    float length() {
        return length;
    }

    /** Marks where every step starts on a chart. */
    void mark(CurvePlot plot) {
        for (Step step : steps) {
            plot.mark(step.start(), step.label());
        }
    }

    /** The input at a time. */
    MopMotion.Input input(float time) {
        int swings = 0;
        Step current = steps.get(steps.size() - 1);
        float walkPhase = 0.0f;
        Float hitStart = null;
        Step previous = null;
        for (Step step : steps) {
            if (step.start() > time) {
                break;
            }
            if (step.swing()) {
                swings++;
            }
            if (step.walk() || step.sprint()) {
                walkPhase += (Math.min(time, step.start() + step.ticks()) - step.start()) * WALK_SPEED;
            }
            if (step.move() == MopAnimation.THRUST || step.move() == MopAnimation.STRIKE) {
                hitStart = step.start() + HIT_DELAY;
            }
            previous = current;
            current = step;
        }
        float elapsed = time - current.start();
        float swing = current.swing() && elapsed < SWING_TICKS ? elapsed / SWING_TICKS : 0.0f;
        float kick = hitStart != null && time >= hitStart && time < hitStart + HIT_TICKS
                ? 1.0f - (time - hitStart) / HIT_TICKS : 0.0f;
        float thrustCharge = current.move() == MopAnimation.THRUST_CHARGE
                ? clamp01((elapsed - THRUST_MIN_CHARGE) / (THRUST_FULL_CHARGE - THRUST_MIN_CHARGE)) : 0.0f;
        float strikeCharge = current.move() == MopAnimation.STRIKE_CHARGE
                ? clamp01(elapsed / STRIKE_FULL_CHARGE) : 0.0f;
        float power = current.power();
        if (current.move() == MopAnimation.THRUST && previous != null
                && previous.move() == MopAnimation.THRUST_CHARGE) {
            power = clamp01((previous.ticks() - THRUST_MIN_CHARGE) / (float) (THRUST_FULL_CHARGE - THRUST_MIN_CHARGE));
        }
        boolean moving = current.walk() || current.sprint();
        return new MopMotion.Input(current.move(), current.start(), elapsed, power, thrustCharge, strikeCharge,
                current.sprint(), walkPhase, moving ? 0.9f : 0.0f, swing, swings, kick, time);
    }

    private MopScript idle(float ticks) {
        return add(new Step("idle", null, ticks, 0, false, false, false, length));
    }

    private MopScript move(String label, MopAnimation move, float ticks, float power) {
        return add(new Step(label, move, ticks, power, false, false, false, length));
    }

    private MopScript thrust(MopAnimation move) {
        return add(new Step(move == MopAnimation.STRIKE ? "strike" : "thrust", move, move.ticks(), 0, false, false,
                false, length));
    }

    private MopScript swing() {
        return add(new Step("swing", null, SWING_TICKS + 2, 0, true, false, false, length));
    }

    /** A second swing clicked before the first one finished. */
    private MopScript swingAgain() {
        return add(new Step("swing again", null, SWING_TICKS + 2, 0, true, false, false, length - 4));
    }

    private MopScript walk(float ticks) {
        return add(new Step("walk", null, ticks, 0, false, false, true, length));
    }

    private MopScript sprint(float ticks) {
        return add(new Step("sprint", null, ticks, 0, false, true, false, length));
    }

    private MopScript add(Step step) {
        steps.add(step);
        length = step.start() + step.ticks();
        return this;
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
