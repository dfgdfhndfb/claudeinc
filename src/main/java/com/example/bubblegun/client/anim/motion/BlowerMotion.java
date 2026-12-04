package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Clip;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;

/**
 * Motion of the bubble blower, for a right hand (the game mirrors yaw, roll and sideways offsets for the left).
 * Raising it to the mouth and lowering it again are smoothed by an
 * {@link com.example.bubblegun.client.anim.Inertializer} keyed by whether the holder is blowing.
 *
 * <ul>
 *   <li>Third person ({@link #THIRD_PERSON}): blowing, the arm comes up in front of the chin and follows where
 *       the head looks, puffing in rhythm; otherwise the arm keeps its usual pose.</li>
 *   <li>First person ({@link #FIRST_PERSON}): a slow idle bob and sway; blowing, the blower moves to the middle of
 *       the view under the bubble, puffs, and trembles in the hand once the bubble gets big.</li>
 * </ul>
 */
public final class BlowerMotion {

    /**
     * What the motion depends on.
     *
     * @param blowing   whether the holder is blowing with this blower
     * @param heldTicks ticks spent blowing, with the frame's fraction
     * @param growth    how far the bubble on the blower has grown, 0..1
     * @param time      the holder's age in ticks, with the frame's fraction
     * @param headPitch head pitch of the model, radians (third person only)
     * @param headYaw   head yaw of the model, radians (third person only)
     * @param armPitch  the arm's usual pitch when not blowing, radians (third person only)
     * @param armYaw    the arm's usual yaw when not blowing, radians (third person only)
     * @param armRoll   the arm's usual roll when not blowing, radians (third person only)
     */
    public record Input(boolean blowing, float heldTicks, float growth, float time, float headPitch, float headYaw,
                        float armPitch, float armYaw, float armRoll) {
    }

    public static final Rig THIRD_PERSON = Rig.of("arm");
    public static final Rig FIRST_PERSON = Rig.of("item");

    private static final int ARM = THIRD_PERSON.part("arm");
    private static final int ITEM = FIRST_PERSON.part("item");

    /** Arm raised to just under horizontal: the fist ends up in front of the chin. */
    private static final float ARM_RAISE = 1.35f;
    private static final float ARM_INWARD = 0.45f;
    private static final float ARM_PUFF = 0.03f;
    private static final float RAISE_TICKS = 6.0f;
    /** Raising the blower to the mouth in first person: to the middle, a little lower and further, tilted. */
    private static final Clip RAISE_1P = Clip.builder(FIRST_PERSON, RAISE_TICKS)
            .channel("item", Channel.X, k -> k.key(0, 0.0f).key(RAISE_TICKS, -4.5f))
            .channel("item", Channel.Y, k -> k.key(0, 0.0f).key(RAISE_TICKS, -0.96f))
            .channel("item", Channel.Z, k -> k.key(0, 0.0f).key(RAISE_TICKS, -1.9f))
            .channel("item", Channel.PITCH, k -> k.key(0, 0.0f).key(RAISE_TICKS, -0.105f))
            .build();
    private static final float IDLE_BOB = 0.19f;
    private static final float IDLE_SWAY = 0.026f;
    private static final float PUFF = 0.19f;
    private static final float BIG_FROM_GROWTH = 0.5f;
    private static final float MAX_SHAKE = 0.1f;
    /** How long raising or lowering takes when blowing starts or stops, in ticks. */
    public static final float BLEND_TICKS = 5.0f;

    private BlowerMotion() {
    }

    /** Sets the third person arm pose (right arm). */
    public static void thirdPerson(Input input, Pose out) {
        out.reset();
        if (!input.blowing()) {
            out.set(ARM, Channel.PITCH, input.armPitch());
            out.set(ARM, Channel.YAW, input.armYaw());
            out.set(ARM, Channel.ROLL, input.armRoll());
            return;
        }
        float raise = Math.min(1.0f, input.heldTicks() / RAISE_TICKS);
        float puff = (float) Math.sin(input.heldTicks() * 0.9f) * ARM_PUFF * raise;
        float pitch = input.headPitch() - ARM_RAISE;
        out.set(ARM, Channel.PITCH, Math.max(-2.6f, Math.min(-0.4f, pitch)) + puff);
        out.set(ARM, Channel.YAW, input.headYaw() - ARM_INWARD);
    }

    /** Sets the first person pose of the held blower (right hand). */
    public static void firstPerson(Input input, Pose out) {
        out.reset();
        if (input.blowing()) {
            RAISE_1P.apply(out, input.heldTicks());
            float raise = Math.min(1.0f, input.heldTicks() / RAISE_TICKS);
            out.add(ITEM, Channel.Z, (float) Math.sin(input.heldTicks() * 0.9f) * PUFF * raise);
            if (input.growth() > BIG_FROM_GROWTH) {
                float shake = (input.growth() - BIG_FROM_GROWTH) / (1.0f - BIG_FROM_GROWTH) * MAX_SHAKE;
                out.add(ITEM, Channel.X, (float) Math.sin(input.heldTicks() * 3.1f) * shake);
                out.add(ITEM, Channel.Y, (float) Math.cos(input.heldTicks() * 2.7f) * shake);
            }
        }
        out.add(ITEM, Channel.Y, (float) Math.sin(input.time() * 0.08f) * IDLE_BOB);
        out.set(ITEM, Channel.ROLL, (float) Math.sin(input.time() * 0.05f) * IDLE_SWAY);
    }
}
