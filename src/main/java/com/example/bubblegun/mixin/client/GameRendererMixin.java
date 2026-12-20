package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.fx.game.FxCamera;
import com.example.bubblegun.client.ranger.RangerView;
import com.example.bubblegun.client.ultimate.UltimateCutscene;
import com.example.bubblegun.client.warrior.WarriorCameraShake;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Camera effects, right after the vanilla hurt tilt: heavy warrior blows shake the camera
 * ({@link WarriorCameraShake}), and so do effects, which also kick the field of view ({@link FxCamera}); ranger
 * shots kick the view a little ({@link RangerView}), and aiming a ranger weapon zooms it. During an ultimate's
 * cutscene ({@link UltimateCutscene}) the hand is not drawn.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "tiltViewWhenHurt", at = @At("TAIL"))
    private void bubblegun$warriorShake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        WarriorCameraShake.apply(matrices, tickDelta);
        FxCamera.applyShake(matrices);
        RangerView.applyCameraKick(matrices, tickDelta);
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void bubblegun$noHandInCutscene(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
        if (UltimateCutscene.get().active()) {
            ci.cancel();
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void bubblegun$effectFov(Camera camera, float tickDelta, boolean changingFov,
                                     CallbackInfoReturnable<Double> cir) {
        if (changingFov) {
            double fov = cir.getReturnValueD();
            double adjusted = FxCamera.adjustFov(RangerView.adjustFov(fov, tickDelta));
            if (adjusted != fov) {
                cir.setReturnValue(adjusted);
            }
        }
    }
}
