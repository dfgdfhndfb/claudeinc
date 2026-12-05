package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ui.TooltipFrames;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipBackgroundRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles the tooltip background of the mod's items ({@link TooltipFrames}). Optional: if the game's method ever
 * moves, tooltips just keep their usual look.
 */
@Mixin(TooltipBackgroundRenderer.class)
public abstract class TooltipBackgroundRendererMixin {

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private static void bubblegun$rarityFrame(DrawContext context, int x, int y, int width, int height, int z,
                                              CallbackInfo ci) {
        TooltipFrames.drawBackground(context, x, y, width, height, z);
    }
}
