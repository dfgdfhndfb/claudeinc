package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.vfx.game.VfxDirector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/**
 * A two-handed casting performance: the hands sweep out, rise into an open invocation, then draw their energy
 * inward before the cast releases. The small asymmetry and breathing pulses keep the pose alive instead of holding
 * both arms at one fixed angle.
 */
@Environment(EnvType.CLIENT)
public final class UltimatePoses {

    private static final float RIGHT_RAISED = -2.92f;
    private static final float LEFT_RAISED = -2.68f;
    private static final float RIGHT_OPEN_ROLL = 0.28f;
    private static final float LEFT_OPEN_ROLL = -0.42f;

    private UltimatePoses() {
    }

    /** Applies the pose after vanilla and weapon poses, before the sleeves copy the arms. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity, float animationProgress) {
        float amount = UltimateVfx.get().castingPose(entity.getId(), VfxDirector.get().now());
        if (amount <= 0.001f) {
            return;
        }

        float breath = MathHelper.sin(animationProgress * 0.32f);
        float tremble = MathHelper.sin(animationProgress * 1.17f + 0.8f);
        float counter = MathHelper.sin(animationProgress * 0.21f + 1.4f);
        float pulse = breath * 0.075f + tremble * 0.025f;

        // The right hand leads the invocation; the left opens wider and follows a fraction of a beat later.
        model.rightArm.pitch = MathHelper.lerp(amount, model.rightArm.pitch,
                RIGHT_RAISED + pulse - counter * 0.035f);
        model.rightArm.yaw = MathHelper.lerp(amount, model.rightArm.yaw,
                -0.22f - breath * 0.055f);
        model.rightArm.roll = MathHelper.lerp(amount, model.rightArm.roll,
                RIGHT_OPEN_ROLL + tremble * 0.045f);

        model.leftArm.pitch = MathHelper.lerp(amount, model.leftArm.pitch,
                LEFT_RAISED - pulse * 0.72f + counter * 0.045f);
        model.leftArm.yaw = MathHelper.lerp(amount, model.leftArm.yaw,
                0.28f + breath * 0.06f);
        model.leftArm.roll = MathHelper.lerp(amount, model.leftArm.roll,
                LEFT_OPEN_ROLL - tremble * 0.05f);

        // The upper body leans into the power; the head tracks the gathering energy.
        model.body.pitch = MathHelper.lerp(amount, model.body.pitch, -0.11f + pulse * 0.12f);
        model.body.roll = MathHelper.lerp(amount, model.body.roll, counter * 0.025f);
        model.head.pitch = MathHelper.lerp(amount, model.head.pitch, -0.34f + breath * 0.025f);
        model.head.yaw = MathHelper.lerp(amount, model.head.yaw, counter * 0.035f);
    }
}
