package com.example.bubblegun.mixin.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The mod's own effects volume ({@code effectsVolume} in {@code config/bubblegun-visuals.json}): every sound of the
 * mod plays that much louder or quieter, on top of the game's volume sliders.
 */
@Mixin(SoundSystem.class)
public abstract class SoundSystemMixin {

    @Inject(method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F", at = @At("RETURN"),
            cancellable = true)
    private void bubblegun$effectsVolume(SoundInstance sound, CallbackInfoReturnable<Float> info) {
        if (BubbleGunMod.MOD_ID.equals(sound.getId().getNamespace())) {
            float scaled = info.getReturnValueF() * VisualConfig.get().effectsVolume();
            info.setReturnValue(MathHelper.clamp(scaled, 0.0f, 1.0f));
        }
    }
}
