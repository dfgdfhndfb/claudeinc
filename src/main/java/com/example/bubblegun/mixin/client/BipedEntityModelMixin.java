package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.blower.BlowerPoses;
import com.example.bubblegun.client.mop.MopPoses;
import com.example.bubblegun.client.ranger.RangerPoses;
import com.example.bubblegun.client.ultimate.UltimatePoses;
import com.example.bubblegun.client.warrior.WarriorPoses;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person poses applied after the vanilla ones (and before the player model copies the arms onto the
 * sleeves): the two-handed mop ({@link MopPoses}), the warrior weapons ({@link WarriorPoses}), the ranger weapons
 * ({@link RangerPoses}), blowing a bubble ({@link BlowerPoses}) and raising a hand to cast an ultimate
 * ({@link UltimatePoses}).
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin {

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void bubblegun$mopPose(LivingEntity entity, float limbAngle, float limbDistance, float animationProgress,
                                   float headYaw, float headPitch, CallbackInfo ci) {
        BipedEntityModel<?> model = (BipedEntityModel<?>) (Object) this;
        MopPoses.apply(model, entity, limbAngle, limbDistance);
        WarriorPoses.apply(model, entity, limbAngle, limbDistance);
        RangerPoses.apply(model, entity);
        BlowerPoses.apply(model, entity);
        UltimatePoses.apply(model, entity, animationProgress);
    }
}
