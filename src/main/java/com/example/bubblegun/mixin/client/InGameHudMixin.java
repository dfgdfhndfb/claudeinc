package com.example.bubblegun.mixin.client;

import com.example.bubblegun.client.ultimate.UltimateClientConfig;
import com.example.bubblegun.client.ultimate.UltimateCutscene;
import com.example.bubblegun.client.ultimate.UltimateHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During an ultimate's cutscene the hud gives way to cinematic bars and the skip hint. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void bubblegun$cutsceneBars(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (UltimateCutscene.get().active() && UltimateClientConfig.get().cinematicBars) {
            UltimateHud.renderCutscene(context);
            ci.cancel();
        }
    }
}
