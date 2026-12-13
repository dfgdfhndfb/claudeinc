package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ArmReach;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Rotation;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The hands hold the grips whatever lies beneath the first person drawing. The game's hand pass starts its matrix
 * stack with the inverse of the camera's rotation (and adds the view bob), so a bone's position read out of the
 * stack is not in the space the weapon and arms are placed in: it has to be brought back with the inverse of the
 * stack's matrix at the start of the drawing before the arms reach for it.
 */
class HandAnchorTest {

    private static final float TOLERANCE = 1.0e-3f;
    private static final Vec3 SHOULDER = new Vec3(0.44f, -0.72f, 0.14f);
    private static final Vec3 RIGHT_HAND = new Vec3(-1.0f, 10.0f, -2.0f);
    private static final Vec3 LEFT_HAND = new Vec3(1.0f, 10.0f, -2.0f);

    /** What lies beneath the drawing: the inverse camera rotation of a player looking down and to the side. */
    private static Placement handPassBase(float yawDegrees, float pitchDegrees) {
        Rotation camera = Rotation.aboutY((float) Math.toRadians(yawDegrees))
                .then(Rotation.aboutX((float) Math.toRadians(pitchDegrees)));
        Rotation inverse = new Rotation(-camera.x(), -camera.y(), -camera.z(), camera.w());
        // The view bob: a small sway and drop.
        return new Placement(new Vec3(0.01f, -0.02f, 0.0f), inverse, 1.0f);
    }

    private static Placement weapon(HoldStyle style, float aim, boolean mirrored) {
        return WeaponPoseSolver.solve(new WeaponPoseSolver.Input(style, new Vec3(0.0f, 0.25f, 0.25f),
                new Vec3(0.0f, 0.1f, -0.6f), mirrored, aim, 0.0f, 0.0f, 3.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                RecoilSprings.Offset.NONE, -1.0f));
    }

    private static void assertNear(Vec3 expected, Vec3 actual, String what) {
        assertTrue(expected.subtract(actual).length() <= TOLERANCE, what + ": expected " + expected + " got " + actual);
    }

    @Test
    void anAnchorReadBackIntoTheDrawingsSpaceIsWhereTheHandEnds() {
        Vec3 grip = new Vec3(0.0f, 0.0f, 0.0f);
        Vec3 foreGrip = new Vec3(0.0f, 0.1f, -0.6f);
        for (WeaponCategory category : WeaponCategory.values()) {
            for (float aim : new float[] {0.0f, 1.0f}) {
                for (float[] look : new float[][] {{0, 0}, {35, -40}, {-120, 60}}) {
                    Placement base = handPassBase(look[0], look[1]);
                    Placement drawn = weapon(HoldStyle.of(category), aim, false);
                    // What the renderer reports: the bone through everything on the stack.
                    Vec3 recorded = base.then(drawn).apply(grip);
                    Vec3 local = base.inverseApply(recorded);
                    ArmReach.Arm arm = ArmReach.reach(SHOULDER, local, RIGHT_HAND, 0.8f, Vec3.UP);
                    // The arm is drawn through the same stack: its hand lands on the drawn grip.
                    assertNear(recorded, base.apply(arm.apply(RIGHT_HAND)),
                            category + " aim " + aim + " looking " + look[0] + "/" + look[1]);
                    Vec3 recordedFore = base.then(drawn).apply(foreGrip);
                    ArmReach.Arm off = ArmReach.reach(new Vec3(-0.46f, -0.74f, 0.12f),
                            base.inverseApply(recordedFore), LEFT_HAND, 0.8f, Vec3.UP);
                    assertNear(recordedFore, base.apply(off.apply(LEFT_HAND)), category + " off hand");
                }
            }
        }
    }

    @Test
    void takingTheRecordedPointAsItIsMissesTheGripWheneverTheCameraTurns() {
        Placement base = handPassBase(35.0f, -40.0f);
        Placement drawn = weapon(HoldStyle.PISTOL, 0.0f, false);
        Vec3 recorded = base.then(drawn).apply(Vec3.ZERO);
        ArmReach.Arm wrong = ArmReach.reach(SHOULDER, recorded, RIGHT_HAND, 0.8f, Vec3.UP);
        Vec3 hand = base.apply(wrong.apply(RIGHT_HAND));
        assertTrue(hand.subtract(recorded).length() > 0.1f, "the old reading put the hand " + hand
                + " away from the grip " + recorded);
    }

    @Test
    void theLeftHandedHoldMirrorsAndStillHolds() {
        Placement base = handPassBase(-60.0f, 20.0f);
        Placement drawn = weapon(HoldStyle.RIFLE, 0.5f, true);
        Vec3 recorded = base.then(drawn).apply(Vec3.ZERO);
        Vec3 local = base.inverseApply(recorded);
        assertTrue(local.x() < 0.0f, "a left-handed grip is on the left: " + local);
        ArmReach.Arm arm = ArmReach.reach(new Vec3(-SHOULDER.x(), SHOULDER.y(), SHOULDER.z()), local, LEFT_HAND,
                0.8f, Vec3.UP);
        assertNear(recorded, base.apply(arm.apply(LEFT_HAND)), "left main hand");
    }

    @Test
    void placementsInvertAndCompose() {
        Placement outer = new Placement(new Vec3(0.3f, -1.0f, 2.0f), Rotation.yawPitchRoll(0.4f, -0.3f, 1.1f), 2.0f);
        Placement inner = new Placement(new Vec3(-0.5f, 0.2f, 0.1f), Rotation.aboutZ(0.7f), 0.5f);
        Vec3 point = new Vec3(0.25f, -0.75f, 1.5f);
        assertNear(point, outer.inverseApply(outer.apply(point)), "inverse");
        assertNear(outer.apply(inner.apply(point)), outer.then(inner).apply(point), "composition");
    }
}
