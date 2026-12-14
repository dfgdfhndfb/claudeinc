package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.WeaponCategory;

import java.util.Locale;

/**
 * Each weapon's "hand" in its shots, growing with its rarity: which BubbleFX effects its muzzle, trail and hit play
 * ({@code muzzle_<weapon>}, {@code trail_<weapon>}, {@code hit_<weapon>} from {@code tools/ranger_fx.py}), how its
 * projectile is drawn beyond its model (size, pulse, spin, bloom, tint) and how much stronger a full charge and a
 * critical hit look. Everything here is looks: damage, hitboxes and flight do not depend on it.
 */
public final class ShotLooks {

    /** The rank of the highest rarity (Supreme); ranks run from 0 (Common). */
    public static final int TOP_RANK = RangerRarity.SUPREME.ordinal();
    /** The second trail a full charge draws over the weapon's own (tinted by the weapon). */
    public static final String CHARGED_TRAIL = "trail_charged";
    /** The screen flash of a Supreme weapon's full charge (tinted by the weapon). */
    public static final String CHARGED_FLASH = "charged_flash";
    /** A full charge's projectile is drawn this much larger, and its trail and hit sized up as much. */
    public static final float CHARGED_SCALE = 1.35f;
    /** A full charge's muzzle effect is drawn this much larger. */
    public static final float CHARGED_MUZZLE_SCALE = 1.4f;
    /**
     * The strength of a normal shot's screen effects (shake, chromatic pulse, air ripple) against a full charge's 1:
     * the powerful shots are the ones that kick the screen.
     */
    public static final float NORMAL_SCREEN_STRENGTH = 0.35f;
    /** Each rank draws the projectile this much larger (Supreme: +18%). */
    private static final float SCALE_PER_RANK = 0.03f;
    /** A stand-in model (no model of the weapon's own) is tinted this far towards the weapon's colour. */
    private static final float STAND_IN_TINT = 0.45f;
    /** Stand-in models pulse from Rare up: this much of their size at Rare, more with each rank. */
    private static final float PULSE_FROM = 0.03f;
    private static final float PULSE_PER_RANK = 0.015f;
    /** Pulse rate at Common and its growth per rank, hertz. */
    private static final float PULSE_HERTZ = 2.0f;
    private static final float PULSE_HERTZ_PER_RANK = 0.5f;
    /** A weapon's own model pulses gently from Mythic up (its animation does the rest): share of its size. */
    private static final float OWN_MODEL_PULSE = 0.04f;
    /** Stand-in models spin round their flight from Epic up: degrees per second per rank above Rare. */
    private static final float SPIN_PER_RANK_DEGREES = 120.0f;
    /** Ranks from which projectiles bloom, stand-in models pulse, spin, and own models pulse. */
    private static final int BLOOM_RANK = RangerRarity.RARE.ordinal();
    private static final int PULSE_RANK = RangerRarity.RARE.ordinal();
    private static final int SPIN_RANK = RangerRarity.EPIC.ordinal();
    private static final int OWN_PULSE_RANK = RangerRarity.MYTHIC.ordinal();
    /** Shot volume at Common and its growth per rank (Supreme: 1.21 of Common's). */
    private static final float VOLUME_BASE = 0.85f;
    private static final float VOLUME_PER_RANK = 0.06f;
    /** The critical accent's size at Common and its growth per rank. */
    private static final float CRIT_PER_RANK = 0.08f;

    private ShotLooks() {
    }

    /**
     * How a projectile is drawn beyond its model.
     *
     * @param scale         size against the model as made (times the projectile's own scale)
     * @param pulse         how far its size swells and shrinks, share of its size (0 for none)
     * @param pulseHertz    how often it swells, per second
     * @param spinDegrees   how fast it turns round its flight, degrees per second (0 for not at all)
     * @param bloom         whether its glowing parts also bloom
     * @param tintShare     how far its model is tinted towards the weapon's colour (0 for its own texture)
     */
    public record Motion(float scale, float pulse, float pulseHertz, float spinDegrees, boolean bloom,
                         float tintShare) {

        /** Its size factor {@code seconds} into its flight (its scale with the pulse on top). */
        public float sizeAt(float seconds) {
            if (pulse <= 0.0f) {
                return scale;
            }
            return scale * (1.0f + pulse * (float) Math.sin(2.0 * Math.PI * pulseHertz * seconds));
        }

        /** How far it has turned round its flight {@code seconds} into it, degrees 0..360. */
        public float spinAt(float seconds) {
            float turned = spinDegrees * seconds % 360.0f;
            return turned < 0.0f ? turned + 360.0f : turned;
        }
    }

    /** The rank of a rarity: 0 for Common up to {@link #TOP_RANK} for Supreme. */
    public static int rank(RangerRarity rarity) {
        return rarity.ordinal();
    }

    /**
     * How a projectile of a weapon is drawn.
     *
     * @param rank     the weapon's rarity rank
     * @param charged  whether it is a full charge
     * @param ownModel whether it is drawn with the weapon's own shot model (which animates itself) rather than a
     *                 stand-in of its shape
     */
    public static Motion motion(int rank, boolean charged, boolean ownModel) {
        int r = clampRank(rank);
        float scale = (1.0f + SCALE_PER_RANK * r) * (charged ? CHARGED_SCALE : 1.0f);
        boolean bloom = r >= BLOOM_RANK || charged;
        if (ownModel) {
            float pulse = r >= OWN_PULSE_RANK ? OWN_MODEL_PULSE : 0.0f;
            return new Motion(scale, pulse, pulseHertz(r), 0.0f, bloom, 0.0f);
        }
        float pulse = r >= PULSE_RANK ? PULSE_FROM + PULSE_PER_RANK * (r - PULSE_RANK) : 0.0f;
        float spin = r >= SPIN_RANK ? SPIN_PER_RANK_DEGREES * (r - SPIN_RANK + 1) : 0.0f;
        return new Motion(scale, pulse, pulseHertz(r), spin, bloom, STAND_IN_TINT);
    }

    /**
     * Whether a weapon's full charges get the full treatment (a bigger projectile, a second trail, a flash): bows,
     * crossbows and sniper rifles, and every Supreme weapon.
     */
    public static boolean emphasisesCharge(WeaponCategory category, int rank) {
        return category == WeaponCategory.BOW || category == WeaponCategory.CROSSBOW
                || category == WeaponCategory.SNIPER || clampRank(rank) == TOP_RANK;
    }

    /** Whether a full charge of a weapon of this rank also flashes the screen (Supreme). */
    public static boolean flashesScreen(int rank) {
        return clampRank(rank) == TOP_RANK;
    }

    /** The strength of a shot's screen effects: full for a full charge, a share of it otherwise. */
    public static float screenStrength(boolean charged) {
        return charged ? 1.0f : NORMAL_SCREEN_STRENGTH;
    }

    /** A shot's volume against the weapon kind's, by the weapon's rank: rarer weapons sound weightier. */
    public static float volume(int rank) {
        return VOLUME_BASE + VOLUME_PER_RANK * clampRank(rank);
    }

    /** The size of a critical hit's accent by the weapon's rank. */
    public static float critScale(int rank) {
        return 1.0f + CRIT_PER_RANK * clampRank(rank);
    }

    /** A weapon's muzzle effect. */
    public static String muzzle(String weaponId) {
        return "muzzle_" + weaponId;
    }

    /** A weapon's projectile trail. */
    public static String trail(String weaponId) {
        return "trail_" + weaponId;
    }

    /** A weapon's projectile burst where it lands. */
    public static String hit(String weaponId) {
        return "hit_" + weaponId;
    }

    /** The critical accent of a weapon of a rarity ({@code crit_<rarity>}). */
    public static String crit(RangerRarity rarity) {
        return "crit_" + rarity.name().toLowerCase(Locale.ROOT);
    }

    /** The weapon's own shot model's name under {@code ranger/projectile/}. */
    public static String model(String weaponId) {
        return "shot/" + weaponId;
    }

    /** The looping animation of a weapon's own shot model. */
    public static String flyAnimation(String weaponId) {
        return "animation.ranger.shot." + weaponId + ".fly";
    }

    /**
     * Mixes a colour towards white: the tint of a model whose texture carries its own colours, moved {@code share}
     * of the way to {@code colour}.
     *
     * @param colour RGB (any alpha is ignored)
     * @param share  0 for white, 1 for the colour
     * @return opaque ARGB
     */
    public static int tint(int colour, float share) {
        float s = Math.max(0.0f, Math.min(1.0f, share));
        int red = mix(colour >> 16 & 0xFF, s);
        int green = mix(colour >> 8 & 0xFF, s);
        int blue = mix(colour & 0xFF, s);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int mix(int channel, float share) {
        return Math.round(255.0f + (channel - 255.0f) * share);
    }

    private static float pulseHertz(int rank) {
        return PULSE_HERTZ + PULSE_HERTZ_PER_RANK * rank;
    }

    private static int clampRank(int rank) {
        return Math.max(0, Math.min(TOP_RANK, rank));
    }
}
