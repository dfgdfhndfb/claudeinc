package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.ranger.RangerTextures;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The ultimate on the hud: a round charge indicator right of the hotbar that fills as the cooldown runs out and
 * glows when it is ready, with the cast key under it; a hint while aiming; and, during a cutscene, cinematic bars
 * with the skip hint (the rest of the hud is hidden then).
 */
@Environment(EnvType.CLIENT)
public final class UltimateHud {

    private static final Identifier GLOW = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/glow.png");
    private static final Identifier RING = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/ring.png");
    private static final Identifier BUBBLE = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ultimate/bubble.png");
    private static final int SIZE = 22;
    /** Distance from the middle of the screen to the indicator, right of the hotbar. */
    private static final int OFFSET = 98;
    /** The cinematic bars' height, as a share of the screen's. */
    private static final float BAR_SHARE = 0.11f;

    private UltimateHud() {
    }

    /** Draws the indicator and the aiming hint (the hud callback). */
    static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || UltimateCutscene.get().active()) {
            return;
        }
        UltimateKind kind = UltimateClientState.kind();
        if (kind == null) {
            return;
        }
        long now = UltimateClient.ticks();
        float time = (now + counter.getTickDelta(false)) / 20.0f;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int x = width / 2 + OFFSET;
        int y = height - SIZE - 1;
        int color = UltimateSelectScreen.colorOf(kind);
        float ready = UltimateClientState.readiness(now);
        boolean charged = ready >= 1.0f && !UltimateClientState.active();
        TextRenderer font = client.textRenderer;

        RenderSystem.enableBlend();
        float pulse = charged ? 0.65f + 0.35f * MathHelper.sin(time * 4.0f) : 0.25f + 0.35f * ready;
        tinted(context, GLOW, x - 7, y - 7, SIZE + 14, color, pulse);
        context.fill(x + 3, y + 3, x + SIZE - 3, y + SIZE - 3, 0xB0101826);
        // The charge fills the circle from the bottom.
        int fill = Math.round((SIZE - 6) * ready);
        context.fill(x + 3, y + SIZE - 3 - fill, x + SIZE - 3, y + SIZE - 3, withAlpha(color, charged ? 0.85f : 0.5f));
        tinted(context, BUBBLE, x + 5, y + 5, SIZE - 10, 0xFFFFFFFF, charged ? 1.0f : 0.55f);
        tinted(context, RING, x - 1, y - 1, SIZE + 2, charged ? 0xFFFFFFFF : color, charged ? 1.0f : 0.8f);
        RenderSystem.disableBlend();

        int left = UltimateClientState.left(now);
        Text label = UltimateClientState.active() ? Text.literal("…")
                : charged ? Text.literal("[" + UltimateInput.castKeyName() + "]")
                : Text.literal(String.valueOf((left + 19) / 20));
        int labelWidth = font.getWidth(label);
        context.drawTextWithShadow(font, label, x + (SIZE - labelWidth) / 2, y - 9, charged ? 0xFFFFFFFF : 0xFFB8C8D8);

        if (UltimateInput.aiming()) {
            Text hint = UltimateInput.aimReachable()
                    ? Text.translatable("ultimate.bubblegun.aim_hint", UltimateInput.castKeyName())
                    : Text.translatable("ultimate.bubblegun.out_of_range");
            int hintWidth = font.getWidth(hint);
            context.drawTextWithShadow(font, hint, (width - hintWidth) / 2, height - 72,
                    UltimateInput.aimReachable() ? color : 0xFFFF7070);
        }
    }

    /** Cinematic bars and the skip hint over a cutscene (drawn instead of the hud). */
    public static void renderCutscene(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int bar = Math.round(height * BAR_SHARE);
        context.fill(0, 0, width, bar, 0xF0000000);
        context.fill(0, height - bar, width, height, 0xF0000000);
        Text hint = Text.translatable("ultimate.bubblegun.skip_hint", UltimateInput.castKeyName());
        int hintWidth = client.textRenderer.getWidth(hint);
        context.drawTextWithShadow(client.textRenderer, hint, width - hintWidth - 8, height - bar / 2 - 4,
                0xA0FFFFFF);
        Text title = Text.translatable("ultimate.bubblegun.bubble_apocalypse.title");
        int titleWidth = client.textRenderer.getWidth(title);
        context.drawTextWithShadow(client.textRenderer, title, (width - titleWidth) / 2, bar / 2 - 4, 0xD06FE6FF);
    }

    /** Draws a white texture tinted with a colour at an opacity; nothing if the texture is missing. */
    static void tinted(DrawContext context, Identifier texture, int x, int y, int size, int color, float alpha) {
        if (!RangerTextures.present(texture) || alpha <= 0.0f) {
            return;
        }
        RenderSystem.setShaderColor(((color >> 16) & 0xFF) / 255.0f, ((color >> 8) & 0xFF) / 255.0f,
                (color & 0xFF) / 255.0f, Math.min(1.0f, alpha));
        context.drawTexture(texture, x, y, size, size, 0.0f, 0.0f, 1, 1, 1, 1);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** A colour with its alpha set to {@code alpha} (0..1). */
    static int withAlpha(int color, float alpha) {
        return (Math.round(Math.max(0.0f, Math.min(1.0f, alpha)) * 255.0f) << 24) | (color & 0xFFFFFF);
    }
}
