package com.example.bubblegun.mixin.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.GunRecoil;
import com.example.bubblegun.client.GunSway;
import com.example.bubblegun.client.blower.BlowerHandAnimation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First person tweaks for the bubble gun and the bubble blower.
 *
 * <ul>
 *   <li>Weight and recoil: right before the held item is drawn, after the game has placed it in the hand,
 *       the gun is swayed by its inertia (see {@link GunSway}) and kicked back and up (see {@link GunRecoil}).</li>
 *   <li>Steady hand: once the gun is fully raised it stays raised. Otherwise the vanilla hand would
 *       lower and raise it again after every shot, as if the gun had been put away and taken out.
 *       Switching to or from the gun still plays the normal animation.</li>
 *   <li>Bubble blower: idle bob, and raising it to the mouth while blowing (see {@link BlowerHandAnimation}).</li>
 * </ul>
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    /** Equip progress counts as "fully raised" from this value on. */
    @Unique
    private static final float BUBBLEGUN$RAISED = 0.999f;

    @Shadow
    private ItemStack mainHand;

    @Shadow
    private ItemStack offHand;

    @Shadow
    private float equipProgressMainHand;

    @Shadow
    private float equipProgressOffHand;

    @Shadow
    @Final
    private MinecraftClient client;

    @Unique
    private boolean bubblegun$mainHandSteady;

    @Unique
    private boolean bubblegun$offHandSteady;

    @Inject(
            method = "renderFirstPersonItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem("
                            + "Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;"
                            + "Lnet/minecraft/client/render/model/json/ModelTransformationMode;Z"
                            + "Lnet/minecraft/client/util/math/MatrixStack;"
                            + "Lnet/minecraft/client/render/VertexConsumerProvider;I)V"))
    private void bubblegun$applySwayAndRecoil(AbstractClientPlayerEntity player, float tickDelta, float pitch,
                                              Hand hand, float swingProgress, ItemStack item, float equipProgress,
                                              MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                              CallbackInfo ci) {
        GunSway.applyFirstPerson(matrices, item, tickDelta);
        GunRecoil.applyFirstPerson(matrices, hand, item, tickDelta);
        BlowerHandAnimation.applyFirstPerson(matrices, player, hand, item, tickDelta);
    }

    @Inject(method = "updateHeldItems", at = @At("HEAD"))
    private void bubblegun$rememberRaisedGun(CallbackInfo ci) {
        bubblegun$mainHandSteady = mainHand.isOf(ModItems.BUBBLE_GUN) && equipProgressMainHand >= BUBBLEGUN$RAISED;
        bubblegun$offHandSteady = offHand.isOf(ModItems.BUBBLE_GUN) && equipProgressOffHand >= BUBBLEGUN$RAISED;
    }

    @Inject(method = "updateHeldItems", at = @At("TAIL"))
    private void bubblegun$keepGunRaised(CallbackInfo ci) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        // Only while the same gun is still in that hand: switching to another item must lower it as usual.
        if (bubblegun$mainHandSteady && mainHand.isOf(ModItems.BUBBLE_GUN)
                && player.getMainHandStack().isOf(ModItems.BUBBLE_GUN)) {
            equipProgressMainHand = 1.0f;
        }
        if (bubblegun$offHandSteady && offHand.isOf(ModItems.BUBBLE_GUN)
                && player.getOffHandStack().isOf(ModItems.BUBBLE_GUN)) {
            equipProgressOffHand = 1.0f;
        }
    }
}
