package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;

/**
 * Motion of a summoner's whip: the handle in the main hand, the lash following it (drawn from where the handle
 * has pointed lately, see {@link LashShape}). Every crack is the same gesture as a real whip's: the handle is
 * cocked back, driven forward and stopped dead, so the lash rolls out over it and its tip snaps straight at the
 * blow. The arm only moves the handle; the lash's loop, its unrolling and the crack all come from the handle
 * stopping.
 *
 * <ul>
 *   <li>Drawing it: the hand flicks the handle up and cracks it once to uncoil the lash.</li>
 *   <li>Attack: an overhead crack forward.</li>
 *   <li>Double attack: a forehand crack across, then a backhand one back.</li>
 *   <li>Spin: the arm out to the side and the body turning once, the lash sweeping all round, cracking thrice.</li>
 *   <li>From the air: a crack straight down ahead.</li>
 *   <li>Charge: the lash whirled overhead like a lasso, faster as the charge fills; released, the whirl turns
 *       into a huge overhead crack.</li>
 *   <li>The ability, by the whip's {@link Special}.</li>
 * </ul>
 * Whips never block, so they have no guard.
 */
public final class WhipMotion extends WeaponMotion {

    /** How a whip's ability looks. */
    public enum Special {
        /**
         * Whirling the lash overhead twice, then cracking it at a creature and pointing at it with the free hand:
         * a command to the minions (strike at 12 of 30 ticks).
         */
        COMMAND,
        /**
         * The whirl and the crack of a command, then both hands on the lash hauling on it twice, as if tightening
         * coils round the creature (strikes at 12, 18 and 24 of 32).
         */
        COIL,
        /**
         * Raising the lash high and bringing it down onto a creature, then spreading both arms as the lightning
         * flowers out from it (strikes at 12, 15 and 18 of 26).
         */
        BLOOM,
        /** The lash whirled overhead, then five quick chopping cracks down (strikes at 12 to 24 of 34, every 3). */
        STORM,
        /**
         * A heavy overhead slam into the ground, then three hauls upwards with both hands, as if tearing chains out
         * of the earth (strikes at 14, 18, 22 and 26 of 36).
         */
        EXECUTION,
        /**
         * Whirling the lash high and cracking it at the sky to call, the free hand pointing at the target; then a
         * huge crack down as the call is answered and a sweep after it (strikes at 10, 24 and 28 of 40).
         */
        WRATH,
        /**
         * Whirling the ribbon high and flinging it up to send the spirits, conducting them with both arms, then
         * three cracks as they dive (strikes at 8, 22, 25 and 28 of 40).
         */
        PARADE,
        /** Three quick cracks to the left, middle and right, a low one and a great overhead one (10 to 26 of 34). */
        DEVOUR,
        /**
         * A heavy slam into the ground, both arms raised three times to call the tentacles up and a last pull down
         * as the greatest one falls (strikes at 14, 19, 24, 29 and 34 of 44).
         */
        RISE,
        /**
         * The whip raised straight at the sky and held with the free hand as the seal opens, then five chops down
         * as the heavens strike (strikes at 12, then 20 to 32 every 3, of 44).
         */
        JUDGMENT,
        /**
         * The lash drawn round in a flat circle, cracked into the ground, then the free hand held out to keep time
         * still (strikes at 12, 16 and 20 of 30).
         */
        TIME,
        /**
         * The Sovereign's dominion: the whip raised to open the seal, whirled to open the rings, cracked out for
         * the chains, both arms raised to strengthen the minions, a crack to send them in, pointing up for the
         * crown and a last great slam (strikes at 8, 16, 22, 28, 34, 40 and 50 of 60).
         */
        DOMINION
    }

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_MAIN = -0.25f;
    /**
     * The handle's elevation in the fist, radians (0 level ahead, positive up, past a quarter turn pointing back):
     * at rest forward and down, the short lash hanging from it; cocked back over the shoulder for a crack.
     */
    private static final float REST_GRIP = -0.6f;
    private static final float COCKED_GRIP = 2.3f;
    /** Whirling overhead, the handle points nearly straight up so the lash circles flat above the head. */
    private static final float WHIRL_UP_GRIP = 1.3f;
    private static final float REST_FIRST_PERSON_PITCH = 0.25f;
    /** The whirl overhead of a charge: radians per tick of the arm's circling, empty and fully charged. */
    private static final float WHIRL_SLOW = 0.55f;
    private static final float WHIRL_FAST = 1.05f;
    /** Ticks a whip's charge takes to fill (every whip's spec: {@code charge(30)}). */
    private static final float CHARGE_TICKS = 30.0f;
    /** How far the arm circles while whirling: its yaw swing and the grip's roll. */
    private static final float WHIRL_YAW = 0.45f;
    private static final float WHIRL_GRIP = 0.6f;
    /** First person: how far the hand circles while whirling, pixels. */
    private static final float WHIRL_FIRST_PERSON = 5.0f;
    private static final float WHIRL_FIRST_PERSON_RAISE = 9.0f;

    /** The storm's strikes, ticks: five quick chops, every three ticks (before the motions, which use it). */
    private static final float[] STORM_STRIKES = {12, 15, 18, 21, 24};

    /** The motion of the whips whose ability commands the minions. */
    public static final WhipMotion COMMAND = new WhipMotion(Special.COMMAND);
    /** The motion of the whips whose ability binds a creature in coils. */
    public static final WhipMotion COIL = new WhipMotion(Special.COIL);
    /** The motion of the whips whose ability flowers out round a creature. */
    public static final WhipMotion BLOOM = new WhipMotion(Special.BLOOM);
    /** The motion of the whips whose ability brings down a storm of blows. */
    public static final WhipMotion STORM = new WhipMotion(Special.STORM);
    /** The motion of the whips whose ability tears chains out of the ground. */
    public static final WhipMotion EXECUTION = new WhipMotion(Special.EXECUTION);
    /** The motion of the whips whose ability calls a great beast down. */
    public static final WhipMotion WRATH = new WhipMotion(Special.WRATH);
    /** The motion of the whips whose ability sends spirits. */
    public static final WhipMotion PARADE = new WhipMotion(Special.PARADE);
    /** The motion of the whips whose ability bites again and again. */
    public static final WhipMotion DEVOUR = new WhipMotion(Special.DEVOUR);
    /** The motion of the whips whose ability raises things out of the ground. */
    public static final WhipMotion RISE = new WhipMotion(Special.RISE);
    /** The motion of the whips whose ability strikes from the sky. */
    public static final WhipMotion JUDGMENT = new WhipMotion(Special.JUDGMENT);
    /** The motion of the whips whose ability stops time. */
    public static final WhipMotion TIME = new WhipMotion(Special.TIME);
    /** The motion of the Sovereign's dominion. */
    public static final WhipMotion DOMINION = new WhipMotion(Special.DOMINION);

    private WhipMotion(Special special) {
        clips(WarriorMove.EQUIP,
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.2f, 4, -1.0f, 7, -2.4f, 10, -1.4f, 14, -0.8f,
                                20, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 7, 0.3f, 10, -0.2f, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.9f, 7, COCKED_GRIP, 9, 0.9f, 10, 0.05f, 14, -0.3f,
                                20, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.Y, keys(0, -12, 6, 6, 10, -2, 20, 0))
                        .channel("item", Channel.X, keys(0, 4, 10, 0, 20, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.4f, 6, 1.0f, 10, -0.2f, 20,
                                REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_1, overheadCrack(16, 7, 1.0f), firstPersonOverhead(16, 7, 1.0f));
        clips(WarriorMove.COMBO_2,
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -1.55f, 7, -1.45f, 10, -1.6f,
                                14, -1.45f, 17, -1.2f, 22, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 3, 1.0f, 5.5f, 0.2f, 7, -0.7f, 10, -1.1f,
                                12.5f, -0.2f, 14, 0.6f, 17, 0.8f, 22, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 3, -0.35f, 7, 0.3f, 10, 0.4f, 14, -0.3f, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, 0.1f, 14, 0.1f, 22, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 3, 0.6f, 7, -0.5f, 10, -0.7f, 14, 0.5f, 17, 0.5f,
                                22, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.X, keys(0, 0, 3, 8, 7, -8, 10, -10, 14, 7, 17, 8, 22, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 3, -0.9f, 7, 0.9f, 10, 1.1f, 14, -0.9f, 17, -0.8f,
                                22, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.1f, 14, 0.1f,
                                22, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.COMBO_3,
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -1.5f, 20, -1.5f, 24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 4, 0.7f, 20, 0.7f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 0.05f, 20, 0.05f, 24, REST_GRIP))
                        .channel("item", Channel.YAW, keys(0, 0, 4, 0.5f, 20, 0.5f, 24, 0))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.X, keys(0, 0, 4, 10, 9, -10, 11, 9, 13, -10, 15, 9, 17, -10,
                                20, 0, 24, 0))
                        .channel("item", Channel.YAW, keys(0, 0, 4, -1.0f, 9, 1.0f, 11, -0.9f, 13, 1.0f, 15, -0.9f,
                                17, 1.0f, 20, 0, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 0.0f, 20, 0.0f,
                                24, REST_FIRST_PERSON_PITCH))
                        .build());
        clips(WarriorMove.AIR,
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.9f, 6, -2.0f, 8, -0.9f,
                                11, -0.6f, 18, REST_MAIN))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, COCKED_GRIP, 6, 1.0f, 8, -0.7f,
                                11, -0.9f, 18, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.Y, keys(0, 0, 3, 12, 8, -7, 11, -6, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 1.2f, 8, -0.9f,
                                18, REST_FIRST_PERSON_PITCH))
                        .build());
        // The charge's whirl itself is added on top of the rest pose (see restThirdPerson), so it lasts as long
        // as the charge is held; the clip only raises the arm.
        clips(WarriorMove.CHARGE,
                Clip.builder(THIRD_PERSON, 5)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -2.7f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, WHIRL_UP_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 5)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.9f))
                        .build());
        clips(WarriorMove.CHARGED, chargedCrack(), firstPersonOverhead(22, 11, 1.3f));
        clips(WarriorMove.SPECIAL, switch (special) {
            case COMMAND -> commandThirdPerson();
            case COIL -> coilThirdPerson();
            case BLOOM -> bloomThirdPerson();
            case STORM -> stormThirdPerson();
            case EXECUTION -> executionThirdPerson();
            case WRATH -> wrathThirdPerson();
            case PARADE -> paradeThirdPerson();
            case DEVOUR -> devourThirdPerson();
            case RISE -> riseThirdPerson();
            case JUDGMENT -> judgmentThirdPerson();
            case TIME -> timeThirdPerson();
            case DOMINION -> dominionThirdPerson();
        }, switch (special) {
            case COMMAND -> commandFirstPerson();
            case COIL -> coilFirstPerson();
            case BLOOM -> bloomFirstPerson();
            case STORM -> stormFirstPerson();
            case EXECUTION -> executionFirstPerson();
            case WRATH -> wrathFirstPerson();
            case PARADE -> paradeFirstPerson();
            case DEVOUR -> devourFirstPerson();
            case RISE -> riseFirstPerson();
            case JUDGMENT -> judgmentFirstPerson();
            case TIME -> timeFirstPerson();
            case DOMINION -> dominionFirstPerson();
        });
    }

    /**
     * An overhead crack: the handle cocked back over the shoulder, driven forward and stopped as the blow lands at
     * {@code strike}; {@code strength} scales how far it is wound up.
     */
    private static Clip overheadCrack(float length, float strike, float strength) {
        float cocked = strike * 0.43f;
        float driven = strike * 0.78f;
        float follow = strike + (length - strike) * 0.35f;
        return Clip.builder(THIRD_PERSON, length)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, cocked, -2.8f * strength, driven, -1.9f,
                        strike, -1.25f, follow, -1.0f, length, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, cocked, 0.25f, strike, -0.1f, length, 0))
                .channel("body", Channel.YAW, keys(0, 0, cocked, 0.25f * strength, strike, -0.2f, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, cocked, COCKED_GRIP * strength, driven, 1.1f,
                        strike, 0.05f, follow, -0.3f, length, REST_GRIP))
                .build();
    }

    private static Clip firstPersonOverhead(float length, float strike, float strength) {
        float cocked = strike * 0.43f;
        float driven = strike * 0.78f;
        float follow = strike + (length - strike) * 0.35f;
        return Clip.builder(FIRST_PERSON, length)
                .channel("item", Channel.Y, keys(0, 0, cocked, 11 * strength, driven, 4, strike, -5, follow, -4,
                        length, 0))
                .channel("item", Channel.Z, keys(0, 0, cocked, 3 * strength, strike, -4, length, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, cocked, 1.1f * strength,
                        driven, 0.4f, strike, -0.6f, follow, -0.4f, length, REST_FIRST_PERSON_PITCH))
                .build();
    }

    /** The charged crack: out of the whirl overhead, cocked back further than ever and brought down hard. */
    private static Clip chargedCrack() {
        return Clip.builder(THIRD_PERSON, 22)
                .channel("main_arm", Channel.PITCH, keys(0, -2.7f, 3, -2.95f, 7, -2.2f, 9.5f, -1.4f, 11, -1.1f,
                        14, -0.9f, 22, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 3, 0.3f, 11, -0.15f, 22, 0))
                .channel("body", Channel.YAW, keys(0, 0, 3, 0.35f, 11, -0.3f, 22, 0))
                .channel("item", Channel.PITCH, keys(0, WHIRL_UP_GRIP, 3, 2.5f, 7, 1.6f, 9.5f, 0.6f, 11, 0.0f,
                        14, -0.35f, 22, REST_GRIP))
                .build();
    }

    /**
     * A command: the lash whirled overhead twice, cracked at the creature on the blow and held pointing at it, the
     * free hand pointing too.
     */
    private static Clip commandThirdPerson() {
        return Clip.builder(THIRD_PERSON, 30)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.6f, 9, -2.7f, 11, -1.5f, 12, -1.4f,
                        20, -1.45f, 30, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 4, WHIRL_YAW, 5.5f, -WHIRL_YAW, 7, WHIRL_YAW,
                        8.5f, -WHIRL_YAW, 10, 0.2f, 12, 0, 30, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 9, -0.6f, 12, -1.45f, 20, -1.4f, 30, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 12, -0.2f, 30, 0))
                .channel("body", Channel.YAW, keys(0, 0, 9, 0.25f, 12, -0.25f, 20, -0.2f, 30, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, WHIRL_UP_GRIP, 9, WHIRL_UP_GRIP, 10, 1.6f,
                        11.5f, 0.3f, 12, 0.05f, 20, 0.0f, 30, REST_GRIP))
                .channel("item", Channel.ROLL, keys(0, 0, 4, WHIRL_GRIP, 5.5f, -WHIRL_GRIP, 7, WHIRL_GRIP,
                        8.5f, -WHIRL_GRIP, 10, 0, 30, 0))
                .build();
    }

    private static Clip commandFirstPerson() {
        return Clip.builder(FIRST_PERSON, 30)
                .channel("item", Channel.Y, keys(0, 0, 3, 9, 9, 9, 11, -2, 12, -4, 20, -3, 30, 0))
                .channel("item", Channel.X, keys(0, 0, 4, 5, 5.5f, -5, 7, 5, 8.5f, -5, 10, 0, 30, 0))
                .channel("item", Channel.Z, keys(0, 0, 11, -3, 12, -5, 20, -4, 30, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.9f, 9, 0.9f, 11, -0.2f,
                        12, -0.35f, 20, -0.3f, 30, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip coilThirdPerson() {
        return Clip.builder(THIRD_PERSON, 32)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.6f, 9, -2.7f, 11, -1.5f, 12, -1.4f,
                        15, -1.3f, 16.5f, -1.0f, 18, -0.6f, 21, -1.3f, 22.5f, -1.0f, 24, -0.4f, 27, -0.6f,
                        32, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 4, WHIRL_YAW, 5.5f, -WHIRL_YAW, 7, WHIRL_YAW,
                        8.5f, -WHIRL_YAW, 10, 0.2f, 12, 0, 18, 0.25f, 21, 0.1f, 24, 0.35f, 32, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 12, -0.8f, 14, -1.3f, 18, -0.9f, 21, -1.3f,
                        24, -0.7f, 28, -0.4f, 32, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 14, 0.4f, 24, 0.5f, 32, 0))
                .channel("body", Channel.YAW, keys(0, 0, 9, 0.25f, 12, -0.25f, 18, 0.25f, 21, 0.0f, 24, 0.35f,
                        32, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, WHIRL_UP_GRIP, 9, WHIRL_UP_GRIP, 10, 1.6f,
                        11.5f, 0.3f, 12, 0.05f, 15, 0.0f, 18, 0.5f, 21, 0.0f, 24, 0.7f, 28, 0.2f, 32, REST_GRIP))
                .channel("item", Channel.ROLL, keys(0, 0, 4, WHIRL_GRIP, 5.5f, -WHIRL_GRIP, 7, WHIRL_GRIP,
                        8.5f, -WHIRL_GRIP, 10, 0, 32, 0))
                .build();
    }

    private static Clip coilFirstPerson() {
        return Clip.builder(FIRST_PERSON, 32)
                .channel("item", Channel.Y, keys(0, 0, 3, 9, 9, 9, 11, -2, 12, -4, 15, -1, 18, -2, 21, -1,
                        24, -2, 32, 0))
                .channel("item", Channel.X, keys(0, 0, 4, 5, 5.5f, -5, 7, 5, 8.5f, -5, 10, 0, 18, 2, 24, 3, 32, 0))
                .channel("item", Channel.Z, keys(0, 0, 11, -3, 12, -5, 16, -2, 18, 4, 21, -1, 24, 6, 32, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.9f, 9, 0.9f, 11, -0.2f,
                        12, -0.35f, 15, -0.1f, 18, 0.4f, 21, 0.0f, 24, 0.6f, 32, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip bloomThirdPerson() {
        return Clip.builder(THIRD_PERSON, 26)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -2.7f, 9, -2.9f, 11, -1.8f, 12, -1.0f,
                        13, -0.9f, 15, -1.1f, 18, -0.8f, 26, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 9, 0.1f, 12, 0.3f, 15, 0.45f, 18, 0.55f, 26, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 9, -0.4f, 12, -1.6f, 15, -1.7f, 18, -1.8f,
                        22, -1.5f, 26, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 12, -0.8f, 15, -0.9f, 18, -1.0f, 26, 0))
                .channel("body", Channel.YAW, keys(0, 0, 9, 0.2f, 12, -0.1f, 26, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 2.0f, 9, COCKED_GRIP, 11, 0.8f, 12, -0.3f,
                        15, -0.35f, 18, -0.5f, 26, REST_GRIP))
                .build();
    }

    private static Clip bloomFirstPerson() {
        return Clip.builder(FIRST_PERSON, 26)
                .channel("item", Channel.Y, keys(0, 0, 4, 10, 9, 12, 12, -6, 15, -4, 18, -7, 26, 0))
                .channel("item", Channel.X, keys(0, 0, 12, 0, 15, 2, 18, -2, 26, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.0f, 9, 1.2f, 12, -0.7f,
                        15, -0.5f, 18, -0.8f, 26, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip stormThirdPerson() {
        return Clip.builder(THIRD_PERSON, 34)
                .channel("main_arm", Channel.PITCH, keys(chops(REST_MAIN, -2.8f, -2.4f, -1.3f, 27, -0.9f, 34)))
                .channel("main_arm", Channel.YAW, keys(0, 0, 3, WHIRL_YAW, 4.5f, -WHIRL_YAW, 6, WHIRL_YAW,
                        7.5f, -WHIRL_YAW, 9, 0, 12, -0.2f, 15, 0.2f, 18, -0.2f, 21, 0.2f, 24, -0.1f, 34, 0))
                .channel("body", Channel.YAW, keys(0, 0, 10, 0.2f, 12, -0.2f, 15, 0.15f, 18, -0.2f, 21, 0.15f,
                        24, -0.25f, 34, 0))
                .channel("item", Channel.PITCH, keys(chops(REST_GRIP, WHIRL_UP_GRIP, 1.6f, 0.1f, 27, -0.3f, 34)))
                .channel("item", Channel.ROLL, keys(0, 0, 3, WHIRL_GRIP, 4.5f, -WHIRL_GRIP, 6, WHIRL_GRIP,
                        7.5f, -WHIRL_GRIP, 9, 0, 34, 0))
                .build();
    }

    private static Clip stormFirstPerson() {
        return Clip.builder(FIRST_PERSON, 34)
                .channel("item", Channel.Y, keys(chops(0, 10, 9, -5, 27, -3, 34)))
                .channel("item", Channel.X, keys(0, 0, 3, 5, 4.5f, -5, 6, 5, 7.5f, -5, 9, 0, 12, -4, 15, 4, 18, -4,
                        21, 4, 24, 0, 34, 0))
                .channel("item", Channel.PITCH, keys(chops(REST_FIRST_PERSON_PITCH, 0.9f, 1.1f, -0.6f, 27, -0.3f,
                        34)))
                .build();
    }

    /**
     * Keys for one channel of the storm: {@code rest} at the start and end, {@code raised} while the lash whirls
     * overhead, then for every chop {@code cocked} a tick and a half before it and {@code down} on it, settling
     * to {@code follow} at {@code followAt} and back to rest at {@code length}.
     */
    private static float[] chops(float rest, float raised, float cocked, float down, float followAt, float follow,
                                 float length) {
        float[] pairs = new float[2 * (3 + 2 * STORM_STRIKES.length + 2)];
        int index = 0;
        float[] times = new float[3 + 2 * STORM_STRIKES.length + 2];
        float[] values = new float[times.length];
        times[index] = 0;
        values[index++] = rest;
        times[index] = 3;
        values[index++] = raised;
        times[index] = 9;
        values[index++] = raised;
        for (float strike : STORM_STRIKES) {
            times[index] = strike - 1.5f;
            values[index++] = cocked;
            times[index] = strike;
            values[index++] = down;
        }
        times[index] = followAt;
        values[index++] = follow;
        times[index] = length;
        values[index] = rest;
        for (int key = 0; key < times.length; key++) {
            pairs[2 * key] = times[key];
            pairs[2 * key + 1] = values[key];
        }
        return pairs;
    }

    private static Clip executionThirdPerson() {
        return Clip.builder(THIRD_PERSON, 36)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.6f, 10, -2.95f, 12.5f, -1.6f,
                        14, -0.7f, 16, -0.6f, 18, -1.9f, 20, -0.6f, 22, -1.9f, 24, -0.6f, 26, -2.3f, 30, -1.2f,
                        36, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 10, -0.6f, 14, -0.3f, 16, -0.5f, 18, -1.5f,
                        20, -0.5f, 22, -1.5f, 24, -0.5f, 26, -1.9f, 30, -0.8f, 36, 0))
                .channel("body", Channel.YAW, keys(0, 0, 10, 0.35f, 14, -0.3f, 18, 0.1f, 22, -0.1f, 26, 0.2f,
                        36, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.0f, 10, 2.5f, 12.5f, 1.0f, 14, -0.9f,
                        16, -0.8f, 18, 0.6f, 20, -0.8f, 22, 0.6f, 24, -0.8f, 26, 1.0f, 30, 0.1f, 36, REST_GRIP))
                .build();
    }

    private static Clip executionFirstPerson() {
        return Clip.builder(FIRST_PERSON, 36)
                .channel("item", Channel.Y, keys(0, 0, 10, 12, 14, -9, 16, -8, 18, 4, 20, -6, 22, 5, 24, -6, 26, 8,
                        30, 0, 36, 0))
                .channel("item", Channel.Z, keys(0, 0, 10, 3, 14, -4, 18, 2, 22, 2, 26, 4, 36, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 10, 1.3f, 14, -1.0f, 16, -0.9f,
                        18, 0.5f, 20, -0.8f, 22, 0.6f, 24, -0.8f, 26, 0.9f, 36, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip wrathThirdPerson() {
        return Clip.builder(THIRD_PERSON, 40)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.9f, 8, -2.9f, 10, -2.5f, 20, -2.6f,
                        22, -2.95f, 23, -2.0f, 24, -1.1f, 26, -1.0f, 28, -1.3f, 31, -0.9f, 40, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 3, WHIRL_YAW, 4.5f, -WHIRL_YAW, 6, WHIRL_YAW,
                        7.5f, -WHIRL_YAW, 9, 0, 24, -0.1f, 26, 0.5f, 28, -0.6f, 31, -0.7f, 40, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 8, -1.2f, 10, -2.0f, 21, -2.0f, 24, -0.5f,
                        40, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 10, -0.2f, 21, -0.2f, 24, 0, 40, 0))
                .channel("body", Channel.YAW, keys(0, 0, 10, 0.15f, 22, 0.3f, 24, -0.35f, 28, -0.45f, 40, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 3, WHIRL_UP_GRIP, 8, WHIRL_UP_GRIP, 10, 1.0f,
                        20, 1.1f, 22, COCKED_GRIP, 23, 1.0f, 24, -0.2f, 26, -0.3f, 28, 0.1f, 31, -0.3f,
                        40, REST_GRIP))
                .channel("item", Channel.ROLL, keys(0, 0, 3, WHIRL_GRIP, 4.5f, -WHIRL_GRIP, 6, WHIRL_GRIP,
                        7.5f, -WHIRL_GRIP, 9, 0, 40, 0))
                .build();
    }

    private static Clip wrathFirstPerson() {
        return Clip.builder(FIRST_PERSON, 40)
                .channel("item", Channel.Y, keys(0, 0, 3, 10, 8, 12, 10, 8, 20, 8, 22, 12, 24, -6, 28, -5, 40, 0))
                .channel("item", Channel.X, keys(0, 0, 3, 5, 4.5f, -5, 6, 5, 7.5f, -5, 9, 0, 24, 0, 26, -4, 28, 6,
                        31, 5, 40, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.9f, 8, 0.9f, 10, 1.2f,
                        20, 1.2f, 22, 1.3f, 24, -0.6f, 28, -0.4f, 40, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip paradeThirdPerson() {
        return Clip.builder(THIRD_PERSON, 40)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 3, -2.8f, 6, -2.9f, 8, -2.5f, 14, -2.3f,
                        20, -2.6f, 22, -1.4f, 25, -1.5f, 28, -1.4f, 32, -1.1f, 40, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 2, WHIRL_YAW, 3.5f, -WHIRL_YAW, 5, WHIRL_YAW,
                        6.5f, -WHIRL_YAW, 8, 0, 12, 0.4f, 16, -0.4f, 20, 0.3f, 22, 0, 25, -0.5f, 28, 0.5f, 32, 0.3f,
                        40, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 6, -1.2f, 8, -2.2f, 20, -2.3f, 24, -1.6f, 30, -1.2f,
                        40, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 8, -0.6f, 14, -0.3f, 20, -0.6f, 30, -0.4f, 40, 0))
                .channel("body", Channel.YAW, keys(0, 0, 8, 0.1f, 22, -0.15f, 25, 0.2f, 28, -0.25f, 40, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, WHIRL_UP_GRIP, 6, WHIRL_UP_GRIP, 8, 1.0f,
                        20, 1.1f, 21, 0.8f, 22, 0.05f, 25, 0.0f, 28, 0.05f, 32, -0.2f, 40, REST_GRIP))
                .channel("item", Channel.ROLL, keys(0, 0, 2, WHIRL_GRIP, 3.5f, -WHIRL_GRIP, 5, WHIRL_GRIP,
                        6.5f, -WHIRL_GRIP, 8, 0, 12, 0.4f, 16, -0.4f, 20, 0, 40, 0))
                .build();
    }

    private static Clip paradeFirstPerson() {
        return Clip.builder(FIRST_PERSON, 40)
                .channel("item", Channel.Y, keys(0, 0, 3, 10, 8, 11, 20, 9, 22, -4, 25, -3, 28, -4, 40, 0))
                .channel("item", Channel.X, keys(0, 0, 2, 5, 3.5f, -5, 5, 5, 6.5f, -5, 8, 0, 12, 4, 16, -4, 20, 0,
                        25, -6, 28, 6, 32, 2, 40, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 3, 0.9f, 8, 1.2f, 20, 1.1f,
                        22, -0.4f, 25, -0.3f, 28, -0.4f, 40, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip devourThirdPerson() {
        return Clip.builder(THIRD_PERSON, 34)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.7f, 8.5f, -2.2f, 10, -1.4f,
                        12.5f, -2.1f, 14, -1.4f, 16.5f, -2.1f, 18, -1.4f, 20.5f, -1.9f, 22, -0.9f, 24.5f, -2.95f,
                        26, -1.0f, 29, -0.8f, 34, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 6, 0.2f, 10, -0.45f, 12.5f, 0.1f, 14, 0.0f,
                        16.5f, -0.2f, 18, 0.45f, 22, 0.0f, 26, -0.1f, 34, 0))
                .channel("body", Channel.YAW, keys(0, 0, 10, 0.25f, 14, 0.0f, 18, -0.25f, 22, 0.1f, 26, -0.2f, 34, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, COCKED_GRIP, 8.5f, 1.4f, 10, 0.05f,
                        12.5f, 1.3f, 14, 0.05f, 16.5f, 1.3f, 18, 0.05f, 20.5f, 1.2f, 22, -0.6f, 24.5f, 2.4f, 26, 0.0f,
                        29, -0.4f, 34, REST_GRIP))
                .build();
    }

    private static Clip devourFirstPerson() {
        return Clip.builder(FIRST_PERSON, 34)
                .channel("item", Channel.Y, keys(0, 0, 6, 11, 10, -4, 12.5f, 6, 14, -4, 16.5f, 6, 18, -4, 20.5f, 5,
                        22, -8, 24.5f, 12, 26, -6, 34, 0))
                .channel("item", Channel.X, keys(0, 0, 10, 6, 14, 0, 18, -6, 22, 0, 34, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.1f, 10, -0.5f, 12.5f, 0.8f,
                        14, -0.5f, 16.5f, 0.8f, 18, -0.5f, 20.5f, 0.7f, 22, -0.9f, 24.5f, 1.2f, 26, -0.6f,
                        34, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip riseThirdPerson() {
        return Clip.builder(THIRD_PERSON, 44)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.6f, 11, -2.95f, 12.5f, -1.8f,
                        14, -0.7f, 16, -0.8f, 19, -2.2f, 21, -1.3f, 24, -2.3f, 26, -1.3f, 29, -2.4f, 31, -2.8f,
                        34, -0.6f, 37, -0.7f, 44, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 11, -0.6f, 14, -0.3f, 16, -0.6f, 19, -2.2f,
                        21, -1.3f, 24, -2.3f, 26, -1.3f, 29, -2.4f, 31, -2.8f, 34, -0.6f, 44, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 19, -0.4f, 29, -0.5f, 34, 0, 44, 0))
                .channel("main_arm", Channel.YAW, keys(0, 0, 19, 0.3f, 29, 0.4f, 34, 0, 44, 0))
                .channel("body", Channel.YAW, keys(0, 0, 11, 0.35f, 14, -0.3f, 19, 0.0f, 34, -0.1f, 44, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.0f, 11, 2.5f, 12.5f, 1.0f, 14, -0.9f,
                        16, -0.8f, 19, 0.9f, 21, 0.2f, 24, 1.0f, 26, 0.2f, 29, 1.1f, 31, 1.8f, 34, -0.9f, 37, -0.8f,
                        44, REST_GRIP))
                .build();
    }

    private static Clip riseFirstPerson() {
        return Clip.builder(FIRST_PERSON, 44)
                .channel("item", Channel.Y, keys(0, 0, 11, 12, 14, -9, 16, -8, 19, 6, 21, -2, 24, 7, 26, -2, 29, 8,
                        31, 12, 34, -9, 37, -8, 44, 0))
                .channel("item", Channel.Z, keys(0, 0, 11, 3, 14, -4, 34, -5, 44, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 11, 1.3f, 14, -1.0f, 16, -0.9f,
                        19, 0.7f, 21, 0.0f, 24, 0.8f, 26, 0.0f, 29, 0.9f, 31, 1.3f, 34, -1.0f,
                        44, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip judgmentThirdPerson() {
        return Clip.builder(THIRD_PERSON, 44)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -2.9f, 10, -3.05f, 12, -2.9f, 18, -3.0f,
                        19, -2.4f, 20, -1.5f, 21.5f, -2.4f, 23, -1.5f, 24.5f, -2.4f, 26, -1.5f, 27.5f, -2.4f,
                        29, -1.5f, 30.5f, -2.8f, 32, -1.0f, 36, -0.8f, 44, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 4, -1.5f, 10, -2.8f, 18, -2.8f, 20, -1.2f,
                        32, -1.0f, 44, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 10, -0.3f, 18, -0.3f, 20, 0, 44, 0))
                .channel("body", Channel.YAW, keys(0, 0, 20, -0.1f, 26, 0.1f, 32, -0.2f, 44, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.5f, 18, 1.5f, 19, 1.3f, 20, 0.0f,
                        21.5f, 1.2f, 23, 0.0f, 24.5f, 1.2f, 26, 0.0f, 27.5f, 1.2f, 29, 0.0f, 30.5f, 1.9f, 32, -0.5f,
                        36, -0.4f, 44, REST_GRIP))
                .build();
    }

    private static Clip judgmentFirstPerson() {
        return Clip.builder(FIRST_PERSON, 44)
                .channel("item", Channel.Y, keys(0, 0, 4, 12, 18, 13, 20, -3, 21.5f, 6, 23, -3, 24.5f, 6, 26, -3,
                        27.5f, 6, 29, -3, 30.5f, 11, 32, -8, 44, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.3f, 18, 1.3f, 20, -0.3f,
                        21.5f, 0.8f, 23, -0.3f, 24.5f, 0.8f, 26, -0.3f, 27.5f, 0.8f, 29, -0.3f, 30.5f, 1.2f,
                        32, -0.9f, 44, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip timeThirdPerson() {
        return Clip.builder(THIRD_PERSON, 30)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 2, -1.5f, 9, -1.5f, 10.5f, -2.4f, 12, -0.9f,
                        14, -1.2f, 16, -1.0f, 18, -1.25f, 20, -1.0f, 24, -0.8f, 30, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 2, 0.8f, 4, -0.2f, 6, -0.8f, 8, 0.2f, 10, 0.6f,
                        12, 0.0f, 30, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 12, -0.6f, 14, -1.5f, 24, -1.5f, 30, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 14, -0.1f, 24, -0.1f, 30, 0))
                .channel("body", Channel.YAW, keys(0, 0, 4, 0.2f, 8, -0.2f, 12, 0.0f, 30, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 2, 0.15f, 9, 0.15f, 10.5f, 1.6f, 12, -0.7f,
                        14, -0.4f, 16, -0.6f, 18, -0.4f, 20, -0.6f, 30, REST_GRIP))
                .channel("item", Channel.YAW, keys(0, 0, 2, 0.6f, 4, 0.0f, 6, -0.6f, 8, 0.0f, 10, 0.4f, 12, 0, 30, 0))
                .build();
    }

    private static Clip timeFirstPerson() {
        return Clip.builder(FIRST_PERSON, 30)
                .channel("item", Channel.X, keys(0, 0, 2, 8, 4, 0, 6, -8, 8, 0, 10, 6, 12, 0, 30, 0))
                .channel("item", Channel.Y, keys(0, 0, 2, -2, 6, 2, 10, 9, 12, -7, 14, -4, 16, -6, 18, -4, 20, -6,
                        30, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 2, 0.1f, 9, 0.1f, 10.5f, 1.1f,
                        12, -0.8f, 20, -0.6f, 30, REST_FIRST_PERSON_PITCH))
                .build();
    }

    private static Clip dominionThirdPerson() {
        return Clip.builder(THIRD_PERSON, 60)
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -3.0f, 8, -2.7f, 12, -2.9f, 16, -2.8f,
                        20, -2.4f, 22, -1.5f, 25, -1.6f, 28, -2.9f, 31, -2.6f, 34, -1.2f, 37, -1.4f, 40, -2.6f,
                        45, -2.95f, 48, -2.2f, 50, -0.8f, 54, -0.7f, 60, REST_MAIN))
                .channel("main_arm", Channel.YAW, keys(0, 0, 12, 0, 13, WHIRL_YAW, 14, -WHIRL_YAW, 15, WHIRL_YAW,
                        16, 0, 22, 0.1f, 34, -0.2f, 40, 0, 60, 0))
                .channel("support_arm", Channel.PITCH, keys(0, 0, 5, -1.0f, 8, -2.6f, 16, -2.6f, 22, -1.0f,
                        28, -2.9f, 31, -2.4f, 34, -0.8f, 40, -1.4f, 45, -0.6f, 50, -0.3f, 60, 0))
                .channel("support_arm", Channel.YAW, keys(0, 0, 8, -0.7f, 16, -0.7f, 22, 0, 28, -0.4f, 34, 0, 60, 0))
                .channel("body", Channel.YAW, keys(0, 0, 8, 0.0f, 22, -0.15f, 28, 0.0f, 34, -0.3f, 40, 0.0f,
                        45, 0.35f, 50, -0.35f, 60, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 1.6f, 8, 1.2f, 12, WHIRL_UP_GRIP, 16,
                        WHIRL_UP_GRIP, 20, 1.6f, 22, 0.05f, 25, 0.0f, 28, 1.5f, 31, 1.3f, 33, 0.8f, 34, 0.0f,
                        37, -0.2f, 40, 1.3f, 45, 2.4f, 48, 1.2f, 50, -0.6f, 54, -0.7f, 60, REST_GRIP))
                .channel("item", Channel.ROLL, keys(0, 0, 12, 0, 13, WHIRL_GRIP, 14, -WHIRL_GRIP, 15, WHIRL_GRIP,
                        16, 0, 60, 0))
                .build();
    }

    private static Clip dominionFirstPerson() {
        return Clip.builder(FIRST_PERSON, 60)
                .channel("item", Channel.Y, keys(0, 0, 5, 12, 16, 12, 22, -3, 25, -2, 28, 12, 31, 10, 34, -5, 37, -4,
                        40, 10, 45, 13, 50, -9, 54, -8, 60, 0))
                .channel("item", Channel.X, keys(0, 0, 12, 0, 13, 5, 14, -5, 15, 5, 16, 0, 34, -3, 40, 0, 60, 0))
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 1.2f, 16, 1.2f, 22, -0.3f,
                        28, 1.2f, 34, -0.5f, 40, 1.1f, 45, 1.3f, 50, -1.0f, 60, REST_FIRST_PERSON_PITCH))
                .build();
    }

    /**
     * How far round the whirl of a charge is after {@code elapsed} ticks, radians: the circling speeds up from
     * {@link #WHIRL_SLOW} to {@link #WHIRL_FAST} while the charge fills, then keeps the fast pace.
     */
    private static float whirlAngle(float elapsed) {
        float filling = Math.min(elapsed, CHARGE_TICKS);
        float angle = WHIRL_SLOW * filling + (WHIRL_FAST - WHIRL_SLOW) * filling * filling / (2.0f * CHARGE_TICKS);
        return angle + WHIRL_FAST * Math.max(0.0f, elapsed - CHARGE_TICKS);
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.3f);
        out.set(MAIN, Channel.PITCH, (input.sprinting() ? 0.4f : REST_MAIN) + sway);
        out.set(SUPPORT, Channel.PITCH, -sway);
        // The handle bobs a little with the steps, the lash swinging from it.
        out.set(GRIP, Channel.PITCH, REST_GRIP - sway * 0.3f);
        out.set(GRIP, Channel.ROLL, (float) Math.sin(input.time() * 0.08f) * 0.06f);
        if (input.move() == WarriorMove.CHARGE) {
            float angle = whirlAngle(input.elapsed());
            out.set(MAIN, Channel.YAW, (float) Math.sin(angle) * WHIRL_YAW);
            out.set(GRIP, Channel.ROLL, (float) Math.cos(angle) * WHIRL_GRIP);
        }
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.08f) * 0.35f;
        float step = stride(input, WALK_FREQUENCY, 1.2f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH + step * 0.05f);
        out.set(ITEM, Channel.Y, (input.sprinting() ? -3.0f : 0.0f) + bob + Math.abs(step) * 0.6f);
        out.set(ITEM, Channel.ROLL, (float) Math.sin(input.time() * 0.08f) * 0.06f);
        if (input.move() == WarriorMove.CHARGE) {
            float angle = whirlAngle(input.elapsed());
            float raise = Math.min(1.0f, input.elapsed() / 5.0f);
            out.set(ITEM, Channel.X, (float) Math.sin(angle) * WHIRL_FIRST_PERSON * raise);
            out.set(ITEM, Channel.Y, WHIRL_FIRST_PERSON_RAISE * raise
                    + (float) Math.cos(angle) * WHIRL_FIRST_PERSON * 0.6f * raise);
        }
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // The handle sits low and to the side, so the lash hangs and cracks in the middle of the view.
        out.add(ITEM, Channel.Y, -1.5f);
        out.add(ITEM, Channel.X, 1.5f);
    }

    @Override
    public float bodySpin(Input input) {
        return input.move() == WarriorMove.COMBO_3 ? fullTurn(input, 6, 20, 24) : 0.0f;
    }

    @Override
    protected float bladeOrientation() {
        // A whip has no edge: the lash goes where the handle sends it.
        return 0.0f;
    }
}
