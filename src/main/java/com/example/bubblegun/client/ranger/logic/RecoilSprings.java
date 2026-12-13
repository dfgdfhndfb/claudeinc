package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.client.anim.Spring;
import com.example.bubblegun.ranger.core.RecoilProfile;
import com.example.bubblegun.ranger.core.WeaponCategory;

/**
 * The recoil of the weapon in hand and of the camera: damped springs kicked by each shot and stepped once per tick.
 * Each weapon has its own {@link Feel}, made from its {@link RecoilProfile}: bows are springy (they swing past rest
 * and settle), pistols sharp and quick, rifles steady enough to fire in rhythm, sniper rifles heavy and slow to come
 * back. The camera's kick
 * is small and always returns by itself: the aim is never taken from the player.
 *
 * <p>A kick's size is exactly its peak: each spring is tuned once (by simulating one kick) so that a kick of
 * amplitude {@code a} swings it to {@code a} and back. Kicks in quick succession add up but are held within
 * {@link #STACK_LIMIT} times a single kick.
 */
public final class RecoilSprings {

    /** No spring goes past this many single kicks, however fast the shots come. */
    public static final float STACK_LIMIT = 2.5f;
    /** The camera never kicks further than this, degrees (the comfortable limit of every recoil profile). */
    public static final float MAX_CAMERA_DEGREES = RecoilProfile.MAX_PITCH_KICK;
    /** Below this every spring counts as at rest. */
    private static final float REST = 1.0e-4f;
    private static final int TUNING_TICKS = 60;
    private static final float DEGREES = (float) (Math.PI / 180.0);

    /**
     * How one kind of weapon kicks. Distances are blocks, angles radians, camera angles degrees.
     *
     * @param back            the weapon pushed back towards the camera (negative: thrown forward, as a bow)
     * @param up              the weapon pushed up
     * @param side            the weapon pushed sideways (either way at random)
     * @param pitch           the muzzle thrown up
     * @param yaw             the muzzle thrown sideways (either way at random)
     * @param roll            the weapon rolled (either way at random)
     * @param cameraPitch     the view kicked up, degrees
     * @param cameraYaw       the view kicked sideways, degrees
     * @param stiffness       how hard the weapon's springs pull back (higher: snappier)
     * @param damping         how much speed they keep each tick (close to 1: swings on)
     * @param cameraStiffness the camera's spring
     * @param cameraDamping   the camera's damping
     */
    public record Feel(float back, float up, float side, float pitch, float yaw, float roll, float cameraPitch,
                       float cameraYaw, float stiffness, float damping, float cameraStiffness, float cameraDamping) {

        /** One tick, seconds: the profile's springs are per second, these per tick. */
        private static final float TICK = 0.05f;
        /** The model's muzzle lifts this many times as far as the camera climbs. */
        private static final float MODEL_LIFT_PER_CAMERA = 5.0f;
        /** The muzzle's sideways throw per degree of the camera's wander. */
        private static final float MODEL_YAW_PER_CAMERA = 3.0f;
        /** The model's upward push and sideways push per block of its push back. */
        private static final float UP_PER_BACK = 0.25f;
        private static final float SIDE_PER_BACK = 0.06f;
        /** The camera's spring is a little softer than the weapon's. */
        private static final float CAMERA_SOFTNESS = 0.8f;
        /** Per-tick spring limits that keep the stepping stable and the motion visible. */
        private static final float MIN_STIFFNESS = 0.02f;
        private static final float MAX_STIFFNESS = 1.8f;
        private static final float MIN_DAMPING = 0.05f;
        private static final float MAX_DAMPING = 0.98f;

        /**
         * The feel of a weapon from its recoil profile: the profile's spring (stiffness and damping per second)
         * stepped per tick, the camera's climb and wander as given, and the model's motion grown from them. A bow
         * is thrown forward as its string snaps rather than back.
         */
        public static Feel of(RecoilProfile profile, WeaponCategory category) {
            float stiffness = clamp(profile.stiffness() * TICK * TICK, MIN_STIFFNESS, MAX_STIFFNESS);
            float damping = clamp((float) Math.exp(-profile.damping() * TICK), MIN_DAMPING, MAX_DAMPING);
            float back = category == WeaponCategory.BOW ? -profile.kickBack() : profile.kickBack();
            return new Feel(back, profile.kickBack() * UP_PER_BACK, profile.kickBack() * SIDE_PER_BACK,
                    profile.pitchKick() * MODEL_LIFT_PER_CAMERA * DEGREES,
                    profile.yawKick() * MODEL_YAW_PER_CAMERA * DEGREES, profile.roll() * DEGREES,
                    profile.pitchKick(), profile.yawKick(), stiffness, damping,
                    clamp(stiffness * CAMERA_SOFTNESS, MIN_STIFFNESS, MAX_STIFFNESS), damping);
        }

        /** The usual feel of a kind of weapon (its category's recoil profile). */
        public static Feel of(WeaponCategory category) {
            return of(RecoilProfile.of(category), category);
        }

        private static float clamp(float value, float min, float max) {
            return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
        }

        /** This feel with every amplitude multiplied (the springs' character kept). */
        public Feel scaled(float factor) {
            float f = Float.isFinite(factor) ? Math.max(0.0f, factor) : 1.0f;
            return new Feel(back * f, up * f, side * f, pitch * f, yaw * f, roll * f, cameraPitch * f,
                    cameraYaw * f, stiffness, damping, cameraStiffness, cameraDamping);
        }
    }

    /**
     * The weapon's recoil this frame: distances in blocks (back towards the camera), angles in radians.
     *
     * @param side  sideways push
     * @param up    upward push
     * @param back  push towards the camera
     * @param yaw   muzzle thrown sideways
     * @param pitch muzzle thrown up
     * @param roll  roll
     */
    public record Offset(float side, float up, float back, float yaw, float pitch, float roll) {

        /** No recoil. */
        public static final Offset NONE = new Offset(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    private Feel feel;
    private Spring back;
    private Spring up;
    private Spring side;
    private Spring pitch;
    private Spring yaw;
    private Spring roll;
    private Spring cameraPitch;
    private Spring cameraYaw;
    /** Peak swing of a spring per unit of push, for the weapon's and the camera's springs. */
    private float weaponPeak;
    private float cameraPeak;

    /** Springs at rest with the given feel. */
    public RecoilSprings(Feel feel) {
        configure(feel);
    }

    /** The feel the springs have now. */
    public Feel feel() {
        return feel;
    }

    /**
     * Gives the springs another feel (another weapon was drawn). Changing to the feel they already have keeps them
     * swinging; another one starts them at rest.
     */
    public void configure(Feel next) {
        if (next.equals(feel)) {
            return;
        }
        feel = next;
        back = new Spring(next.stiffness(), next.damping());
        up = new Spring(next.stiffness(), next.damping());
        side = new Spring(next.stiffness(), next.damping());
        pitch = new Spring(next.stiffness(), next.damping());
        yaw = new Spring(next.stiffness(), next.damping());
        roll = new Spring(next.stiffness(), next.damping());
        cameraPitch = new Spring(next.cameraStiffness(), next.cameraDamping());
        cameraYaw = new Spring(next.cameraStiffness(), next.cameraDamping());
        weaponPeak = peakPerPush(next.stiffness(), next.damping());
        cameraPeak = peakPerPush(next.cameraStiffness(), next.cameraDamping());
    }

    /**
     * One shot's kick, carried by the next {@link #step}.
     *
     * @param strength how hard (1 = an ordinary shot; a charged one more); negative or not a number kicks nothing
     * @param sideways which way it throws sideways, -1 (left) .. 1 (right), usually random
     */
    public void kick(float strength, float sideways) {
        if (!(strength > 0.0f) || !Float.isFinite(strength)) {
            return;
        }
        float lateral = Float.isFinite(sideways) ? Math.max(-1.0f, Math.min(1.0f, sideways)) : 0.0f;
        float weapon = strength / weaponPeak;
        float camera = strength / cameraPeak;
        back.shove(feel.back() * weapon);
        up.shove(feel.up() * weapon);
        side.shove(feel.side() * lateral * weapon);
        pitch.shove(feel.pitch() * weapon);
        yaw.shove(feel.yaw() * lateral * weapon);
        roll.shove(feel.roll() * lateral * weapon);
        cameraPitch.shove(feel.cameraPitch() * camera);
        cameraYaw.shove(feel.cameraYaw() * lateral * camera);
    }

    /** Moves the springs on by one tick. */
    public void step() {
        back.step(0.0f, 0.0f);
        up.step(0.0f, 0.0f);
        side.step(0.0f, 0.0f);
        pitch.step(0.0f, 0.0f);
        yaw.step(0.0f, 0.0f);
        roll.step(0.0f, 0.0f);
        cameraPitch.step(0.0f, 0.0f);
        cameraYaw.step(0.0f, 0.0f);
        limit();
    }

    /** The weapon's recoil between the last two ticks. */
    public Offset weapon(float tickDelta) {
        return new Offset(side.get(tickDelta), up.get(tickDelta), back.get(tickDelta), yaw.get(tickDelta),
                pitch.get(tickDelta), roll.get(tickDelta));
    }

    /** How far the view is kicked up between the last two ticks, degrees. */
    public float cameraPitch(float tickDelta) {
        return cameraPitch.get(tickDelta);
    }

    /** How far the view is kicked sideways between the last two ticks, degrees. */
    public float cameraYaw(float tickDelta) {
        return cameraYaw.get(tickDelta);
    }

    /** Whether everything has settled (nothing to draw). */
    public boolean resting() {
        return Math.abs(back.get(1.0f)) < REST && Math.abs(pitch.get(1.0f)) < REST
                && Math.abs(up.get(1.0f)) < REST && Math.abs(yaw.get(1.0f)) < REST
                && Math.abs(roll.get(1.0f)) < REST && Math.abs(side.get(1.0f)) < REST
                && Math.abs(cameraPitch.get(1.0f)) < REST && Math.abs(cameraYaw.get(1.0f)) < REST;
    }

    /** Back to rest at once. */
    public void reset() {
        back.reset();
        up.reset();
        side.reset();
        pitch.reset();
        yaw.reset();
        roll.reset();
        cameraPitch.reset();
        cameraYaw.reset();
    }

    private void limit() {
        back.clamp(Math.abs(feel.back()) * STACK_LIMIT);
        up.clamp(feel.up() * STACK_LIMIT);
        side.clamp(feel.side() * STACK_LIMIT);
        pitch.clamp(feel.pitch() * STACK_LIMIT);
        yaw.clamp(feel.yaw() * STACK_LIMIT);
        roll.clamp(feel.roll() * STACK_LIMIT);
        cameraPitch.clamp(Math.min(MAX_CAMERA_DEGREES, feel.cameraPitch() * STACK_LIMIT));
        cameraYaw.clamp(Math.min(MAX_CAMERA_DEGREES, feel.cameraYaw() * STACK_LIMIT));
    }

    /** How far a spring at rest swings, at its peak, from one push of 1. */
    static float peakPerPush(float stiffness, float damping) {
        Spring probe = new Spring(stiffness, damping);
        probe.step(0.0f, 1.0f);
        float peak = Math.abs(probe.get(1.0f));
        for (int tick = 0; tick < TUNING_TICKS; tick++) {
            probe.step(0.0f, 0.0f);
            peak = Math.max(peak, Math.abs(probe.get(1.0f)));
        }
        return Math.max(peak, 1.0e-3f);
    }
}
