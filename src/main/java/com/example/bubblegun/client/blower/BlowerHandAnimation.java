package com.example.bubblegun.client.blower;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.blower.BlowerMath;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * First person animation of the bubble blower: a slow idle bob and sway; while blowing the blower moves to the
 * middle of the view, under the bubble, with small puffs in rhythm, and trembles in the hand once the bubble on
 * it gets big.
 */
@Environment(EnvType.CLIENT)
public final class BlowerHandAnimation {

    private static final float RAISE_TICKS = 6.0f;
    /** While blowing the blower moves towards the middle, a little lower and further away, under the bubble. */
    private static final float TO_MOUTH_SIDEWAYS = 0.28f;
    private static final float TO_MOUTH_DOWN = 0.06f;
    private static final float TO_MOUTH_FURTHER = 0.12f;
    private static final float TILT_DEGREES = -6.0f;
    private static final float PUFF = 0.012f;
    private static final float BIG_FROM_GROWTH = 0.5f;
    private static final float MAX_SHAKE = 0.006f;

    private BlowerHandAnimation() {
    }

    /** Applies the animation right before the held blower is drawn; does nothing for other items. */
    public static void applyFirstPerson(MatrixStack matrices, AbstractClientPlayerEntity player, Hand hand,
                                        ItemStack item, float tickDelta) {
        if (!item.isOf(ModItems.BUBBLE_BLOWER)) {
            return;
        }
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        float time = player.age + tickDelta;
        matrices.translate(0.0f, MathHelper.sin(time * 0.08f) * 0.012f, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.sin(time * 0.05f) * 1.5f * side));
        if (!player.isUsingItem() || player.getActiveHand() != hand) {
            return;
        }
        float held = player.getItemUseTime() + tickDelta;
        float raise = MathHelper.clamp(held / RAISE_TICKS, 0.0f, 1.0f);
        float ease = raise * raise * (3.0f - 2.0f * raise);
        matrices.translate(-side * TO_MOUTH_SIDEWAYS * ease, -TO_MOUTH_DOWN * ease, -TO_MOUTH_FURTHER * ease);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(TILT_DEGREES * ease));
        matrices.translate(0.0f, 0.0f, MathHelper.sin(held * 0.9f) * PUFF * ease);
        float growth = (float) BlowerMath.growth(held, BlowerMath.sizeMultiplier(player));
        if (growth > BIG_FROM_GROWTH) {
            float shake = (growth - BIG_FROM_GROWTH) / (1.0f - BIG_FROM_GROWTH) * MAX_SHAKE;
            matrices.translate(MathHelper.sin(held * 3.1f) * shake, MathHelper.cos(held * 2.7f) * shake, 0.0f);
        }
    }
}
