package com.example.bubblegun.mixin;

import com.example.bubblegun.ModAttributes;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives every player the mod's attributes: the summoner class ones (minion slots, summon damage, minion
 * multipliers) and the
 * bubble blower ones (bubble size, lifetime, shimmer, steering) and the soap weapon ones (soap saving,
 * thrust reach).
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {

    @Inject(method = "createPlayerAttributes", at = @At("RETURN"))
    private static void bubblegun$addModAttributes(CallbackInfoReturnable<DefaultAttributeContainer.Builder> cir) {
        cir.getReturnValue()
                .add(ModAttributes.MINION_SLOTS)
                .add(ModAttributes.SUMMON_DAMAGE)
                .add(ModAttributes.MINION_SPEED)
                .add(ModAttributes.MINION_ATTACK_SPEED)
                .add(ModAttributes.MINION_HEALTH)
                .add(ModAttributes.MINION_RANGE)
                .add(ModAttributes.MINION_AREA_DAMAGE)
                .add(ModAttributes.MINION_REGENERATION)
                .add(ModAttributes.MINION_RESPONSIVENESS)
                .add(ModAttributes.BUBBLE_SIZE)
                .add(ModAttributes.BUBBLE_LIFETIME)
                .add(ModAttributes.BUBBLE_SHIMMER)
                .add(ModAttributes.BUBBLE_STEERING)
                .add(ModAttributes.SOAP_SAVING)
                .add(ModAttributes.THRUST_REACH);
    }
}
