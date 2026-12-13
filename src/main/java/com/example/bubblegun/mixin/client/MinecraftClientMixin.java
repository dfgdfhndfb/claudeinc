package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.ranger.RangerInput;
import com.example.bubblegun.client.warrior.WarriorInput;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the mop (a slam in the air, or cancelling a charge), the warrior weapons (their combos) and the ranger
 * weapons (the trigger) take an attack for themselves before vanilla attacks. A ranger weapon also never mines
 * while the button is held, and the right button aims it instead of using items or blocks.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void bubblegun$mopAttack(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (MopInput.onAttack(client) || WarriorInput.onAttack(client) || RangerInput.onAttack(client)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void bubblegun$rangerNoMining(boolean breaking, CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (RangerInput.holding(client)) {
            if (client.interactionManager != null) {
                client.interactionManager.cancelBlockBreaking();
            }
            ci.cancel();
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void bubblegun$rangerAim(CallbackInfo ci) {
        if (RangerInput.holding((MinecraftClient) (Object) this)) {
            ci.cancel();
        }
    }
}
