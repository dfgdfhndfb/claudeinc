package com.example.bubblegun.client.mop;

import com.example.bubblegun.mop.MopAnimation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

/**
 * Third person poses of a creature holding the mop, set after the vanilla arm poses. Both hands hold the pole:
 * the main arm grips it, the other reaches across to support it.
 *
 * <ul>
 *   <li>idle and walking: pole forward and low, swaying with the steps; sprinting: carried along the body;</li>
 *   <li>swing: wound out to the side, swept across with a twist of the body, recovered;</li>
 *   <li>thrust and strike: pulled back while charging, then a lunge with the arm thrown forward;</li>
 *   <li>slam: both arms overhead in the jump, struck down on landing;</li>
 *   <li>Bubble Sweep: arms out holding the pole while the whole body spins ({@link #spinAngle}).</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class MopPoses {

    private MopPoses() {
    }

    /** Applies the mop pose if the entity holds the mop in its main hand. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity, float limbAngle, float limbDistance) {
        if (!MopAnimations.holdsMop(entity)) {
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        boolean right = entity.getMainArm() == Arm.RIGHT;
        float side = right ? 1.0f : -1.0f;
        ModelPart main = right ? model.rightArm : model.leftArm;
        ModelPart support = right ? model.leftArm : model.rightArm;

        float sway = MathHelper.cos(limbAngle * 0.6662f) * 0.25f * limbDistance;
        main.pitch = -0.7f + sway;
        main.yaw = -0.15f * side;
        main.roll = 0.0f;
        support.pitch = -0.95f + sway * 0.5f;
        support.yaw = 0.5f * side;
        support.roll = 0.0f;
        if (entity.isSprinting()) {
            main.pitch = 0.35f + sway;
            support.pitch = 0.1f;
            support.yaw = 0.35f * side;
        }

        MopAnimations.Playing move = MopAnimations.move(entity, tickDelta);
        if (move != null) {
            float elapsed = move.elapsed(entity, tickDelta);
            switch (move.kind()) {
                case THRUST_CHARGE, STRIKE_CHARGE -> {
                    float pull = ease(Math.min(1.0f, elapsed / 6.0f));
                    boolean strike = move.kind() == MopAnimation.STRIKE_CHARGE;
                    float shake = strike ? MathHelper.sin(elapsed * 2.5f) * 0.05f
                            * Math.max(0.0f, MopAnimations.strikeCharge(entity, tickDelta)) : 0.0f;
                    main.pitch = MathHelper.lerp(pull, main.pitch, strike ? -1.9f : -1.35f) + shake;
                    main.pivotZ += 2.0f * pull;
                    support.pitch = MathHelper.lerp(pull, support.pitch, strike ? -2.0f : -1.45f) + shake;
                    model.body.yaw = -0.2f * side * pull;
                }
                case THRUST, STRIKE -> {
                    float lunge = jab(elapsed, move.kind().ticks());
                    main.pitch = MathHelper.lerp(lunge, main.pitch, -1.55f);
                    main.pivotZ -= 3.0f * lunge;
                    support.pitch = MathHelper.lerp(lunge, support.pitch, -1.5f);
                    model.body.yaw = 0.2f * side * lunge;
                }
                case SLAM_RAISE -> {
                    float up = ease(Math.min(1.0f, elapsed / 5.0f));
                    main.pitch = MathHelper.lerp(up, main.pitch, -2.9f);
                    support.pitch = MathHelper.lerp(up, support.pitch, -2.9f);
                    support.yaw = MathHelper.lerp(up, support.yaw, 0.2f * side);
                }
                case SLAM_IMPACT -> {
                    float down = Math.min(1.0f, elapsed / 2.0f);
                    float recover = Math.max(0.0f, (elapsed - 4.0f) / (move.kind().ticks() - 4.0f));
                    float pitch = MathHelper.lerp(down, -2.9f, -0.5f);
                    main.pitch = MathHelper.lerp(recover, pitch, main.pitch);
                    support.pitch = MathHelper.lerp(recover, pitch, support.pitch);
                }
                case SWEEP -> {
                    main.pitch = -1.45f;
                    main.yaw = -0.35f * side;
                    support.pitch = -1.45f;
                    support.yaw = 0.35f * side;
                }
                case CANCEL, HIT, CRIT -> {
                    // The base pose: everything eases back.
                }
            }
        }
        float swing = entity.getHandSwingProgress(tickDelta);
        if (swing > 0.0f && (move == null || move.kind() == MopAnimation.CANCEL)) {
            float yaw;
            if (swing < 0.25f) {
                yaw = -0.7f * ease(swing / 0.25f);
            } else if (swing < 0.6f) {
                yaw = MathHelper.lerp(ease((swing - 0.25f) / 0.35f), -0.7f, 1.0f);
            } else {
                yaw = MathHelper.lerp(ease((swing - 0.6f) / 0.4f), 1.0f, 0.0f);
            }
            main.pitch = -1.25f;
            main.yaw = yaw * side;
            support.pitch = -1.2f;
            support.yaw = (yaw + 0.5f) * side;
            model.body.yaw = yaw * 0.4f * side;
        }
    }

    /** Spin of the whole body around its vertical axis during a Bubble Sweep, in radians (0 otherwise). */
    public static float spinAngle(LivingEntity entity, float tickDelta) {
        MopAnimations.Playing move = MopAnimations.move(entity, MopAnimation.SWEEP, tickDelta);
        if (move == null) {
            return 0.0f;
        }
        float turn = move.elapsed(entity, tickDelta) / Math.max(1.0f, move.power());
        return -MathHelper.TAU * 2.0f * ease(turn);
    }

    private static float jab(float elapsed, int length) {
        if (elapsed < 3.0f) {
            return ease(elapsed / 3.0f);
        }
        return 1.0f - ease(Math.min(1.0f, (elapsed - 3.0f) / Math.max(1.0f, length - 3.0f)));
    }

    private static float ease(float t) {
        float clamped = MathHelper.clamp(t, 0.0f, 1.0f);
        return clamped * clamped * (3.0f - 2.0f * clamped);
    }
}
