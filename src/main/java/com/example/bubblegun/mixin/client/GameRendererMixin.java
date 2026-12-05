package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.warrior.WarriorCameraShake;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Heavy warrior blows shake the camera, right after the vanilla hurt tilt (see {@link WarriorCameraShake}). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "tiltViewWhenHurt", at = @At("TAIL"))
    private void bubblegun$warriorShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        WarriorCameraShake.apply(matrices, tickDelta);
    }
}
