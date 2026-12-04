package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.mop.MopPoses;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two-handed mop poses in third person: applied after the vanilla poses (and before the player model copies
 * the arms onto the sleeves). See {@link MopPoses}.
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin {

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bubblegun$mopPose(LivingEntity entity, float limbAngle, float limbDistance, float animationProgress,
                                   float headYaw, float headPitch, CallbackInfo ci) {
        MopPoses.apply((BipedEntityModel<?>) (Object) this, entity, limbAngle, limbDistance);
    }
}
