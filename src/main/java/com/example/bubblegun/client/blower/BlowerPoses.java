package com.example.bubblegun.client.blower;

import com.example.bubblegun.ModItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;

/**
 * Third person pose while blowing a bubble: the blowing arm comes up in front of the chin, following where the
 * head looks, so the blower sits at the mouth and stays visible below the bubble.
 */
@Environment(EnvType.CLIENT)
public final class BlowerPoses {

    /** Arm raised to just under horizontal: the fist ends up in front of the chin. */
    private static final float ARM_RAISE = 1.35f;
    private static final float ARM_INWARD = 0.45f;

    private BlowerPoses() {
    }

    /** Applies the pose if the entity is blowing with the bubble blower. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity) {
        if (!entity.isUsingItem() || !entity.getActiveItem().isOf(ModItems.BUBBLE_BLOWER)) {
            return;
        }
        boolean rightArm = (entity.getActiveHand() == Hand.MAIN_HAND) == (entity.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        ModelPart arm = rightArm ? model.rightArm : model.leftArm;
        arm.pitch = MathHelper.clamp(model.head.pitch - ARM_RAISE, -2.6f, -0.4f);
        arm.yaw = model.head.yaw - ARM_INWARD * side;
        arm.roll = 0.0f;
    }
}
