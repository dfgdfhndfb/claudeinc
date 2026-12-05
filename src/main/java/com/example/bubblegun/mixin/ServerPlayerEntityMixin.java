package com.example.bubblegun.mixin;

import com.example.bubblegun.visual.CritFx;
import com.example.bubblegun.visual.WeaponVisuals;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives the game's own critical hits (struck while falling) the mod's crit look ({@link CritFx}) when they are
 * dealt with one of the mod's weapons. Optional: if the game's method ever moves, only this touch is lost.
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {

    @Inject(method = "addCritParticles", at = @At("HEAD"), require = 0)
    private void bubblegun$critEffects(Entity target, CallbackInfo ci) {
        ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
        if (target instanceof LivingEntity living && WeaponVisuals.of(player.getMainHandStack()) != null) {
            CritFx.play(player, living);
        }
    }
}
