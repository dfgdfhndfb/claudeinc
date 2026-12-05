package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorStatePayload;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

/**
 * The warrior's indicators under the crosshair while holding a warrior weapon: the special ability's ring filling
 * as it recharges (with the ability key's name), a Berserker Momentum bar that glows hotter as it fills, the
 * weapon's mastery as stars, a charge arc around the crosshair, and a flashing prompt while a counter is open.
 */
@Environment(EnvType.CLIENT)
public final class WarriorHud {

    private static final int RING_RADIUS = 5;
    private static final int BELOW_CROSSHAIR = 14;
    private static final int CHARGE_RADIUS = 10;
    private static final int BAR_WIDTH = 40;
    private static final int SPECIAL_COLOR = 0xFF71E5E8;
    private static final int EMPTY_COLOR = 0x6624244E;
    private static final int CHARGE_COLOR = 0xFFA8F3FF;
    private static final int FULL_COLOR = 0xFFFFFFFF;
    private static final int MOMENTUM_COLD = 0xFFFFB347;
    private static final int MOMENTUM_HOT = 0xFFFF3B30;
    private static final int STAR_COLOR = 0xFFFFD86E;
    private static final int STAR_EMPTY = 0x88FFFFFF;

    private WarriorHud() {
    }

    /** Registers the HUD layer. Call once from the client entrypoint. */
    public static void register() {
        HudRenderCallback.EVENT.register(WarriorHud::render);
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        WarriorWeaponItem weapon = player == null ? null : WarriorAnimations.held(player);
        if (weapon == null || client.options.hudHidden) {
            return;
        }
        float tickDelta = tickCounter.getTickDelta(true);
        TextRenderer font = client.textRenderer;
        WarriorStatePayload state = WarriorInput.state();
        int centerX = context.getScaledWindowWidth() / 2;
        int centerY = context.getScaledWindowHeight() / 2;
        int ringY = centerY + BELOW_CROSSHAIR;

        float special = 1.0f - WarriorInput.specialLeft(player) / (float) Math.max(1, state.specialTotal());
        ring(context, centerX, ringY, RING_RADIUS, special, SPECIAL_COLOR);
        small(context, font, Text.literal(MopInput.abilityKey().getBoundKeyLocalizedText().getString()), centerX,
                ringY - 2, 0xFFE0F4FF);

        int barY = ringY + RING_RADIUS + 4;
        float momentum = MathHelper.clamp(state.momentum() / WarriorCombat.MOMENTUM_MAX, 0.0f, 1.0f);
        int left = centerX - BAR_WIDTH / 2;
        context.fill(left - 1, barY - 1, left + BAR_WIDTH + 1, barY + 2, 0x88101020);
        int filled = Math.round(BAR_WIDTH * momentum);
        for (int x = 0; x < filled; x++) {
            context.fill(left + x, barY, left + x + 1, barY + 1, lerpColor(MOMENTUM_COLD, MOMENTUM_HOT,
                    x / (float) BAR_WIDTH));
        }

        int level = WarriorMastery.level(state.experience());
        StringBuilder stars = new StringBuilder();
        for (int i = 0; i < WarriorMastery.MAX_LEVEL; i++) {
            stars.append(i < level ? '★' : '☆');
        }
        small(context, font, Text.literal(stars.toString()), centerX, barY + 3, level > 0 ? STAR_COLOR : STAR_EMPTY);

        float charge = WarriorAnimations.charge(player, tickDelta);
        if (WarriorAnimations.charging(player, tickDelta)) {
            arc(context, centerX, centerY, CHARGE_RADIUS, charge, charge >= 1.0f ? FULL_COLOR : CHARGE_COLOR);
        }
        if (WarriorInput.counterOpen(player) && (player.age / 3) % 2 == 0) {
            context.drawCenteredTextWithShadow(font, Text.translatable("hud.bubblegun.counter"), centerX,
                    centerY - 22, 0xFFFFE070);
        }
    }

    private static void small(DrawContext context, TextRenderer font, Text text, int x, int y, int color) {
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0.0f);
        context.getMatrices().scale(0.5f, 0.5f, 1.0f);
        context.drawCenteredTextWithShadow(font, text, 0, 0, color);
        context.getMatrices().pop();
    }

    private static int lerpColor(int from, int to, float amount) {
        int color = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            color |= Math.round(MathHelper.lerp(amount, a, b)) << shift;
        }
        return color;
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
                context.fill(centerX + dx, centerY + dy, centerX + dx + 1, centerY + dy + 1,
                        angle <= filled ? color : EMPTY_COLOR);
            }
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
