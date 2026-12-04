package com.example.bubblegun.client.mop;

import com.example.bubblegun.mop.MopAnimation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * The mop in first person, replacing the vanilla hand animations: held low at the side with the pole reaching
 * forward and a little inwards, so the head is far ahead and small and never covers the view.
 *
 * <ul>
 *   <li>idle: a slow bob; sprinting: carried across the body, head down;</li>
 *   <li>swing: drawn back to the side, swept across the view, then back (recovery);</li>
 *   <li>thrust: pulled back while charging (trembling at full charge), then a quick jab;</li>
 *   <li>slam: raised high in the jump, struck down on landing;</li>
 *   <li>Bubble Sweep: swept across the view and back; Soap Strike: raised and trembling, then a big lunge;</li>
 *   <li>hits kick the mop slightly.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class MopFirstPerson {

    private static final float SIDE_X = 0.56f;
    private static final float LOW_Y = -0.52f;
    private static final float FORWARD_Z = -0.72f;

    private MopFirstPerson() {
    }

    /** Draws the mop in first person for one hand. */
    public static void render(HeldItemRenderer renderer, AbstractClientPlayerEntity player, float tickDelta,
                              Hand hand, float swingProgress, ItemStack item, float equipProgress,
                              MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * SIDE_X, LOW_Y - equipProgress * 0.6f, FORWARD_Z);
        // Pole forward, tip a little up and towards the middle of the view.
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 7.0f));
        float time = player.age + tickDelta;
        matrices.translate(0.0f, MathHelper.sin(time * 0.07f) * 0.01f, 0.0f);
        if (hand == Hand.MAIN_HAND) {
            animate(matrices, player, tickDelta, swingProgress, side);
        }
        renderer.renderItem(player, item, rightArm ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                : ModelTransformationMode.FIRST_PERSON_LEFT_HAND, !rightArm, matrices, consumers, light);
        matrices.pop();
    }

    private static void animate(MatrixStack matrices, AbstractClientPlayerEntity player, float tickDelta,
                                float swingProgress, float side) {
        MopAnimations.Playing move = MopAnimations.move(player, tickDelta);
        if (move == null && player.isSprinting()) {
            matrices.translate(-side * 0.1f, -0.08f, 0.1f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 35.0f));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-25.0f));
        }
        if (move != null) {
            float elapsed = move.elapsed(player, tickDelta);
            switch (move.kind()) {
                case THRUST_CHARGE -> {
                    float charge = MopAnimations.thrustCharge(player, tickDelta);
                    float shake = charge >= 1.0f ? MathHelper.sin(elapsed * 2.3f) * 0.008f : 0.0f;
                    matrices.translate(shake, shake, 0.28f * ease(Math.min(1.0f, elapsed / 6.0f)) + 0.05f * charge);
                }
                case THRUST, STRIKE -> {
                    float reach = move.kind() == MopAnimation.STRIKE ? 0.8f : 0.55f + 0.25f * move.power();
                    matrices.translate(0.0f, 0.0f, -reach * jab(elapsed, move.kind().ticks()));
                }
                case SLAM_RAISE -> {
                    float up = ease(Math.min(1.0f, elapsed / 5.0f));
                    matrices.translate(0.0f, 0.08f * up, -0.1f * up);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(30.0f * up));
                }
                case SLAM_IMPACT -> {
                    float strike = Math.min(1.0f, elapsed / 2.0f);
                    float recover = Math.max(0.0f, (elapsed - 2.0f) / (move.kind().ticks() - 2.0f));
                    float angle = MathHelper.lerp(strike, 30.0f, -25.0f) * (1.0f - recover);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle));
                }
                case SWEEP -> {
                    // The spin is seen from inside: the mop sweeps across the view and back, twice.
                    float turn = elapsed / Math.max(1.0f, move.power());
                    float sweep = MathHelper.sin(turn * MathHelper.TAU * 2.0f);
                    matrices.translate(-side * 0.1f, 0.0f, 0.0f);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 50.0f * sweep));
                }
                case STRIKE_CHARGE -> {
                    float charge = Math.max(0.0f, MopAnimations.strikeCharge(player, tickDelta));
                    float raise = ease(Math.min(1.0f, elapsed / 8.0f));
                    float shake = MathHelper.sin(elapsed * 2.7f) * 0.012f * charge;
                    matrices.translate(-side * 0.15f * raise + shake, 0.05f * raise + shake, 0.1f * raise);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(18.0f * raise));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 8.0f * raise));
                }
                case CANCEL, HIT, CRIT -> {
                    // Nothing extra: the pose eases back by itself.
                }
            }
        }
        if (swingProgress > 0.0f && (move == null || move.kind() == MopAnimation.CANCEL)) {
            swing(matrices, swingProgress, side);
        }
        MopAnimations.Playing flash = MopAnimations.flash(player, tickDelta);
        if (flash != null) {
            float kick = 1.0f - flash.elapsed(player, tickDelta) / flash.kind().ticks();
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-4.0f * Math.max(0.0f, kick)));
        }
    }

    /** The horizontal swing: wind up to the side, sweep across, recover. */
    private static void swing(MatrixStack matrices, float progress, float side) {
        float yaw;
        float roll;
        if (progress < 0.25f) {
            float windUp = ease(progress / 0.25f);
            yaw = 25.0f * windUp;
            roll = -10.0f * windUp;
        } else if (progress < 0.6f) {
            float strike = ease((progress - 0.25f) / 0.35f);
            yaw = MathHelper.lerp(strike, 25.0f, -45.0f);
            roll = MathHelper.lerp(strike, -10.0f, 15.0f);
        } else {
            float recover = ease((progress - 0.6f) / 0.4f);
            yaw = MathHelper.lerp(recover, -45.0f, 0.0f);
            roll = MathHelper.lerp(recover, 15.0f, 0.0f);
        }
        matrices.translate(-side * 0.15f * Math.abs(yaw) / 45.0f, 0.05f * Math.abs(yaw) / 45.0f, 0.0f);
        // Positive yaw here means towards the free side: wind up outwards, then sweep across the view.
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * yaw));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * roll));
    }

    /** A jab's reach over time: out fast, back slowly. */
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
