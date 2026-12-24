package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.vfx.game.VfxDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/**
 * The casting pose: while a player gathers an ultimate's power their right arm rises high, palm to the sky, the
 * left one opens out to the side and the body leans back a little, trembling with the strain; it eases in and out.
 */
@Environment(EnvType.CLIENT)
public final class UltimatePoses {

    private static final float RAISED_PITCH = -2.9f;
    private static final float OPEN_ROLL = -0.55f;

    private UltimatePoses() {
    }

    /** Applies the pose over the model's own (after vanilla and the weapons' poses). */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity, float animationProgress) {
        float amount = UltimateVfx.get().castingPose(entity.getId(), VfxDirector.get().now());
        if (amount <= 0.0f) {
            return;
        }
        float tremble = MathHelper.sin(animationProgress * 2.6f) * 0.04f * amount;
        model.rightArm.pitch = MathHelper.lerp(amount, model.rightArm.pitch, RAISED_PITCH + tremble);
        model.rightArm.yaw = MathHelper.lerp(amount, model.rightArm.yaw, -0.15f);
        model.rightArm.roll = MathHelper.lerp(amount, model.rightArm.roll, 0.12f);
        model.leftArm.pitch = MathHelper.lerp(amount, model.leftArm.pitch, -0.35f - tremble);
        model.leftArm.roll = MathHelper.lerp(amount, model.leftArm.roll, OPEN_ROLL);
        model.head.pitch = MathHelper.lerp(amount, model.head.pitch, -0.45f);
    }
}
