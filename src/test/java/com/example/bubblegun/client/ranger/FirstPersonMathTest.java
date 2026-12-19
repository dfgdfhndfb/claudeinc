package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ArmReach;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.InspectMotion;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Rotation;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rotations, the first person weapon pose and the arms reaching for the grips. */
class FirstPersonMathTest {

    private static final float EPSILON = 1.0e-4f;
    private static final float HALF_TURN = (float) Math.PI;

    private static void assertNear(Vec3 expected, Vec3 actual, float tolerance, String what) {
        assertTrue(expected.subtract(actual).length() <= tolerance, what + ": expected " + expected + " got "
                + actual);
    }

    private static WeaponPoseSolver.Input input(HoldStyle style, float aim, boolean mirrored) {
        return new WeaponPoseSolver.Input(style, new Vec3(0.0f, 0.25f, 0.25f), new Vec3(0.0f, 0.1f, -0.6f),
                mirrored, aim, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, RecoilSprings.Offset.NONE, -1.0f);
    }

    @Test
    void rotationsFollowTheGamesAxes() {
        Vec3 forward = new Vec3(0.0f, 0.0f, -1.0f);
        assertNear(new Vec3(0.0f, 1.0f, 0.0f), Rotation.aboutX(HALF_TURN / 2).rotate(forward), EPSILON,
                "a positive pitch lifts the muzzle");
        assertNear(new Vec3(-1.0f, 0.0f, 0.0f), Rotation.aboutY(HALF_TURN / 2).rotate(forward), EPSILON,
                "a positive yaw turns the muzzle left");
        Rotation yaw = Rotation.aboutY(0.4f);
        Rotation pitch = Rotation.aboutX(-0.7f);
        Vec3 point = new Vec3(0.3f, -0.2f, 0.9f);
        assertNear(yaw.rotate(pitch.rotate(point)), yaw.then(pitch).rotate(point), EPSILON,
                "then() applies the second rotation first, like the matrices");
        Rotation frame = Rotation.ofAxes(new Vec3(0, 0, -1), new Vec3(1, 0, 0), new Vec3(0, -1, 0));
        assertNear(new Vec3(0, 0, -1), frame.rotate(new Vec3(1, 0, 0)), EPSILON, "x onto its axis");
        assertNear(new Vec3(1, 0, 0), frame.rotate(new Vec3(0, 1, 0)), EPSILON, "y onto its axis");
        assertNear(new Vec3(0, -1, 0), frame.rotate(new Vec3(0, 0, 1)), EPSILON, "z onto its axis");
        assertNear(point, Rotation.IDENTITY.slerp(yaw, 0.0f).rotate(point), EPSILON, "slerp starts at the start");
        assertNear(yaw.rotate(point), Rotation.IDENTITY.slerp(yaw, 1.0f).rotate(point), EPSILON,
                "slerp ends at the end");
        assertNear(new Vec3(1, 2, 3), new Rotation(0, 0, 0, 0).normalized().rotate(new Vec3(1, 2, 3)), EPSILON,
                "a degenerate rotation turns nothing");
    }

    @Test
    void aimingPutsTheSightOnTheCrosshair() {
        for (WeaponCategory category : WeaponCategory.values()) {
            HoldStyle style = HoldStyle.of(category);
            WeaponPoseSolver.Input aimed = input(style, 1.0f, false);
            Placement placement = WeaponPoseSolver.solve(aimed);
            Vec3 sight = placement.apply(aimed.eye());
            assertNear(new Vec3(style.aimSide(), -style.eyeHeight(), -style.eyeDistance()), sight, 1.0e-3f,
                    category + " sight on the crosshair");
            assertNear(new Vec3(0.0f, 0.0f, -1.0f), placement.rotation().rotate(new Vec3(0.0f, 0.0f, -1.0f)),
                    1.0e-3f, category + " barrel straight ahead");
        }
    }

    @Test
    void atTheHipTheGripSitsAtTheStylesSpotMirroredForTheLeftHand() {
        HoldStyle style = HoldStyle.RIFLE;
        Placement right = WeaponPoseSolver.solve(input(style, 0.0f, false));
        Placement left = WeaponPoseSolver.solve(input(style, 0.0f, true));
        assertNear(style.hip(), right.apply(Vec3.ZERO), 1.0e-3f, "right grip");
        assertNear(new Vec3(-style.hip().x(), style.hip().y(), style.hip().z()), left.apply(Vec3.ZERO), 1.0e-3f,
                "left grip");
        Vec3 muzzle = new Vec3(0.0f, 0.0f, -1.0f);
        assertTrue(right.apply(muzzle).x() < right.apply(Vec3.ZERO).x(), "the right hand's muzzle turns in");
        assertTrue(left.apply(muzzle).x() > left.apply(Vec3.ZERO).x(), "the left hand's muzzle turns in");
    }

    @Test
    void layersMoveTheWeaponTheWayTheySay() {
        HoldStyle style = HoldStyle.PISTOL;
        Vec3 rest = WeaponPoseSolver.solve(input(style, 0.0f, false)).apply(Vec3.ZERO);
        WeaponPoseSolver.Input lowered = new WeaponPoseSolver.Input(style, Vec3.ZERO, Vec3.ZERO, false, 0.0f, 0.0f,
                1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, RecoilSprings.Offset.NONE, -1.0f);
        assertTrue(WeaponPoseSolver.solve(lowered).apply(Vec3.ZERO).y() < rest.y() - 0.4f, "lowered out of view");
        WeaponPoseSolver.Input kicked = new WeaponPoseSolver.Input(style, Vec3.ZERO, Vec3.ZERO, false, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, new RecoilSprings.Offset(0, 0.01f, 0.05f, 0, 0.1f, 0),
                -1.0f);
        Placement kick = WeaponPoseSolver.solve(kicked);
        assertTrue(kick.apply(Vec3.ZERO).z() > rest.z() + 0.04f, "recoil pushes the grip back");
        Vec3 muzzle = new Vec3(0.0f, 0.0f, -1.0f);
        assertTrue(kick.rotation().rotate(muzzle).y() > WeaponPoseSolver.solve(input(style, 0.0f, false))
                .rotation().rotate(muzzle).y(), "recoil throws the muzzle up");
        WeaponPoseSolver.Input sprinting = new WeaponPoseSolver.Input(style, Vec3.ZERO, Vec3.ZERO, false, 0.0f,
                1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, RecoilSprings.Offset.NONE, -1.0f);
        assertTrue(WeaponPoseSolver.solve(sprinting).rotation().rotate(muzzle).y() < 0.0f, "sprint: muzzle down");
    }

    @Test
    void inspectingStartsAndEndsWhereTheWeaponWas() {
        HoldStyle style = HoldStyle.SNIPER;
        Placement rest = WeaponPoseSolver.solve(input(style, 0.0f, false));
        for (float progress : new float[] {0.0f, 1.0f}) {
            WeaponPoseSolver.Input inspecting = new WeaponPoseSolver.Input(style, Vec3.ZERO,
                    new Vec3(0.0f, 0.1f, -0.8f), false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    RecoilSprings.Offset.NONE, progress);
            Placement placement = WeaponPoseSolver.solve(inspecting);
            assertNear(rest.apply(new Vec3(0, 0, -1)), placement.apply(new Vec3(0, 0, -1)), 1.0e-3f,
                    "inspection at " + progress);
        }
        InspectMotion.Angles middle = InspectMotion.at(0.4f);
        assertTrue(Math.abs(middle.yaw()) > 0.3f && middle.reach() > 0.9f, "half way it is turned and brought in");
        assertEquals(0.0f, InspectMotion.at(Float.NaN).yaw(), EPSILON);
    }

    @Test
    void notANumberIsTakenAsRest() {
        WeaponPoseSolver.Input broken = new WeaponPoseSolver.Input(HoldStyle.BOW, Vec3.ZERO, Vec3.ZERO, false,
                Float.NaN, Float.NaN, Float.NaN, 0.0f, 0.0f, Float.NaN, Float.NaN, 0.0f, 0.0f,
                RecoilSprings.Offset.NONE, -1.0f);
        Vec3 grip = WeaponPoseSolver.solve(broken).apply(Vec3.ZERO);
        assertTrue(Float.isFinite(grip.x()) && Float.isFinite(grip.y()) && Float.isFinite(grip.z()), "finite");
        assertNear(HoldStyle.BOW.hip(), grip, 0.01f, "at the hip");
    }

    @Test
    void theHandHoldsTheGrip() {
        Vec3 shoulder = new Vec3(0.45f, -0.75f, 0.1f);
        Vec3 hand = new Vec3(-1.0f, 10.0f, -2.0f);
        for (Vec3 grip : new Vec3[] {new Vec3(0.25f, -0.3f, -0.4f), new Vec3(0.0f, -0.05f, -0.25f),
            new Vec3(0.3f, -0.4f, -0.2f)}) {
            ArmReach.Arm arm = ArmReach.reach(shoulder, grip, hand, 0.85f, Vec3.UP);
            assertNear(grip, arm.apply(hand), 1.0e-3f, "hand at " + grip);
            assertTrue(arm.length() >= 0.85f * ArmReach.MIN_STRETCH - EPSILON
                    && arm.length() <= 0.85f * ArmReach.MAX_STRETCH + EPSILON, "stretch within its limits");
            Vec3 front = arm.rotation().rotate(new Vec3(0.0f, 0.0f, -1.0f));
            assertTrue(front.y() > 0.0f, "the arm's front faces up");
        }
    }

    @Test
    void aGripOutOfReachMovesTheShoulderNotTheHand() {
        Vec3 shoulder = new Vec3(0.45f, -0.75f, 0.1f);
        Vec3 hand = new Vec3(-1.0f, 10.0f, -2.0f);
        Vec3 far = new Vec3(-0.6f, 0.4f, -2.5f);
        ArmReach.Arm stretched = ArmReach.reach(shoulder, far, hand, 1.0f, Vec3.UP);
        assertEquals(ArmReach.MAX_STRETCH, stretched.length(), EPSILON);
        assertNear(far, stretched.apply(hand), 1.0e-3f, "still holds the far grip");
        ArmReach.Arm squeezed = ArmReach.reach(shoulder, shoulder.add(new Vec3(0.0f, 0.01f, -0.01f)), hand, 1.0f,
                Vec3.UP);
        assertEquals(ArmReach.MIN_STRETCH, squeezed.length(), EPSILON);
        ArmReach.Arm straightUp = ArmReach.reach(Vec3.ZERO, new Vec3(0.0f, 0.6f, 0.0f), hand, 1.0f, Vec3.UP);
        assertNear(new Vec3(0.0f, 0.6f, 0.0f), straightUp.apply(hand), 1.0e-3f, "an arm along the up direction");
    }
}
