package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ultimate.UltimateCutscene;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Holds the player still while an ultimate's cutscene has the camera ({@link UltimateCutscene#holdsControls}). */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {

    @Inject(method = "tick", at = @At("TAIL"))
    private void bubblegun$holdForCutscene(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (!UltimateCutscene.get().holdsControls()) {
            return;
        }
        movementForward = 0.0f;
        movementSideways = 0.0f;
        pressingForward = false;
        pressingBack = false;
        pressingLeft = false;
        pressingRight = false;
        jumping = false;
        sneaking = false;
    }
}
