package com.example.bubblegun.mixin;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.warrior.WarriorCombat;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives every player the mod's attributes: the summoner class ones (minion slots, summon damage, minion
 * multipliers) and the
 * bubble blower ones (bubble size, lifetime, shimmer, steering) and the soap weapon ones (soap saving,
 * thrust reach) and the ranger ones (ranged damage, crit chance, projectile velocity, reload and draw speed,
 * accuracy, penetration, ammo efficiency, special ammo and charged shot damage); and lets warrior blocks and the summoner's Sacrificial Bubble soften blows.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {

    /**
     * Blows on a player: first a warrior weapon's block or parry ({@link WarriorCombat#onPlayerDamaged}), then the
     * summoner's Sacrificial Bubble shield ({@link SummonerAccessories#onPlayerDamaged}).
     */
    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float bubblegun$guardBlow(float amount, DamageSource source) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        float blocked = WarriorCombat.onPlayerDamaged(player, source, amount);
        return SummonerAccessories.onPlayerDamaged(player, source, blocked);
    }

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
                .add(ModAttributes.THRUST_REACH)
                .add(ModAttributes.RANGED_DAMAGE)
                .add(ModAttributes.RANGED_CRIT_CHANCE)
                .add(ModAttributes.PROJECTILE_VELOCITY)
                .add(ModAttributes.RELOAD_SPEED)
                .add(ModAttributes.DRAW_SPEED)
                .add(ModAttributes.ACCURACY)
                .add(ModAttributes.PROJECTILE_PENETRATION)
                .add(ModAttributes.AMMO_EFFICIENCY)
                .add(ModAttributes.SPECIAL_AMMO_DAMAGE)
                .add(ModAttributes.CHARGED_SHOT_DAMAGE);
    }
}
