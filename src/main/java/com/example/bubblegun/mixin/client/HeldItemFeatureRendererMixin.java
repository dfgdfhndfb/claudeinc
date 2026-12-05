package com.example.bubblegun.mixin.client;

import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A paired warrior weapon (twin blades, gauntlets) in the main hand takes the off hand too in third person: the
 * off arm draws the weapon (whose renderer then draws its second half there) instead of the off hand's item.
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMixin {

    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack bubblegun$pairedOffHand(ItemStack stack, LivingEntity entity, ItemStack original,
                                              ModelTransformationMode mode, Arm arm, MatrixStack matrices,
                                              VertexConsumerProvider vertexConsumers, int light) {
        ItemStack main = entity.getMainHandStack();
        if (arm != entity.getMainArm() && main.getItem() instanceof WarriorWeaponItem weapon
                && weapon.spec().paired()) {
            return main;
        }
        return stack;
    }
}
