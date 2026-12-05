package com.example.bubblegun.mixin;

import com.example.bubblegun.visual.ImpactFx;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shows the sparks of every hit that lands with one of the mod's weapons ({@link ImpactFx}). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(method = "damage", at = @At("RETURN"))
    private void bubblegun$impactEffects(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            ImpactFx.onDamaged((LivingEntity) (Object) this, source);
        }
    }
}
