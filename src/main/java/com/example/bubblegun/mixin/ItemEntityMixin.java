package com.example.bubblegun.mixin;

import com.example.bubblegun.visual.PickupFx;
import com.example.bubblegun.visual.RarityVisuals;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notices a player picking up one of the mod's items, for its pickup effect ({@link PickupFx}): the stack is
 * remembered before the game tries to hand it over, and if any of it went (or the item entity is gone), that
 * was a pickup.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {

    @Unique
    private ItemStack bubblegun$offered = ItemStack.EMPTY;

    @Inject(method = "onPlayerCollision", at = @At("HEAD"))
    private void bubblegun$rememberStack(PlayerEntity player, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        ItemStack stack = self.getStack();
        bubblegun$offered = !self.getWorld().isClient() && RarityVisuals.isModItem(stack) ? stack.copy()
                : ItemStack.EMPTY;
    }

    @Inject(method = "onPlayerCollision", at = @At("RETURN"))
    private void bubblegun$pickupEffects(PlayerEntity player, CallbackInfo ci) {
        ItemStack offered = bubblegun$offered;
        if (offered.isEmpty()) {
            return;
        }
        bubblegun$offered = ItemStack.EMPTY;
        ItemEntity self = (ItemEntity) (Object) this;
        if (player instanceof ServerPlayerEntity serverPlayer
                && (self.isRemoved() || self.getStack().getCount() < offered.getCount())) {
            PickupFx.onPickup(serverPlayer, offered);
        }
    }
}
