package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.client.ranger.logic.RangerLooks;
import com.example.bubblegun.client.ranger.logic.Reticles;
import com.example.bubblegun.client.ui.HudRings;
import com.example.bubblegun.ranger.core.ScopeType;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The full-screen optics of the sniper rifles while scoped in first person: the scope's reticle
 * ({@code textures/gui/ranger/scope_<type>.png}, or its shape drawn in code, {@link Reticles}), a faint lens tint in
 * the weapon's colour, the dark tube round the lens, a gentle drift with the weapon's sway and the holder's breath,
 * and the charge of a charged shot as a ring round the crosshair that flashes when full. Coming up to the eye the
 * lens grows in from larger and fades in; lowering the weapon reverses it.
 */
@Environment(EnvType.CLIENT)
public final class RangerScope {

    /** The lens fills this share of the screen's shorter side. */
    private static final float LENS_SHARE = 0.92f;
    /** Coming up, the lens starts this many times as large. */
    private static final float ENTRY_GROWTH = 0.35f;
    /** Pixels of drift per degree of sway, and of breathing. */
    private static final float SWAY_PIXELS = 2.5f;
    private static final float BREATH_PIXELS = 1.5f;
    private static final float BREATH_RATE = 1.3f;
    private static final int TUBE = 0xFF05060A;
    private static final int RETICLE = 0xE0101018;
    private static final int RETICLE_GLOW = 0x60FFFFFF;
    private static final int LENS_TINT_ALPHA = 0x1C;
    private static final int CHARGE_RADIUS = 12;

    private RangerScope() {
    }

    /** Draws the scope if one has the view; called from the HUD callback. */
    public static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        RangerHeld.Weapon weapon = RangerView.weapon();
        float tickDelta = counter.getTickDelta(true);
        float scope = RangerView.scope(tickDelta);
        if (player == null || weapon == null || scope <= 0.0f
                || !client.options.getPerspective().isFirstPerson()) {
            return;
        }
        ScopeType type = weapon.spec().scope();
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float time = BubbleGui.seconds();
        float[] sway = RangerView.sway(tickDelta);
        int size = Math.round(Math.min(width, height) * LENS_SHARE * (1.0f + ENTRY_GROWTH * (1.0f - scope)));
        int centerX = width / 2 + Math.round(-sway[0] * SWAY_PIXELS);
        int centerY = height / 2 + Math.round(sway[1] * SWAY_PIXELS
                + MathHelper.sin(time * BREATH_RATE) * BREATH_PIXELS);
        int radius = size / 2;
        int left = centerX - radius;
        int top = centerY - radius;

        RenderSystem.enableBlend();
        context.setShaderColor(1.0f, 1.0f, 1.0f, scope);
        int accent = RangerLooks.colors(weapon.id()).accent();
        lensTint(context, centerX, centerY, radius, accent);
        Identifier texture = RangerTextures.gui("scope_" + type.id());
        if (RangerTextures.present(texture)) {
            context.drawTexture(texture, left, top, size, size, 0.0f, 0.0f, size, size, size, size);
        } else {
            reticle(context, type, centerX, centerY, radius);
        }
        tube(context, centerX, centerY, radius, width, height);
        context.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        if (weapon.spec().charges()) {
            float charge = RangerAnimations.chargeProgress(player, tickDelta);
            if (charge > 0.0f) {
                boolean full = charge >= 1.0f;
                int color = full && (player.age / 2) % 2 == 0 ? 0xFFFFFFFF : RangerLooks.opaque(accent);
                HudRings.charge(context, width / 2, height / 2, CHARGE_RADIUS, charge, BubbleGui.fade(color, scope));
            }
        }
        RenderSystem.disableBlend();
    }

    /** A faint wash of the weapon's colour over the lens. */
    private static void lensTint(DrawContext context, int centerX, int centerY, int radius, int rgb) {
        int color = (LENS_TINT_ALPHA << 24) | (rgb & 0xFFFFFF);
        for (int row = -radius; row <= radius; row += 2) {
            int half = (int) Math.sqrt(Math.max(0, radius * radius - row * row));
            context.fill(centerX - half, centerY + row, centerX + half, centerY + row + 2, color);
        }
    }

    /** Dark round the lens: the scope's tube, and the screen beyond it. */
    private static void tube(DrawContext context, int centerX, int centerY, int radius, int width, int height) {
        int top = centerY - radius;
        int bottom = centerY + radius;
        context.fill(0, 0, width, Math.max(0, top), TUBE);
        context.fill(0, Math.min(height, bottom), width, height, TUBE);
        for (int row = Math.max(0, top); row < Math.min(height, bottom); row++) {
            int dy = row - centerY;
            int half = (int) Math.sqrt(Math.max(0, radius * radius - dy * dy));
            context.fill(0, row, Math.max(0, centerX - half), row + 1, TUBE);
            context.fill(Math.min(width, centerX + half), row, width, row + 1, TUBE);
        }
        // A soft inner rim, darker towards the edge.
        ring(context, centerX, centerY, radius - 1, 2, 0, 0xC0000000);
        ring(context, centerX, centerY, radius - 4, 3, 0, 0x50000000);
    }

    /** The reticle drawn in code. */
    private static void reticle(DrawContext context, ScopeType type, int centerX, int centerY, int radius) {
        for (Reticles.Piece piece : Reticles.of(type)) {
            switch (piece) {
                case Reticles.Line line -> line(context, centerX + line.x1() * radius, centerY + line.y1() * radius,
                        centerX + line.x2() * radius, centerY + line.y2() * radius, line.thickness());
                case Reticles.Ring ring -> ring(context, Math.round(centerX + ring.x() * radius),
                        Math.round(centerY + ring.y() * radius), Math.round(ring.radius() * radius),
                        ring.thickness(), ring.dashes(), RETICLE);
                case Reticles.Dot dot -> {
                    int x = Math.round(centerX + dot.x() * radius);
                    int y = Math.round(centerY + dot.y() * radius);
                    int half = Math.max(1, dot.size()) / 2;
                    context.fill(x - half - 1, y - half - 1, x + half + 2, y + half + 2, RETICLE_GLOW);
                    context.fill(x - half, y - half, x + half + 1, y + half + 1, RETICLE);
                }
            }
        }
    }

    /** A line as a run of square pixels. */
    private static void line(DrawContext context, float x1, float y1, float x2, float y2, int thickness) {
        float length = (float) Math.hypot(x2 - x1, y2 - y1);
        int steps = Math.max(1, Math.round(length));
        int size = Math.max(1, thickness);
        for (int step = 0; step <= steps; step++) {
            float t = step / (float) steps;
            int x = Math.round(x1 + (x2 - x1) * t);
            int y = Math.round(y1 + (y2 - y1) * t);
            context.fill(x, y, x + size, y + size, RETICLE);
        }
    }

    /** A circle of pixels, whole or broken into dashes. */
    private static void ring(DrawContext context, int centerX, int centerY, int radius, int thickness, int dashes,
                             int color) {
        if (radius <= 0) {
            return;
        }
        int steps = Math.max(24, Math.round(radius * 6.3f));
        int size = Math.max(1, thickness);
        for (int step = 0; step < steps; step++) {
            float t = step / (float) steps;
            if (dashes > 0 && (int) (t * dashes * 2) % 2 == 1) {
                continue;
            }
            double angle = t * Math.PI * 2.0;
            int x = (int) Math.round(centerX + Math.cos(angle) * radius);
            int y = (int) Math.round(centerY + Math.sin(angle) * radius);
            context.fill(x, y, x + size, y + size, color);
        }
    }
}
