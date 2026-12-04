package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.Spring;
import com.example.bubblegun.client.anim.Track;

/**
 * First person motion of the bubble gun: the sway of its weight (angles from the springs of {@link Sway}) and the
 * recoil of shots. A kick snaps the gun back and up within a tick, eases most of the way back, dips a touch
 * past rest and settles; a burst stacks three kicks, the big bubble kicks harder and slower.
 */
public final class GunMotion {

    /**
     * What the motion depends on.
     *
     * @param swayYaw    sideways sway, degrees
     * @param swayPitch  up/down sway, degrees
     * @param swayRoll   lean, degrees
     * @param recoilAge  ticks since the first kick of the last shot, or negative for none
     * @param kicks      kicks in that shot (3 for a burst)
     * @param kickGap    ticks between the kicks
     * @param strength   strength of each kick (1 = a single shot)
     * @param heavy      whether it is the big bubble (a slower, longer kick)
     */
    public record Input(float swayYaw, float swayPitch, float swayRoll, float recoilAge, int kicks, float kickGap,
                        float strength, boolean heavy) {
    }

    public static final Rig FIRST_PERSON = Rig.of("item");
    private static final int ITEM = FIRST_PERSON.part("item");

    /** One kick over ticks: back within a tick, most of the way home by five, a small dip past rest, settled. */
    private static final Track KICK = Track.builder().key(0, 0.0f).key(1, 1.0f, Ease.QUAD_OUT).key(2.5f, 0.62f)
            .key(5, 0.18f).key(7.5f, -0.06f).key(11, 0.015f).key(15, 0.0f).build();
    private static final float HEAVY_SLOWDOWN = 1.6f;
    /** Movement at a kick of 1: pixels back towards the camera, pixels up, radians of muzzle lift. */
    private static final float BACK = 3.5f;
    private static final float UP = 0.64f;
    private static final float LIFT = 0.26f;

    private GunMotion() {
    }

    /** Sets the pose of the gun in first person. */
    public static void firstPerson(Input input, Pose out) {
        out.reset();
        out.set(ITEM, Channel.YAW, (float) Math.toRadians(input.swayYaw()));
        out.set(ITEM, Channel.PITCH, (float) Math.toRadians(input.swayPitch()));
        out.set(ITEM, Channel.ROLL, (float) Math.toRadians(input.swayRoll()));
        float kick = kick(input);
        out.add(ITEM, Channel.Z, BACK * kick);
        out.add(ITEM, Channel.Y, UP * kick);
        out.add(ITEM, Channel.PITCH, LIFT * kick);
    }

    /** Whether a recoil started this long ago is still moving the gun. */
    public static boolean recoilActive(float recoilAge, int kicks, float kickGap, boolean heavy) {
        return recoilAge >= 0.0f && recoilAge <= KICK.length() * (heavy ? HEAVY_SLOWDOWN : 1.0f) + kicks * kickGap;
    }

    private static float kick(Input input) {
        if (input.recoilAge() < 0.0f) {
            return 0.0f;
        }
        float slowdown = input.heavy() ? HEAVY_SLOWDOWN : 1.0f;
        float total = 0.0f;
        for (int shot = 0; shot < input.kicks(); shot++) {
            float age = input.recoilAge() - shot * input.kickGap();
            if (age >= 0.0f) {
                total += KICK.sample(age / slowdown);
            }
        }
        return total * input.strength();
    }

    /**
     * The weight of the gun and the soap in its tank, stepped once per client tick: turning and strafing drive
     * stiff, well damped springs (the gun lags behind and settles without wobbling) and shove a soft, lightly
     * damped one (the soap keeps swinging for a moment after the player stops).
     */
    public static final class Sway {

        /** How strongly the gun lags behind turning: degrees of sway per degree of turn per tick. */
        private static final float TURN_LAG = 0.45f;
        private static final float PITCH_LAG = 0.35f;
        /** Degrees of lean per block per tick of sideways speed, and per degree per tick of turning. */
        private static final float STRAFE_LEAN = 60.0f;
        private static final float TURN_LEAN = 0.25f;
        /** No sway angle ever goes past this many degrees. */
        private static final float MAX_SWAY_DEGREES = 14.0f;
        private static final float GUN_STIFFNESS = 0.3f;
        private static final float GUN_DAMPING = 0.55f;
        private static final float SOAP_STIFFNESS = 0.18f;
        private static final float SOAP_DAMPING = 0.88f;
        /** How hard changes of motion shove the soap: per block/tick of strafe speed change, per degree of turn. */
        private static final float SOAP_STRAFE_PUSH = 4.0f;
        private static final float SOAP_TURN_PUSH = 0.02f;

        private final Spring yaw = new Spring(GUN_STIFFNESS, GUN_DAMPING);
        private final Spring pitch = new Spring(GUN_STIFFNESS, GUN_DAMPING);
        private final Spring roll = new Spring(GUN_STIFFNESS, GUN_DAMPING);
        private final Spring soap = new Spring(SOAP_STIFFNESS, SOAP_DAMPING);

        /**
         * One tick of the holder's motion.
         *
         * @param turn         degrees turned right this tick
         * @param tilt         degrees the view tilted down this tick
         * @param strafe       speed to the right, blocks per tick
         * @param strafeChange change of that speed since the last tick
         */
        public void step(float turn, float tilt, float strafe, float strafeChange) {
            // Turning right swings the muzzle left, looking up drops it, strafing right leans it left.
            yaw.step(clampSway(turn * TURN_LAG), 0.0f);
            pitch.step(clampSway(tilt * PITCH_LAG), 0.0f);
            roll.step(clampSway(strafe * STRAFE_LEAN + turn * TURN_LEAN), 0.0f);
            yaw.clamp(MAX_SWAY_DEGREES);
            pitch.clamp(MAX_SWAY_DEGREES);
            roll.clamp(MAX_SWAY_DEGREES);
            // The soap lags the other way: a push to the right throws it to the left wall of the tank.
            soap.step(0.0f, -(strafeChange * SOAP_STRAFE_PUSH + turn * SOAP_TURN_PUSH));
            soap.clamp(1.0f);
        }

        /** Puts everything back at rest. */
        public void reset() {
            yaw.reset();
            pitch.reset();
            roll.reset();
            soap.reset();
        }

        /** Sideways sway between ticks, degrees. */
        public float yaw(float tickDelta) {
            return yaw.get(tickDelta);
        }

        /** Up/down sway between ticks, degrees. */
        public float pitch(float tickDelta) {
            return pitch.get(tickDelta);
        }

        /** Lean between ticks, degrees. */
        public float roll(float tickDelta) {
            return roll.get(tickDelta);
        }

        /** Soap slosh between ticks, -1 (thrown left) to 1 (thrown right). */
        public float soap(float tickDelta) {
            return soap.get(tickDelta);
        }

        private static float clampSway(float degrees) {
            return Math.max(-MAX_SWAY_DEGREES, Math.min(MAX_SWAY_DEGREES, degrees));
        }
    }
}
