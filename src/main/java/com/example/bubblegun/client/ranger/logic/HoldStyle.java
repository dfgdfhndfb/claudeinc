package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.WeaponCategory;

/**
 * How a kind of ranger weapon is held in first person: where its grip sits at the hip, how it is turned there, how
 * big it is drawn, where its sight comes to when aiming and how fast, how much the view zooms, and how it is carried
 * while sprinting. Positions are view space blocks for a right-handed holder (mirrored for the left hand); angles
 * are radians (yaw turns the muzzle towards the middle of the view, pitch lifts it, roll cants it).
 *
 * @param hip          where the grip is at the hip
 * @param hipYaw       muzzle turned in towards the crosshair at the hip
 * @param hipPitch     muzzle lifted at the hip
 * @param hipRoll      cant at the hip
 * @param scale        model pixels are drawn this many sixteenths of a block (the weapon's size in view)
 * @param eyeDistance  how far in front of the camera the sight ({@code scope_eye}) comes when aiming, blocks
 * @param eyeHeight    how far below the view's centre it comes (a little, so the sight's top edge is on the
 *                     crosshair), blocks
 * @param defaultEye   where the eye looks along the weapon if its model has no {@code scope_eye}: model pixels from
 *                     the grip (y up, -z towards the muzzle)
 * @param aimTicks     ticks to bring the weapon fully up to the eye
 * @param zoom         how much the view is magnified when fully aimed (1 = none); sniper scopes use their own
 * @param sprint       where the grip moves while sprinting, added to the hip
 * @param sprintYaw    turn while sprinting
 * @param sprintPitch  tip while sprinting (negative: muzzle down)
 * @param sprintRoll   cant while sprinting
 * @param twoHanded    whether the off arm holds the weapon too (at {@code grip_l}) whenever the model has that anchor
 */
public record HoldStyle(Vec3 hip, float hipYaw, float hipPitch, float hipRoll, float scale, float eyeDistance,
                        float eyeHeight, Vec3 defaultEye, int aimTicks, float zoom, Vec3 sprint, float sprintYaw,
                        float sprintPitch, float sprintRoll, boolean twoHanded) {

    private static final float DEGREES = (float) (Math.PI / 180.0);

    /** Bows: held out in front, canted, upright when drawn to the eye; springy. */
    public static final HoldStyle BOW = new HoldStyle(new Vec3(0.16f, -0.2f, -0.56f), 8.0f * DEGREES,
            2.0f * DEGREES, 16.0f * DEGREES, 0.38f, 0.34f, 0.015f, new Vec3(0.0f, 1.0f, 6.0f), 5, 1.15f,
            new Vec3(0.0f, -0.1f, 0.05f), 10.0f * DEGREES, -25.0f * DEGREES, 10.0f * DEGREES, true);
    /** Crossbows: stock at the shoulder, mechanical and steady. */
    public static final HoldStyle CROSSBOW = new HoldStyle(new Vec3(0.22f, -0.28f, -0.45f), 4.0f * DEGREES,
            1.0f * DEGREES, 0.0f, 0.38f, 0.26f, 0.02f, new Vec3(0.0f, 4.0f, 3.0f), 4, 1.2f,
            new Vec3(-0.04f, -0.09f, 0.06f), 30.0f * DEGREES, -15.0f * DEGREES, -15.0f * DEGREES, true);
    /** Pistols: compact, out at arm's length, quick to the eye. */
    public static final HoldStyle PISTOL = new HoldStyle(new Vec3(0.3f, -0.3f, -0.5f), 6.0f * DEGREES,
            2.0f * DEGREES, 0.0f, 0.42f, 0.3f, 0.02f, new Vec3(0.0f, 3.5f, 2.0f), 3, 1.12f,
            new Vec3(-0.02f, -0.12f, 0.05f), 10.0f * DEGREES, -30.0f * DEGREES, 0.0f, false);
    /** Rifles: stock in the shoulder, both hands, ready to sweep. */
    public static final HoldStyle RIFLE = new HoldStyle(new Vec3(0.24f, -0.27f, -0.42f), 4.0f * DEGREES,
            1.0f * DEGREES, 0.0f, 0.4f, 0.24f, 0.02f, new Vec3(0.0f, 4.0f, 4.0f), 4, 1.25f,
            new Vec3(-0.06f, -0.08f, 0.06f), 35.0f * DEGREES, -15.0f * DEGREES, -20.0f * DEGREES, true);
    /** Sniper rifles: heavy and low at the hip, slow up to the scope. */
    public static final HoldStyle SNIPER = new HoldStyle(new Vec3(0.22f, -0.3f, -0.4f), 3.0f * DEGREES,
            0.0f, 0.0f, 0.36f, 0.22f, 0.02f, new Vec3(0.0f, 4.5f, 6.0f), 7, 1.25f,
            new Vec3(-0.06f, -0.1f, 0.08f), 38.0f * DEGREES, -18.0f * DEGREES, -22.0f * DEGREES, true);

    /** The style of a kind of weapon. */
    public static HoldStyle of(WeaponCategory category) {
        return switch (category) {
            case BOW -> BOW;
            case CROSSBOW -> CROSSBOW;
            case PISTOL -> PISTOL;
            case RIFLE -> RIFLE;
            case SNIPER -> SNIPER;
        };
    }
}
