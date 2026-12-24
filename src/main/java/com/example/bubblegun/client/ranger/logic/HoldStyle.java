package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.WeaponCategory;

/**
 * How a kind of ranger weapon is held in first person: where its grip sits at the hip, how it is turned there, how
 * big it is drawn, how it is framed when aimed and how fast it comes up, how much the view zooms, and how it is
 * carried while sprinting. Positions are view space blocks for a right-handed holder (mirrored for the left hand);
 * angles are radians (yaw turns the muzzle towards the middle of the view, pitch lifts it, roll cants it).
 *
 * <p>Aimed, the weapon's sight line ({@link WeaponShape#sight}) is put on the crosshair with the grip
 * {@code eyeDistance} in front of the camera: a long gun's stock then runs under the eye as it would against the
 * cheek, and the eye looks just over everything in front of it.
 *
 * @param hip            where the grip is at the hip
 * @param hipYaw         muzzle turned in towards the crosshair at the hip
 * @param hipPitch       muzzle lifted at the hip
 * @param hipRoll        cant at the hip
 * @param scale          model pixels are drawn this many sixteenths of a block (the weapon's size in view)
 * @param eyeDistance    how far in front of the camera the grip comes when aimed, blocks
 * @param eyeHeight      how far below the view's centre the sight line comes (a little, so its top edge is on the
 *                       crosshair), blocks
 * @param aimSide        how far right of the crosshair the sight line comes, blocks (a bow is held beside the
 *                       line it shoots along)
 * @param aimRoll        cant when aimed (positive tips the top to the right)
 * @param sightAlongShot whether the eye looks along the shot (from the muzzle) rather than over the weapon's top:
 *                       a bow has no sights, its arrow is aimed
 * @param aimTicks       ticks to bring the weapon fully up to the eye
 * @param zoom           how much the view is magnified when fully aimed (1 = none); sniper scopes use their own
 * @param sprint         where the grip moves while sprinting, added to the hip
 * @param sprintYaw      turn while sprinting
 * @param sprintPitch    tip while sprinting (negative: muzzle down)
 * @param sprintRoll     cant while sprinting
 * @param offHand        when the off arm holds the weapon (at {@code grip_l}, if the model has that anchor)
 */
public record HoldStyle(Vec3 hip, float hipYaw, float hipPitch, float hipRoll, float scale, float eyeDistance,
                        float eyeHeight, float aimSide, float aimRoll, boolean sightAlongShot, int aimTicks,
                        float zoom, Vec3 sprint, float sprintYaw, float sprintPitch, float sprintRoll,
                        OffHand offHand) {

    private static final float DEGREES = (float) (Math.PI / 180.0);

    /** When the off arm holds the weapon at {@code grip_l}. */
    public enum OffHand {
        /** Always: a long gun's fore-end. */
        ALWAYS,
        /** Only as it is raised to the eye: a pistol held in one hand at the hip, both when aimed. */
        WHEN_AIMED,
        /**
         * Only at the hip: a bow's string, drawn by the hand at the hip; aimed, the hand is at the cheek, out of
         * view (as the game's own bow shows no drawing hand).
         */
        AT_THE_HIP;

        /** How far the off hand is at its grip for this much aim, 0 (out of view) .. 1. */
        public float amount(float aim) {
            float raised = Float.isFinite(aim) ? Math.max(0.0f, Math.min(1.0f, aim)) : 0.0f;
            return switch (this) {
                case ALWAYS -> 1.0f;
                case WHEN_AIMED -> raised;
                case AT_THE_HIP -> 1.0f - raised;
            };
        }
    }

    /** Bows: held out in front, canted, upright when drawn to the eye; springy. */
    public static final HoldStyle BOW = new HoldStyle(new Vec3(0.16f, -0.2f, -0.56f), 8.0f * DEGREES,
            2.0f * DEGREES, 16.0f * DEGREES, 0.38f, 0.55f, 0.0f, 0.14f, 10.0f * DEGREES, true, 5, 1.15f,
            new Vec3(0.0f, -0.1f, 0.05f), 10.0f * DEGREES, -25.0f * DEGREES, 10.0f * DEGREES, OffHand.AT_THE_HIP);
    /** Crossbows: stock at the shoulder, mechanical and steady. */
    public static final HoldStyle CROSSBOW = new HoldStyle(new Vec3(0.22f, -0.28f, -0.45f), 4.0f * DEGREES,
            1.0f * DEGREES, 0.0f, 0.38f, 0.26f, 0.01f, 0.0f, 0.0f, false, 4, 1.2f,
            new Vec3(-0.04f, -0.09f, 0.06f), 30.0f * DEGREES, -15.0f * DEGREES, -15.0f * DEGREES, OffHand.ALWAYS);
    /** Pistols: compact, out at arm's length, quick to the eye. */
    public static final HoldStyle PISTOL = new HoldStyle(new Vec3(0.3f, -0.3f, -0.5f), 6.0f * DEGREES,
            2.0f * DEGREES, 0.0f, 0.42f, 0.36f, 0.01f, 0.0f, 0.0f, false, 3, 1.12f,
            new Vec3(-0.02f, -0.12f, 0.05f), 10.0f * DEGREES, -30.0f * DEGREES, 0.0f, OffHand.WHEN_AIMED);
    /** Rifles: stock in the shoulder, both hands, ready to sweep. */
    public static final HoldStyle RIFLE = new HoldStyle(new Vec3(0.24f, -0.27f, -0.42f), 4.0f * DEGREES,
            1.0f * DEGREES, 0.0f, 0.4f, 0.28f, 0.01f, 0.0f, 0.0f, false, 4, 1.25f,
            new Vec3(-0.06f, -0.08f, 0.06f), 35.0f * DEGREES, -15.0f * DEGREES, -20.0f * DEGREES, OffHand.ALWAYS);
    /** Sniper rifles: heavy and low at the hip, slow up to the scope. */
    public static final HoldStyle SNIPER = new HoldStyle(new Vec3(0.22f, -0.3f, -0.4f), 3.0f * DEGREES,
            0.0f, 0.0f, 0.36f, 0.26f, 0.01f, 0.0f, 0.0f, false, 7, 1.25f,
            new Vec3(-0.06f, -0.1f, 0.08f), 38.0f * DEGREES, -18.0f * DEGREES, -22.0f * DEGREES, OffHand.ALWAYS);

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
