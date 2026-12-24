package com.example.bubblegun.mixin.client;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.GunHandAnimation;
import com.example.bubblegun.client.GunRecoil;
import com.example.bubblegun.client.GunSway;
import com.example.bubblegun.client.blower.BlowerHandAnimation;
import com.example.bubblegun.client.mop.MopFirstPerson;
import com.example.bubblegun.client.mop.MopItemRenderer;
import com.example.bubblegun.client.ranger.RangerFirstPerson;
import com.example.bubblegun.client.ranger.RangerHeld;
import com.example.bubblegun.client.warrior.WarriorFirstPerson;
import com.example.bubblegun.client.warrior.WarriorWeaponRenderer;
import com.example.bubblegun.client.ultimate.UltimateFirstPersonPose;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First person tweaks for the bubble gun, the bubble blower and the bubble mop.
 *
 * <ul>
 *   <li>Weight and recoil: right before the held item is drawn, after the game has placed it in the hand,
 *       the gun is swayed by its inertia (see {@link GunSway}) and kicked back and up (see {@link GunRecoil});
 *       {@link GunHandAnimation} applies both.</li>
 *   <li>Steady hand: once the gun is fully raised it stays raised. Otherwise the vanilla hand would
 *       lower and raise it again after every shot, as if the gun had been put away and taken out.
 *       Switching to or from the gun still plays the normal animation.</li>
 *   <li>Bubble blower: idle bob, and raising it to the mouth while blowing (see {@link BlowerHandAnimation}).</li>
 *   <li>Bubble mop: its own first person animations replace the vanilla ones (see {@link MopFirstPerson}), and
 *       whoever holds an item is remembered while it is drawn, for the mop's fiber physics.</li>
 *   <li>Warrior weapons: their own first person animations too (see {@link WarriorFirstPerson}); the holder is
 *       remembered for their charge, flare and trail. A paired weapon (twin blades, gauntlets) in the main hand
 *       takes the off hand too: its second half is drawn there instead of the off hand's item.</li>
 *   <li>Ranger weapons: drawn by code with the player's arms holding them (see {@link RangerFirstPerson}); the
 *       off hand's item is not drawn while one is in the main hand (the off arm holds the weapon), and the weapon
 *       stays raised while its stack changes with every shot.</li>
 * </ul>
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    /** Equip progress counts as "fully raised" from this value on. */
    @Unique
    private static final float BUBBLEGUN$RAISED = 0.999f;

    @Unique
    private static final String HELD_RENDER_ITEM = "renderItem(Lnet/minecraft/entity/LivingEntity;"
            + "Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;Z"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V";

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

    @Unique
    private boolean bubblegun$rangerSteady;

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void bubblegun$renderCustomItems(AbstractClientPlayerEntity player, float tickDelta, float pitch,
                                             Hand hand, float swingProgress, ItemStack item, float equipProgress,
                                             MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                             CallbackInfo ci) {
        if (player.isUsingSpyglass()) {
            return;
        }
        HeldItemRenderer renderer = (HeldItemRenderer) (Object) this;
        ItemStack main = player.getMainHandStack();
        // The shown item (not the held one) is drawn, so a ranger weapon being put away lowers out of view.
        RangerHeld.Weapon ranger = hand == Hand.MAIN_HAND ? RangerHeld.of(item) : null;
        if (ranger != null) {
            RangerFirstPerson.render(player, tickDelta, item, ranger, equipProgress, matrices, vertexConsumers,
                    light);
            ci.cancel();
        } else if (hand == Hand.OFF_HAND && RangerHeld.of(main) != null) {
            ci.cancel();
        } else if (hand == Hand.OFF_HAND && main.getItem() instanceof WarriorWeaponItem weapon
                && weapon.spec().paired()) {
            WarriorFirstPerson.render(renderer, player, tickDelta, hand, main, equipProgress, matrices,
                    vertexConsumers, light);
            ci.cancel();
        } else if (item.isOf(ModItems.BUBBLE_MOP)) {
            MopFirstPerson.render(renderer, player, tickDelta, hand, swingProgress, item, equipProgress, matrices,
                    vertexConsumers, light);
            ci.cancel();
        } else if (item.getItem() instanceof WarriorWeaponItem) {
            WarriorFirstPerson.render(renderer, player, tickDelta, hand, item, equipProgress, matrices,
                    vertexConsumers, light);
            ci.cancel();
        }
    }

    @Inject(method = HELD_RENDER_ITEM, at = @At("HEAD"))
    private void bubblegun$rememberHolder(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                          boolean leftHanded, MatrixStack matrices,
                                          VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        MopItemRenderer.HOLDER.set(entity);
        WarriorWeaponRenderer.HOLDER.set(entity);
    }

    @Inject(method = HELD_RENDER_ITEM, at = @At("RETURN"))
    private void bubblegun$forgetHolder(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                        boolean leftHanded, MatrixStack matrices,
                                        VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        MopItemRenderer.HOLDER.remove();
        WarriorWeaponRenderer.HOLDER.remove();
    }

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
        GunHandAnimation.applyFirstPerson(matrices, hand, item, tickDelta);
        BlowerHandAnimation.applyFirstPerson(matrices, player, hand, item, tickDelta);
    }

    @Inject(method = "renderArm", at = @At("HEAD"))
    private void bubblegun$ultimateArmStart(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                            int light, Arm arm, CallbackInfo ci) {
        matrices.push();
        if (client.player != null) {
            UltimateFirstPersonPose.apply(matrices, arm, client.player);
        }
    }

    @Inject(method = "renderArm", at = @At("RETURN"))
    private void bubblegun$ultimateArmEnd(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                          int light, Arm arm, CallbackInfo ci) {
        matrices.pop();
    }

    @Inject(method = "updateHeldItems", at = @At("HEAD"))
    private void bubblegun$rememberRaisedGun(CallbackInfo ci) {
        bubblegun$rangerSteady = RangerHeld.of(mainHand) != null && equipProgressMainHand >= BUBBLEGUN$RAISED;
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
        // A ranger weapon's stack is rewritten as its magazine changes: the same weapon stays up (and is shown with
        // its current stack).
        if (bubblegun$rangerSteady && RangerFirstPerson.steady(mainHand, player.getMainHandStack())) {
            equipProgressMainHand = 1.0f;
            mainHand = player.getMainHandStack();
        }
    }
}
