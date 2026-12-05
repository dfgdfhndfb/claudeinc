package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;

/**
 * Where a held warrior weapon is, worked out from a pose the way the game draws it: the arms of the player model,
 * the held-item placement in the fist and the weapon's turn in the fist ({@link WeaponMotion#gripPitch}, yaw and
 * roll). Plain Java, shared by the game and the animation preview, so the automatic blade orientation and the
 * two-handed grip work on the very weapon the player sees.
 *
 * <p>Third person frames are in the player model's space (pixels, as the model parts: y points down and the player
 * faces -z), for a right-handed holder; first person frames are in the camera's space (blocks, x right, y up, -z
 * ahead). Both map points of the weapon's own model (pixels, the grip at the origin, the weapon along -z) to that
 * space.
 */
public final class WeaponKinematics {

    /** Distance of the shoulder pivots from the body's middle, pixels. */
    public static final float SHOULDER_OFFSET = 5.0f;
    /** Height of the shoulder pivots in the model, pixels. */
    public static final float SHOULDER_HEIGHT = 2.0f;
    private static final double PIXEL = 1.0 / 16.0;
    private static final double FIRST_PERSON_HAND_X = 0.56;
    private static final double FIRST_PERSON_HAND_Y = -0.52;
    private static final double FIRST_PERSON_HAND_Z = -0.72;
    private static final double FIRST_PERSON_TILT = Math.toRadians(10.0);
    private static final double FIRST_PERSON_TURN = Math.toRadians(7.0);

    private WeaponKinematics() {
    }

    /**
     * An affine map of 3D points (a 3x3 linear part and a translation), built up like a matrix stack: every call
     * appends a transform applied to points before the ones already there.
     */
    public static final class Frame {

        private final double[] m = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        private final double[] t = new double[3];

        /** The identity. */
        public Frame() {
        }

        /** A copy of another frame. */
        public Frame(Frame other) {
            System.arraycopy(other.m, 0, m, 0, 9);
            System.arraycopy(other.t, 0, t, 0, 3);
        }

        /** Appends a translation. */
        public Frame translate(double x, double y, double z) {
            t[0] += m[0] * x + m[1] * y + m[2] * z;
            t[1] += m[3] * x + m[4] * y + m[5] * z;
            t[2] += m[6] * x + m[7] * y + m[8] * z;
            return this;
        }

        /** Appends a uniform scaling. */
        public Frame scale(double factor) {
            for (int i = 0; i < 9; i++) {
                m[i] *= factor;
            }
            return this;
        }

        /** Appends a rotation about the x axis (right-handed, radians). */
        public Frame rotateX(double angle) {
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            for (int row = 0; row < 3; row++) {
                double y = m[row * 3 + 1];
                double z = m[row * 3 + 2];
                m[row * 3 + 1] = y * c + z * s;
                m[row * 3 + 2] = -y * s + z * c;
            }
            return this;
        }

        /** Appends a rotation about the y axis (right-handed, radians). */
        public Frame rotateY(double angle) {
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            for (int row = 0; row < 3; row++) {
                double x = m[row * 3];
                double z = m[row * 3 + 2];
                m[row * 3] = x * c - z * s;
                m[row * 3 + 2] = x * s + z * c;
            }
            return this;
        }

        /** Appends a rotation about the z axis (right-handed, radians). */
        public Frame rotateZ(double angle) {
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            for (int row = 0; row < 3; row++) {
                double x = m[row * 3];
                double y = m[row * 3 + 1];
                m[row * 3] = x * c + y * s;
                m[row * 3 + 1] = -x * s + y * c;
            }
            return this;
        }

        /** Where a point lands. */
        public double[] apply(double x, double y, double z) {
            return new double[] {
                    m[0] * x + m[1] * y + m[2] * z + t[0],
                    m[3] * x + m[4] * y + m[5] * z + t[1],
                    m[6] * x + m[7] * y + m[8] * z + t[2]};
        }

        /** Where a point of the weapon model lands. */
        public double[] apply(WeaponAnchors.Point point) {
            return apply(point.x(), point.y(), point.z());
        }

        /**
         * A direction of this frame's target space taken back into the frame's own space (through the inverse of
         * the linear part); zeros if the frame is degenerate.
         */
        public double[] unapplyDirection(double[] direction) {
            double a = m[0];
            double b = m[1];
            double c = m[2];
            double d = m[3];
            double e = m[4];
            double f = m[5];
            double g = m[6];
            double h = m[7];
            double i = m[8];
            double co0 = e * i - f * h;
            double co1 = f * g - d * i;
            double co2 = d * h - e * g;
            double det = a * co0 + b * co1 + c * co2;
            if (Math.abs(det) < 1.0e-12) {
                return new double[3];
            }
            double x = direction[0];
            double y = direction[1];
            double z = direction[2];
            return new double[] {
                    (co0 * x + (c * h - b * i) * y + (b * f - c * e) * z) / det,
                    (co1 * x + (a * i - c * g) * y + (c * d - a * f) * z) / det,
                    (co2 * x + (b * g - a * h) * y + (a * e - b * d) * z) / det};
        }
    }

    /**
     * Shoulder pivot of an arm when the body is turned by {@code bodyYaw}: the shoulders stay on the turned torso,
     * as in the vanilla attack swing. Pixels, in the model's space.
     *
     * @param main whether it is the main (right) arm
     */
    public static double[] shoulder(Pose pose, boolean main) {
        float bodyYaw = pose.get(WeaponMotion.BODY, Channel.YAW);
        int arm = main ? WeaponMotion.MAIN : WeaponMotion.SUPPORT;
        double side = main ? -1.0 : 1.0;
        return new double[] {
                side * Math.cos(bodyYaw) * SHOULDER_OFFSET,
                SHOULDER_HEIGHT,
                -side * Math.sin(bodyYaw) * SHOULDER_OFFSET + pose.get(arm, Channel.Z)};
    }

    /**
     * The fist of an arm, where held items sit, before the weapon's own turn in it (third person, pixels).
     *
     * @param main whether it is the main (right) arm
     * @param spin turn of the whole body for spinning moves ({@link WeaponMotion#bodySpin})
     */
    public static Frame fist(Pose pose, boolean main, float spin) {
        int arm = main ? WeaponMotion.MAIN : WeaponMotion.SUPPORT;
        double[] pivot = shoulder(pose, main);
        Frame frame = new Frame().rotateY(spin).translate(pivot[0], pivot[1], pivot[2])
                .rotateZ(pose.get(arm, Channel.ROLL))
                .rotateY(pose.get(arm, Channel.YAW))
                .rotateX(pose.get(arm, Channel.PITCH));
        return inFist(frame, main);
    }

    /** The fist offset of an arm whose frame is at the shoulder pivot (pixels). */
    private static Frame inFist(Frame arm, boolean main) {
        double side = main ? 1.0 : -1.0;
        return arm.rotateX(-Math.PI / 2.0).rotateY(Math.PI).translate(side, 2.0, -10.0)
                .translate(0.0, 1.35, 1.6).rotateX(Math.PI / 2.0).translate(0.0, -1.8, 1.344);
    }

    /** Where the fist is relative to its shoulder pivot with the arm unturned (pixels). */
    public static double[] fistReach(boolean main) {
        return inFist(new Frame(), main).apply(0.0, 0.0, 0.0);
    }

    /**
     * The weapon in third person: its model's pixels to the player model's space.
     *
     * @param off      whether it is a paired weapon's second half, in the support hand
     * @param withRoll whether its roll in the fist is included (without it: the frame the roll turns about)
     */
    public static Frame weapon(WeaponMotion motion, Pose pose, boolean off, float spin, boolean withRoll) {
        int grip = off ? WeaponMotion.OFF_GRIP : WeaponMotion.GRIP;
        Frame frame = fist(pose, !off, spin)
                .rotateX(off ? motion.offGripPitch(pose) : motion.gripPitch(pose))
                .rotateY(pose.get(grip, Channel.YAW));
        return withRoll ? frame.rotateZ(pose.get(grip, Channel.ROLL)) : frame;
    }

    /**
     * The weapon in first person: its model's pixels to the camera's space (blocks).
     *
     * @param off      whether it is a paired weapon's second half, in the other hand
     * @param withRoll whether its roll is included (without it: the frame the roll turns about)
     */
    public static Frame firstPerson(WeaponMotion motion, Pose pose, boolean off, boolean withRoll) {
        int item = off ? WeaponMotion.OFF_ITEM : WeaponMotion.ITEM;
        double side = off ? -1.0 : 1.0;
        Frame frame = new Frame()
                .translate(side * FIRST_PERSON_HAND_X, FIRST_PERSON_HAND_Y, FIRST_PERSON_HAND_Z)
                .rotateX(FIRST_PERSON_TILT)
                .rotateY(side * FIRST_PERSON_TURN)
                .translate(side * pose.get(item, Channel.X) * PIXEL, pose.get(item, Channel.Y) * PIXEL,
                        pose.get(item, Channel.Z) * PIXEL)
                .rotateY(side * pose.get(item, Channel.YAW))
                .rotateX(pose.get(item, Channel.PITCH));
        if (withRoll) {
            frame.rotateZ(side * pose.get(item, Channel.ROLL));
        }
        return frame.scale(motion.firstPersonScale() * PIXEL);
    }
}
