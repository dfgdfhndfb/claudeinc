package com.example.bubblegun.client.mop;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.mop.MopAnimation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.math.MathHelper;

/**
 * The mop's indicators under the crosshair while holding it: two small soap rings for Bubble Sweep (turquoise)
 * and Soap Strike (pink) that fill up as their cooldowns run out, with the ability key's name between them, and
 * a charge arc around the crosshair while a thrust or a strike charges.
 */
@Environment(EnvType.CLIENT)
public final class MopHud {

    private static final int RING_RADIUS = 5;
    private static final int RING_GAP = 9;
    private static final int BELOW_CROSSHAIR = 14;
    private static final int CHARGE_RADIUS = 10;
    private static final int SWEEP_COLOR = 0xFF71E5E8;
    private static final int STRIKE_COLOR = 0xFFF4B5E8;
    private static final int EMPTY_COLOR = 0x6624244E;
    private static final int CHARGE_COLOR = 0xFFA8F3FF;
    private static final int FULL_COLOR = 0xFFFFFFFF;

    private MopHud() {
    }

    /** Registers the HUD layer. Call once from the client entrypoint. */
    public static void register() {
        HudRenderCallback.EVENT.register(MopHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.options.hudHidden || !player.getMainHandStack().isOf(ModItems.BUBBLE_MOP)) {
            return;
        }
        float tickDelta = tickCounter.getTickDelta(true);
        int centerX = context.getScaledWindowWidth() / 2;
        int centerY = context.getScaledWindowHeight() / 2;
        int ringsY = centerY + BELOW_CROSSHAIR;
        ring(context, centerX - RING_GAP, ringsY, RING_RADIUS, 1.0f - MopInput.sweepCooldown(player), SWEEP_COLOR);
        ring(context, centerX + RING_GAP, ringsY, RING_RADIUS, 1.0f - MopInput.strikeCooldown(player), STRIKE_COLOR);
        TextRenderer font = client.textRenderer;
        String key = MopInput.abilityKey().getBoundKeyLocalizedText().getString();
        context.getMatrices().push();
        context.getMatrices().translate(centerX, ringsY - 2.0f, 0.0f);
        context.getMatrices().scale(0.5f, 0.5f, 1.0f);
        context.drawCenteredTextWithShadow(font, key, 0, 0, 0xFFE0F4FF);
        context.getMatrices().pop();

        float charge = MopAnimations.thrustCharge(player, tickDelta);
        float strike = MopAnimations.strikeCharge(player, tickDelta);
        float shown = Math.max(charge, strike);
        boolean charging = MopAnimations.move(player, MopAnimation.THRUST_CHARGE,
                tickDelta) != null || strike >= 0.0f;
        if (charging) {
            arc(context, centerX, centerY, CHARGE_RADIUS, shown, shown >= 1.0f ? FULL_COLOR : CHARGE_COLOR);
        }
    }

    /** A ring that fills clockwise from the top: dim where empty, coloured where filled. */
    private static void ring(DrawContext context, int centerX, int centerY, int radius, float fill, int color) {
        float filled = MathHelper.clamp(fill, 0.0f, 1.0f);
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                float distance = MathHelper.sqrt(dx * dx + dy * dy);
                if (distance > radius + 0.5f || distance < radius - 1.5f) {
                    continue;
                }
                float angle = (float) (Math.atan2(dx, -dy) / MathHelper.TAU);
                if (angle < 0.0f) {
                    angle += 1.0f;
                }
                int pixel = angle <= filled ? color : EMPTY_COLOR;
                context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, pixel);
            }
        }
        if (filled >= 1.0f) {
            context.fill(centerX - 1, centerY - radius + 1, centerX, centerY - radius + 2, 0xFFFFFFFF);
        }
    }

    /** Only the filled part of a ring: the charge around the crosshair. */
    private static void arc(DrawContext context, int centerX, int centerY, int radius, float fill, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                float distance = MathHelper.sqrt(dx * dx + dy * dy);
                if (distance > radius + 0.5f || distance < radius - 0.5f) {
                    continue;
                }
                float angle = (float) (Math.atan2(dx, -dy) / MathHelper.TAU);
                if (angle < 0.0f) {
                    angle += 1.0f;
                }
                if (angle <= fill) {
                    context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1, color);
                }
            }
        }
    }
}
