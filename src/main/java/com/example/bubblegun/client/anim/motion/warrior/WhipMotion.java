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
         * a command to the minions.
         */
        COMMAND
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

    /** The motion of the whips whose ability commands the minions. */
    public static final WhipMotion COMMAND = new WhipMotion(Special.COMMAND);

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
        }, switch (special) {
            case COMMAND -> commandFirstPerson();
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
