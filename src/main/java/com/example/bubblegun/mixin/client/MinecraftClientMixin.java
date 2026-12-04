package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.mop.MopInput;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the mop take an attack for itself (a slam in the air, or cancelling a charge) before vanilla attacks.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void bubblegun$mopAttack(CallbackInfoReturnable<Boolean> cir) {
        if (MopInput.onAttack((MinecraftClient) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
