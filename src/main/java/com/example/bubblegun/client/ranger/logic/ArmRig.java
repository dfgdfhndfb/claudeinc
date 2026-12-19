package com.example.bubblegun.client.ranger.logic;

import org.jetbrains.annotations.Nullable;

/**
 * Where the player's arms come from in first person while a ranger weapon is held, and how they reach its grips:
 * each arm hangs from a shoulder just below and behind the view and is pointed at (and stretched to) the grip it
 * holds ({@link ArmReach}). The main arm holds {@code grip_r}; the off arm holds {@code grip_l} or, for a one-handed
 * weapon, joins it only as it is raised. Positions are view space blocks for a right-handed holder (mirrored for the
 * left hand). Kept apart from the drawing so the first person preview places the arms with the same numbers.
 */
public final class ArmRig {

    /** Shoulders in view space for a right-handed holder, blocks: low and wide, so the arms frame the weapon. */
    public static final Vec3 MAIN_SHOULDER = new Vec3(0.44f, -0.72f, 0.14f);
    public static final Vec3 OFF_SHOULDER = new Vec3(-0.46f, -0.74f, 0.12f);
    /** Where the off hand rests, out of view, before it joins a one-handed weapon. */
    public static final Vec3 OFF_REST = new Vec3(-0.5f, -1.1f, -0.25f);
    /** Where the hands hold, in each arm part's own space (pixels from its pivot), as the game's held items. */
    public static final Vec3 RIGHT_HAND = new Vec3(-1.0f, 10.0f, -2.0f);
    public static final Vec3 LEFT_HAND = new Vec3(1.0f, 10.0f, -2.0f);
    /** Arms are drawn at this share of the game's size so they frame the weapon rather than hide it. */
    public static final float ARM_SIZE = 0.8f;
    /** The off arm is not drawn while it is less than this far in. */
    public static final float OFF_HAND_SHOWN = 0.05f;

    /**
     * Both arms of one frame.
     *
     * @param main      the main arm
     * @param mainRight whether the main arm is the right one
     * @param off       the off arm, or null if it is not drawn
     * @param offTarget where the off hand is reaching this frame (on its way to its grip), or null with no off arm
     */
    public record Arms(ArmReach.Arm main, boolean mainRight, @Nullable ArmReach.Arm off, @Nullable Vec3 offTarget) {
    }

    private ArmRig() {
    }

    /**
     * Places the arms.
     *
     * @param mirrored  whether the main hand is the left
     * @param mainGrip  where the main hand holds, view space
     * @param offGrip   where the off hand holds, view space, or null if the weapon has no second grip
     * @param offAmount how far the off hand has come to its grip, 0 (out of view) .. 1
     */
    public static Arms place(boolean mirrored, Vec3 mainGrip, @Nullable Vec3 offGrip, float offAmount) {
        float side = mirrored ? -1.0f : 1.0f;
        boolean mainRight = !mirrored;
        ArmReach.Arm main = ArmReach.reach(mirror(MAIN_SHOULDER, side), mainGrip, hand(mainRight), ARM_SIZE,
                Vec3.UP);
        ArmReach.Arm off = null;
        Vec3 target = null;
        float amount = Float.isFinite(offAmount) ? Math.min(1.0f, offAmount) : 0.0f;
        if (offGrip != null && amount > OFF_HAND_SHOWN) {
            target = mirror(OFF_REST, side).lerp(offGrip, amount);
            off = ArmReach.reach(mirror(OFF_SHOULDER, side), target, hand(!mainRight), ARM_SIZE, Vec3.UP);
        }
        return new Arms(main, mainRight, off, target);
    }

    /** Where a hand holds in its arm part's own space. */
    public static Vec3 hand(boolean right) {
        return right ? RIGHT_HAND : LEFT_HAND;
    }

    private static Vec3 mirror(Vec3 point, float side) {
        return new Vec3(point.x() * side, point.y(), point.z());
    }
}
