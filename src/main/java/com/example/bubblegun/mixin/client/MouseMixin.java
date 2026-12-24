package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ranger.RangerView;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Turns the view more slowly while a ranger weapon's zoom magnifies it ({@link RangerView#sensitivity()}), so a move
 * of the mouse moves the crosshair as far across the screen as without zoom. Optional: if another mod changes the
 * mouse handling, the zoom simply keeps the usual speed.
 */
@Mixin(Mouse.class)
public abstract class MouseMixin {

    @Unique
    private static final String TURN = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V";

    @ModifyArg(method = "updateMouse", at = @At(value = "INVOKE", target = TURN), index = 0, require = 0)
    private double bubblegun$zoomedTurnX(double cursorDeltaX) {
        return cursorDeltaX * RangerView.sensitivity();
    }

    @ModifyArg(method = "updateMouse", at = @At(value = "INVOKE", target = TURN), index = 1, require = 0)
    private double bubblegun$zoomedTurnY(double cursorDeltaY) {
        return cursorDeltaY * RangerView.sensitivity();
    }
}
