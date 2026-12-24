package com.example.bubblegun.client.anim.motion.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.warrior.WarriorMove;
import org.jetbrains.annotations.Nullable;

/**
 * Motion of the Tidal Breaker ({@code docs/TIDE_WEAPONS.md}): a huge two-handed hammer that still swings fast. Every
 * blow has its wind-up, strike, follow-through and recovery, timed to the moves of {@code WarriorSpecs.TIDAL_BREAKER}
 * (the strike lands on the move's impact tick):
 *
 * <ul>
 *   <li>light attacks (combo 1-3): fast side swings, right to left, back left to right, then a low sweep;</li>
 *   <li>heavy attack (combo 4): two-handed overhead, raised high and brought straight down into the ground;</li>
 *   <li>AIR: a plunge from the air, the head driven down to land with the holder (the landing wave's pose);</li>
 *   <li>CHARGE: cocked back over the shoulder in both hands while the whirlpool forms; CHARGED: the slam;</li>
 *   <li>SPECIAL, Tidal Impact: raised straight up (strike at tick 2), a breath, the slam at tick 18;</li>
 *   <li>World Tidebreaker ({@link #WORLD_POWER}): raised over the head for the long gathering, trembling, the slam
 *       at {@link #WORLD_SLAM_TICK} and a slow recovery.</li>
 * </ul>
 *
 * At rest the hammer lies on the shoulder, its head behind; sprinting, it is pulled back in one hand, head low behind
 * like a wake. It cannot block.
 */
public final class TidalBreakerMotion extends WeaponMotion {

    public static final TidalBreakerMotion INSTANCE = new TidalBreakerMotion();

    /**
     * The power World Tidebreaker is played with, under {@link WarriorMove#CHARGE} (a held move, so it lasts through
     * the raise): a full charge's power never reaches it.
     */
    public static final float WORLD_POWER = 100.0f;
    /** World Tidebreaker's slam, ticks after the raise began ({@code TideRules.WORLD_RAISE_TICKS}). */
    public static final float WORLD_SLAM_TICK = 40.0f;
    /** World Tidebreaker's whole gesture: the raise, the slam and the recovery ({@code WORLD_RECOVERY_TICKS}). */
    public static final float WORLD_TICKS = 56.0f;

    private static final float WALK_FREQUENCY = 0.6662f;
    private static final float REST_GRIP = 2.55f;
    private static final float REST_MAIN = -1.25f;
    private static final float REST_SUPPORT = -0.2f;
    private static final float REST_FIRST_PERSON_PITCH = 0.3f;

    private final Clip worldThird;
    private final Clip worldFirst;

    private TidalBreakerMotion() {
        clips(WarriorMove.EQUIP,
                // Lifted out of the hand, raised to show the core lighting (tick 11), and laid on the shoulder.
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, 0.3f, 7, -2.0f, 11, -2.7f, 15, -2.2f,
                                22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, 0.1f, 8, -1.8f, 11, -2.4f, 22, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, -1.3f, 7, 0.6f, 11, 1.2f, 15, 1.9f, 22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.Y, keys(0, -15, 8, 2, 11, 5, 15, 3, 22, 0))
                        .channel("item", Channel.PITCH, keys(0, -0.7f, 8, 0.9f, 11, 1.25f, 22,
                                REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.ROLL, keys(0, 0.4f, 11, -0.15f, 22, 0))
                        .build());
        clips(WarriorMove.COMBO_1,
                // Right to left: wound back to the right (0-5), across through the blow at tick 7, carried on to
                // the left (to 10) and back to the shoulder.
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.2f, 7, -1.35f, 10, -1.05f,
                                16, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 5, 0.9f, 7, -0.6f, 10, -1.05f, 16, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.1f, 10, -1.0f,
                                16, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 5, 1.05f, 7, 0.1f, 16, 0.5f))
                        .channel("body", Channel.YAW, keys(0, 0, 5, -0.8f, 7, 0.45f, 10, 0.95f, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 5, 0.3f, 7, 0.0f, 10, -0.15f,
                                16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.YAW, keys(0, 0, 5, -1.05f, 7, 0.55f, 10, 1.3f, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.25f, 10, 0.1f,
                                16, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 5, 7, 7, -3, 10, -10, 16, 0))
                        .build());
        clips(WarriorMove.COMBO_2,
                // Back the other way: the head swung round behind the left shoulder, then left to right.
                Clip.builder(THIRD_PERSON, 16)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 5, -1.4f, 7, -1.3f, 10, -1.0f,
                                16, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, -0.4f, 5, -1.05f, 7, 0.35f, 10, 0.9f, 16, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 5, -1.3f, 10, -0.9f,
                                16, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 5, -0.2f, 7, 0.6f, 16, 0.5f))
                        .channel("body", Channel.YAW, keys(0, 0.4f, 5, 0.9f, 7, -0.3f, 10, -0.85f, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, 1.2f, 5, 0.4f, 7, 0.05f, 10, -0.1f, 16, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 16)
                        .channel("item", Channel.YAW, keys(0, 0.5f, 5, 1.15f, 7, -0.45f, 10, -1.25f, 16, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 5, 0.3f, 10, 0.15f,
                                16, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.X, keys(0, 0, 5, -8, 7, 2, 10, 9, 16, 0))
                        .build());
        clips(WarriorMove.COMBO_3,
                // A low sweep: crouched into the turn, the head skimming the ground through the blow at tick 8.
                Clip.builder(THIRD_PERSON, 18)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -0.9f, 8, -0.75f, 12, -0.8f,
                                18, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 6, 1.0f, 8, -0.2f, 12, -1.0f, 18, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -0.8f, 12, -0.7f,
                                18, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 6, 1.1f, 8, 0.3f, 18, 0.5f))
                        .channel("body", Channel.YAW, keys(0, 0, 6, -0.95f, 8, 0.2f, 12, 1.0f, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, -0.25f, 8, -0.45f, 12, -0.4f,
                                18, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 18)
                        .channel("item", Channel.YAW, keys(0, 0, 6, -1.0f, 8, 0.2f, 12, 1.2f, 18, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, -0.3f, 8, -0.45f,
                                12, -0.4f, 18, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, -4, 8, -6, 12, -5, 18, 0))
                        .channel("item", Channel.X, keys(0, 0, 6, 6, 8, 0, 12, -9, 18, 0))
                        .build());
        clips(WarriorMove.COMBO_4,
                // The overhead: both hands raise it high behind the head (to tick 10), a held breath, straight down
                // at tick 14, the head in the ground through the wave (to 20), and heaved back up.
                Clip.builder(THIRD_PERSON, 28)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 10, -3.0f, 12, -3.05f, 14, -0.45f,
                                20, -0.5f, 28, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 10, -2.9f, 12, -2.95f,
                                14, -0.55f, 20, -0.55f, 28, REST_SUPPORT))
                        .channel("main_arm", Channel.Z, keys(0, 0, 10, 1.0f, 14, -2.5f, 20, -2.0f, 28, 0))
                        .channel("support_arm", Channel.Z, keys(0, 0, 10, 1.0f, 14, -2.5f, 20, -2.0f, 28, 0))
                        .channel("body", Channel.YAW, keys(0, 0, 10, -0.2f, 14, 0.08f, 28, 0))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 10, 2.7f, 12, 2.75f, 13, 0.6f,
                                14, -1.25f, 20, -1.2f, 28, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 28)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 10, 1.9f, 12, 1.95f,
                                14, -1.3f, 20, -1.25f, 28, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 10, 8, 12, 8, 14, -8, 20, -7, 28, 0))
                        .channel("item", Channel.Z, keys(0, 0, 10, 2, 14, -4, 20, -3, 28, 0))
                        .build());
        clips(WarriorMove.AIR,
                // A plunge: raised as the holder rises, driven straight down to land with them at tick 10.
                Clip.builder(THIRD_PERSON, 22)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 6, -2.95f, 10, -0.3f, 16, -0.35f,
                                22, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 6, -2.85f, 10, -0.4f,
                                22, REST_SUPPORT))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 6, 2.6f, 9, 0.2f, 10, -1.35f,
                                16, -1.3f, 22, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 22)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 6, 1.8f, 10, -1.35f,
                                16, -1.25f, 22, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 6, 7, 10, -9, 22, 0))
                        .build());
        clips(WarriorMove.CHARGE,
                // Cocked back over the shoulder in both hands, turned away, while the whirlpool forms.
                Clip.builder(THIRD_PERSON, 20)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 20, -2.7f))
                        .channel("main_arm", Channel.YAW, keys(0, 0, 20, 0.4f))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 20, -2.6f))
                        .channel("body", Channel.YAW, keys(0, 0, 20, -0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 20, 2.4f))
                        .build(),
                Clip.builder(FIRST_PERSON, 20)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 20, 1.4f))
                        .channel("item", Channel.Y, keys(0, 0, 20, 3))
                        .channel("item", Channel.X, keys(0, 0, 20, 5))
                        .build());
        clips(WarriorMove.CHARGED,
                // Released: down from the cocked pose through the slam at tick 9, held in the ground, recovered.
                Clip.builder(THIRD_PERSON, 24)
                        .channel("main_arm", Channel.PITCH, keys(0, -2.7f, 6, -1.5f, 9, -0.3f, 16, -0.35f,
                                24, REST_MAIN))
                        .channel("main_arm", Channel.YAW, keys(0, 0.4f, 9, 0, 24, 0))
                        .channel("support_arm", Channel.PITCH, keys(0, -2.6f, 9, -0.4f, 16, -0.45f, 24, REST_SUPPORT))
                        .channel("body", Channel.YAW, keys(0, -0.5f, 9, 0.3f, 24, 0))
                        .channel("item", Channel.PITCH, keys(0, 2.4f, 6, 0.9f, 9, -1.35f, 16, -1.3f, 24, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 24)
                        .channel("item", Channel.PITCH, keys(0, 1.4f, 6, 0.5f, 9, -1.2f, 16, -1.15f,
                                24, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 3, 9, -7, 16, -6, 24, 0))
                        .channel("item", Channel.X, keys(0, 5, 9, 0, 24, 0))
                        .build());
        clips(WarriorMove.SPECIAL,
                // Tidal Impact: raised straight up at once (tick 2), held while the core spins up, the slam at
                // tick 18, the head in the ring wave, heaved back up.
                Clip.builder(THIRD_PERSON, 32)
                        .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 4, -3.0f, 15, -3.1f, 17, -2.0f,
                                18, -0.3f, 25, -0.3f, 32, REST_MAIN))
                        .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 4, -2.95f, 15, -3.05f,
                                18, -0.4f, 25, -0.4f, 32, REST_SUPPORT))
                        .channel("support_arm", Channel.YAW, keys(0, 0.5f, 4, 0.15f, 18, 0.3f, 32, 0.5f))
                        .channel("item", Channel.PITCH, keys(0, REST_GRIP, 4, 1.55f, 15, 1.62f, 17, 0.4f,
                                18, -1.3f, 25, -1.3f, 32, REST_GRIP))
                        .build(),
                Clip.builder(FIRST_PERSON, 32)
                        .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 4, 1.6f, 15, 1.65f,
                                18, -1.2f, 25, -1.15f, 32, REST_FIRST_PERSON_PITCH))
                        .channel("item", Channel.Y, keys(0, 0, 4, 5, 15, 6, 18, -7, 25, -6, 32, 0))
                        .build());
        worldThird = Clip.builder(THIRD_PERSON, WORLD_TICKS)
                // Raised slowly over the head (to tick 14), held up through the gathering, the slam at tick 40,
                // the head in the ground while the arena erupts, then heaved back up to the shoulder.
                .channel("main_arm", Channel.PITCH, keys(0, REST_MAIN, 14, -3.1f, 36, -3.15f, 38, -2.6f, 40, -0.3f,
                        48, -0.35f, 56, REST_MAIN))
                .channel("support_arm", Channel.PITCH, keys(0, REST_SUPPORT, 14, -3.05f, 36, -3.1f, 40, -0.4f,
                        48, -0.45f, 56, REST_SUPPORT))
                .channel("support_arm", Channel.YAW, keys(0, 0.5f, 14, 0.1f, 40, 0.3f, 56, 0.5f))
                .channel("main_arm", Channel.Z, keys(0, 0, 14, 1.5f, 36, 1.5f, 40, -2.5f, 48, -2.0f, 56, 0))
                .channel("support_arm", Channel.Z, keys(0, 0, 14, 1.5f, 36, 1.5f, 40, -2.5f, 48, -2.0f, 56, 0))
                .channel("item", Channel.PITCH, keys(0, REST_GRIP, 14, 1.6f, 36, 1.65f, 38, 0.9f, 39, 0.0f,
                        40, -1.3f, 48, -1.25f, 56, REST_GRIP))
                .build();
        worldFirst = Clip.builder(FIRST_PERSON, WORLD_TICKS)
                .channel("item", Channel.PITCH, keys(0, REST_FIRST_PERSON_PITCH, 14, 1.65f, 36, 1.7f, 40, -1.2f,
                        48, -1.15f, 56, REST_FIRST_PERSON_PITCH))
                .channel("item", Channel.Y, keys(0, 0, 14, 6, 36, 7, 40, -7, 48, -6, 56, 0))
                .channel("item", Channel.Z, keys(0, 0, 14, 3, 36, 3, 40, -4, 48, -3, 56, 0))
                .build();
    }

    /** Whether an input is World Tidebreaker (played under {@link WarriorMove#CHARGE} with {@link #WORLD_POWER}). */
    public static boolean world(Input input) {
        return input.move() == WarriorMove.CHARGE && input.power() >= WORLD_POWER;
    }

    @Override
    @Nullable
    protected Clip variant(Input input, boolean firstPerson) {
        if (!world(input)) {
            return null;
        }
        return firstPerson ? worldFirst : worldThird;
    }

    @Override
    protected void restThirdPerson(Input input, Pose out) {
        float sway = stride(input, WALK_FREQUENCY, 0.15f);
        if (input.sprinting()) {
            // Pulled back in one hand, the head low behind like a wake.
            out.set(MAIN, Channel.PITCH, 0.5f + sway * 0.5f);
            out.set(SUPPORT, Channel.PITCH, -0.4f - sway);
            out.set(GRIP, Channel.PITCH, -0.35f);
        } else {
            float breathe = (float) Math.sin(input.time() * 0.07f) * 0.03f;
            out.set(MAIN, Channel.PITCH, REST_MAIN + sway + breathe);
            out.set(SUPPORT, Channel.PITCH, REST_SUPPORT + sway + breathe);
            out.set(SUPPORT, Channel.YAW, 0.1f);
            out.set(GRIP, Channel.PITCH, REST_GRIP - sway * 0.2f);
        }
    }

    @Override
    protected void restFirstPerson(Input input, Pose out) {
        float bob = (float) Math.sin(input.time() * 0.07f) * 0.3f;
        float step = stride(input, WALK_FREQUENCY, 1.4f);
        out.set(ITEM, Channel.PITCH, REST_FIRST_PERSON_PITCH - step * 0.03f);
        out.set(ITEM, Channel.Y, bob + Math.abs(step) * 0.8f);
        if (input.sprinting()) {
            out.set(ITEM, Channel.PITCH, -0.2f);
            out.set(ITEM, Channel.Y, -6.0f + step);
            out.set(ITEM, Channel.X, 3.0f);
            out.set(ITEM, Channel.ROLL, 0.35f);
        }
    }

    @Override
    protected float supportRelease(Input input) {
        // Sprinting it is pulled along in one hand; everything else is two-handed.
        return input.move() == null && input.sprinting() ? 1.0f : 0.0f;
    }

    @Override
    protected void holdFirstPerson(Pose out) {
        // Gripped near the head so it stays in view, low and right of the crosshair, leaning in a little.
        out.add(ITEM, Channel.Z, 3.0f);
        out.add(ITEM, Channel.X, 5.0f);
        out.add(ITEM, Channel.Y, -3.0f);
        out.add(ITEM, Channel.ROLL, -0.3f);
    }

    @Override
    public float blendTicks(Input input) {
        return super.blendTicks(input) * 1.2f;
    }

    @Override
    public float firstPersonScale() {
        // Its head is bigger than the maul's: drawn a little smaller still so it frames the view.
        return 0.62f;
    }
}
