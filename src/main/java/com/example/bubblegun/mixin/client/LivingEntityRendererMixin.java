package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.mop.MopPoses;
import com.example.bubblegun.client.warrior.WarriorPoses;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Spins the whole creature during the mop's Bubble Sweep and the warrior weapons' spinning moves, after its usual
 * body turn.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {

    @Inject(method = "setupTransforms", at = @At("TAIL"))
    private void bubblegun$sweepSpin(LivingEntity entity, MatrixStack matrices, float animationProgress,
                                     float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        float spin = MopPoses.spinAngle(entity, tickDelta) + WarriorPoses.spinAngle(entity, tickDelta);
        if (spin != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(spin));
        }
    }
}
