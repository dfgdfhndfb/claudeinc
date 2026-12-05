package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ui.BossBarStyle;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.entity.boss.BossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the health bars of the mod's mini-bosses in the mod's style ({@link BossBarStyle}); other bars stay as
 * they are. Optional: if the game's method ever moves, the mod's bars just look like any other.
 */
@Mixin(BossBarHud.class)
public abstract class BossBarHudMixin {

    @Inject(method = "renderBossBar(Lnet/minecraft/client/gui/DrawContext;IILnet/minecraft/entity/boss/BossBar;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void bubblegun$ownBar(DrawContext context, int x, int y, BossBar bar, CallbackInfo ci) {
        if (BossBarStyle.isOwn(bar)) {
            BossBarStyle.draw(context, x, y, bar);
            ci.cancel();
        }
    }
}
