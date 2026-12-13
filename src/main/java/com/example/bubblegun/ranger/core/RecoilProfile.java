package com.example.bubblegun.ranger.core;

/**
 * How a ranger weapon kicks when it fires, for the client: how far the camera climbs and wanders, how far the model
 * is thrown back and rolled, and the spring that brings everything back. Purely visual and kept gentle: the camera
 * never moves far enough to take the aim away from the player.
 *
 * @param pitchKick   camera climb per shot, degrees (at most {@link #MAX_PITCH_KICK})
 * @param yawKick     largest sideways wander per shot, degrees, either way
 * @param kickBack    how far the model is thrown back towards the eye, blocks
 * @param roll        how far the model rolls, degrees
 * @param stiffness   stiffness of the spring that brings the model back (higher: snappier)
 * @param damping     damping of that spring (low against the stiffness: it wobbles, as a bow does)
 * @param shake       camera shake 0..1
 * @param energyPulse strength 0..1 of the extra light pulse of energy weapons (0 for plain mechanisms)
 * @param chargedScale how much stronger a fully charged shot kicks
 */
public record RecoilProfile(float pitchKick, float yawKick, float kickBack, float roll, float stiffness,
                            float damping, float shake, float energyPulse, float chargedScale) {

    /** The largest camera climb any weapon has per shot, degrees. */
    public static final float MAX_PITCH_KICK = 4.0f;

    /** Springy and soft: the bow flexes and settles. */
    public static final RecoilProfile BOW = new RecoilProfile(0.6f, 0.15f, 0.06f, 2.5f, 120.0f, 7.0f, 0.0f, 0.0f,
            1.6f);
    /** A mechanical thump and the mechanism snapping back. */
    public static final RecoilProfile CROSSBOW = new RecoilProfile(1.3f, 0.3f, 0.10f, 3.0f, 170.0f, 15.0f, 0.1f,
            0.0f, 1.5f);
    /** Sharp and quick. */
    public static final RecoilProfile PISTOL = new RecoilProfile(1.6f, 0.5f, 0.12f, 6.0f, 320.0f, 22.0f, 0.05f, 0.0f,
            1.8f);
    /** Small, rhythmic kicks. */
    public static final RecoilProfile RIFLE = new RecoilProfile(0.65f, 0.35f, 0.05f, 1.5f, 240.0f, 20.0f, 0.03f,
            0.0f, 1.5f);
    /** Heavy and slow to settle. */
    public static final RecoilProfile SNIPER = new RecoilProfile(3.0f, 0.6f, 0.24f, 4.0f, 90.0f, 13.0f, 0.3f, 0.0f,
            1.3f);

    public RecoilProfile {
        requireRange(pitchKick, 0.0f, MAX_PITCH_KICK, "pitch kick");
        requireRange(yawKick, 0.0f, MAX_PITCH_KICK, "yaw kick");
        requireRange(kickBack, 0.0f, 1.0f, "kick back");
        requireRange(roll, 0.0f, 45.0f, "roll");
        requireRange(stiffness, 1.0f, 2000.0f, "stiffness");
        requireRange(damping, 0.0f, 200.0f, "damping");
        requireRange(shake, 0.0f, 1.0f, "shake");
        requireRange(energyPulse, 0.0f, 1.0f, "energy pulse");
        requireRange(chargedScale, 1.0f, 3.0f, "charged scale");
    }

    private static void requireRange(float value, float min, float max, String what) {
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException(what + " must be within " + min + ".." + max + ", was " + value);
        }
    }

    /** The usual kick of a weapon category. */
    public static RecoilProfile of(WeaponCategory category) {
        return switch (category) {
            case BOW -> BOW;
            case CROSSBOW -> CROSSBOW;
            case PISTOL -> PISTOL;
            case RIFLE -> RIFLE;
            case SNIPER -> SNIPER;
        };
    }

    /**
     * This kick made {@code factor} times as strong (camera, model and shake; the spring stays), kept within the
     * comfortable limits.
     */
    public RecoilProfile scaled(float factor) {
        float safe = Float.isFinite(factor) ? Math.max(0.0f, factor) : 1.0f;
        return new RecoilProfile(Math.min(MAX_PITCH_KICK, pitchKick * safe), Math.min(MAX_PITCH_KICK, yawKick * safe),
                Math.min(1.0f, kickBack * safe), Math.min(45.0f, roll * safe), stiffness, damping,
                Math.min(1.0f, shake * safe), energyPulse, chargedScale);
    }

    /** This kick with an energy pulse of the given strength 0..1. */
    public RecoilProfile withEnergyPulse(float strength) {
        float safe = Float.isFinite(strength) ? Math.max(0.0f, Math.min(1.0f, strength)) : 0.0f;
        return new RecoilProfile(pitchKick, yawKick, kickBack, roll, stiffness, damping, shake, safe, chargedScale);
    }

    /**
     * The camera climb of one shot. An uncharged shot kicks {@link #pitchKick()}; a drawn or charged one kicks more
     * the stronger it is, {@link #chargedScale()} times as hard at a full charge, never beyond
     * {@link #MAX_PITCH_KICK}.
     *
     * @param charged whether the shot was drawn or charged
     * @param power   its draw or charge 0..1 (ignored for uncharged shots)
     */
    public float pitchFor(boolean charged, float power) {
        if (!charged) {
            return pitchKick;
        }
        float safe = Float.isFinite(power) ? Math.max(0.0f, Math.min(1.0f, power)) : 0.0f;
        float scale = 1.0f + (chargedScale - 1.0f) * safe * safe;
        return Math.min(MAX_PITCH_KICK, pitchKick * scale);
    }
}
