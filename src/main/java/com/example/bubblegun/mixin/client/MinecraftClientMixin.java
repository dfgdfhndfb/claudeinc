package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.warrior.WarriorInput;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets the mop (a slam in the air, or cancelling a charge) and the warrior weapons (their combos) take an attack
 * for themselves before vanilla attacks.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void bubblegun$mopAttack(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (MopInput.onAttack(client) || WarriorInput.onAttack(client)) {
            cir.setReturnValue(false);
        }
    }
}
