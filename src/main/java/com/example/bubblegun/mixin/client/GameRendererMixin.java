package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.fx.game.FxCamera;
import com.example.bubblegun.client.warrior.WarriorCameraShake;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Camera effects, right after the vanilla hurt tilt: heavy warrior blows shake the camera
 * ({@link WarriorCameraShake}), and so do effects, which also kick the field of view ({@link FxCamera}).
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "tiltViewWhenHurt", at = @At("TAIL"))
    private void bubblegun$warriorShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        WarriorCameraShake.apply(matrices, tickDelta);
        FxCamera.applyShake(matrices);
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void bubblegun$effectFov(Camera camera, float tickDelta, boolean changingFov,
                                     CallbackInfoReturnable<Double> cir) {
        if (changingFov) {
            double fov = cir.getReturnValueD();
            double adjusted = FxCamera.adjustFov(fov);
            if (adjusted != fov) {
                cir.setReturnValue(adjusted);
            }
        }
    }
}
