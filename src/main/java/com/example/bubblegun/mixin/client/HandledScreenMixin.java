package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ui.TooltipFrames;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The mod's items in every inventory ({@link TooltipFrames}): marks whose tooltip is being drawn, so the tooltip
 * can take the item's rarity frame, and lays a faint rarity glow under rare-or-better items in their slots.
 * Optional: if the game's methods ever move, inventories just keep their usual look.
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {

    @Shadow
    @Nullable
    protected Slot focusedSlot;

    @Inject(method = "drawMouseoverTooltip", at = @At("HEAD"), require = 0)
    private void bubblegun$beginTooltip(DrawContext context, int x, int y, CallbackInfo ci) {
        TooltipFrames.begin(focusedSlot != null && focusedSlot.hasStack() ? focusedSlot.getStack()
                : ItemStack.EMPTY);
    }

    @Inject(method = "drawMouseoverTooltip", at = @At("RETURN"), require = 0)
    private void bubblegun$endTooltip(DrawContext context, int x, int y, CallbackInfo ci) {
        TooltipFrames.end();
    }

    @Inject(method = "drawSlot", at = @At("HEAD"), require = 0)
    private void bubblegun$slotGlow(DrawContext context, Slot slot, CallbackInfo ci) {
        TooltipFrames.drawSlotGlow(context, slot.getStack(), slot.x, slot.y);
    }
}
