package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.client.anim.Spring;
import com.example.bubblegun.ranger.core.WeaponCategory;

/**
 * The recoil of the weapon in hand and of the camera: damped springs kicked by each shot and stepped once per tick.
 * Each kind of weapon has its own {@link Feel}: bows are springy (they swing past rest and settle), pistols sharp
 * and quick, rifles steady enough to fire in rhythm, sniper rifles heavy and slow to come back. The camera's kick
 * is small and always returns by itself: the aim is never taken from the player.
 *
 * <p>A kick's size is exactly its peak: each spring is tuned once (by simulating one kick) so that a kick of
 * amplitude {@code a} swings it to {@code a} and back. Kicks in quick succession add up but are held within
 * {@link #STACK_LIMIT} times a single kick.
 */
public final class RecoilSprings {

    /** No spring goes past this many single kicks, however fast the shots come. */
    public static final float STACK_LIMIT = 2.5f;
    /** The camera never kicks further than this, degrees. */
    public static final float MAX_CAMERA_DEGREES = 3.0f;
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

        /** Springy: thrown forward as the string snaps, swinging past rest. */
        public static final Feel BOW = new Feel(-0.03f, 0.01f, 0.006f, 4.0f * DEGREES, 1.5f * DEGREES,
                5.0f * DEGREES, 0.3f, 0.1f, 0.32f, 0.78f, 0.4f, 0.6f);
        /** Mechanical: a hard thump into the shoulder. */
        public static final Feel CROSSBOW = new Feel(0.07f, 0.02f, 0.004f, 7.0f * DEGREES, 1.5f * DEGREES,
                3.0f * DEGREES, 1.0f, 0.3f, 0.3f, 0.62f, 0.35f, 0.6f);
        /** Sharp and quick: a big flip of the muzzle, back at once. */
        public static final Feel PISTOL = new Feel(0.06f, 0.015f, 0.004f, 9.0f * DEGREES, 2.5f * DEGREES,
                4.0f * DEGREES, 0.8f, 0.3f, 0.55f, 0.5f, 0.5f, 0.5f);
        /** Rhythmic: small, quick kicks that allow steady automatic fire. */
        public static final Feel RIFLE = new Feel(0.035f, 0.008f, 0.003f, 3.5f * DEGREES, 1.5f * DEGREES,
                2.0f * DEGREES, 0.35f, 0.2f, 0.45f, 0.58f, 0.45f, 0.55f);
        /** Heavy: a big, slow shove that takes its time to settle. */
        public static final Feel SNIPER = new Feel(0.12f, 0.03f, 0.006f, 14.0f * DEGREES, 2.0f * DEGREES,
                6.0f * DEGREES, 2.5f, 0.4f, 0.16f, 0.72f, 0.2f, 0.68f);

        /** The feel of a kind of weapon. */
        public static Feel of(WeaponCategory category) {
            return switch (category) {
                case BOW -> BOW;
                case CROSSBOW -> CROSSBOW;
                case PISTOL -> PISTOL;
                case RIFLE -> RIFLE;
                case SNIPER -> SNIPER;
            };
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
