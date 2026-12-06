package com.example.bubblegun.mixin;

import com.example.bubblegun.summoner.whip.MinionMarks;
import com.example.bubblegun.visual.EffectFx;
import com.example.bubblegun.visual.EquipmentFx;
import com.example.bubblegun.visual.ImpactFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shows the sparks of every hit that lands with one of the mod's weapons ({@link ImpactFx}), the glow knocked off
 * the mod's armour ({@link EquipmentFx}), and the mod's status effects taking hold and wearing off
 * ({@link EffectFx}; optional, in case the game's methods move), and makes minion hits on marked creatures land
 * harder ({@link MinionMarks}).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /** A minion's hit on a creature its owner marked, or while its owner's orders buff it, lands harder. */
    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float bubblegun$minionMarks(float amount, DamageSource source) {
        return MinionMarks.minionDamage((LivingEntity) (Object) this, source, amount);
    }

    @Inject(method = "damage", at = @At("RETURN"))
    private void bubblegun$impactEffects(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            LivingEntity self = (LivingEntity) (Object) this;
            ImpactFx.onDamaged(self, source, amount);
            EquipmentFx.onDamaged(self);
            MinionMarks.onMinionHit(self, source);
        }
    }

    @Inject(method = "onStatusEffectApplied", at = @At("TAIL"), require = 0)
    private void bubblegun$effectApplied(StatusEffectInstance effect, @Nullable Entity source, CallbackInfo ci) {
        EffectFx.onApplied((LivingEntity) (Object) this, effect);
    }

    @Inject(method = "onStatusEffectRemoved", at = @At("TAIL"), require = 0)
    private void bubblegun$effectRemoved(StatusEffectInstance effect, CallbackInfo ci) {
        EffectFx.onRemoved((LivingEntity) (Object) this, effect);
    }
}
