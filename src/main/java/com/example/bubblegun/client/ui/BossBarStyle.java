package com.example.bubblegun.client.ui;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The health bar of the mod's mini-bosses (the Bubble Mimic), drawn in the mod's style in place of the game's:
 * a glass tube in a light frame, filled with a violet-to-turquoise gradient that shimmers, notches every tenth,
 * a pale strip showing the health just lost (it drains away after a moment), a bubble riding the end of the fill,
 * and a red pulse once the creature is enraged (its bar turned red).
 */
@Environment(EnvType.CLIENT)
public final class BossBarStyle {

    /** The game's bar size, kept so the name and other bars sit where they always do. */
    private static final int WIDTH = 182;
    private static final int HEIGHT = 5;
    private static final int FRAME = 0xCCEDE6F7;
    private static final int TUBE = 0xCC0E1028;
    private static final int FROM = 0xFF9A4BE0;
    private static final int TO = 0xFF40E8D8;
    private static final int RAGE_FROM = 0xFFE0408A;
    private static final int RAGE_TO = 0xFFFF9A5A;
    private static final int LOST = 0xCCFFE6F0;
    private static final int NOTCH = 0x88070818;
    private static final float LOST_DRAIN_PER_FRAME = 0.006f;

    /** How full the pale "just lost" strip of each bar is. */
    private static final Map<UUID, Float> LOST_SHARE = new HashMap<>();

    private BossBarStyle() {
    }

    /** Whether a boss bar belongs to one of the mod's creatures (named after its entity type). */
    public static boolean isOwn(BossBar bar) {
        return bar.getName().getContent() instanceof TranslatableTextContent translatable
                && translatable.getKey().startsWith("entity." + BubbleGunMod.MOD_ID + ".");
    }

    /** Draws the bar at the game's place for it. */
    public static void draw(DrawContext context, int x, int y, BossBar bar) {
        float time = BubbleGui.seconds();
        float share = MathHelper.clamp(bar.getPercent(), 0.0f, 1.0f);
        boolean rage = bar.getColor() == BossBar.Color.RED;
        float lost = Math.max(share, LOST_SHARE.getOrDefault(bar.getUuid(), share) - LOST_DRAIN_PER_FRAME);
        LOST_SHARE.put(bar.getUuid(), lost);
        if (LOST_SHARE.size() > 16) {
            LOST_SHARE.keySet().removeIf(id -> !id.equals(bar.getUuid()));
        }

        context.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, FRAME);
        context.fill(x, y, x + WIDTH, y + HEIGHT, TUBE);
        int filled = Math.round(WIDTH * share);
        int lostEnd = Math.round(WIDTH * lost);
        if (lostEnd > filled) {
            context.fill(x + filled, y, x + lostEnd, y + HEIGHT, LOST);
        }
        boolean animated = VisualConfig.get().uiAnimations();
        float pulse = rage && animated ? 0.75f + 0.25f * MathHelper.sin(time * 8.0f) : 1.0f;
        for (int i = 0; i < filled; i++) {
            float along = i / (float) WIDTH;
            float shimmer = animated ? 0.08f * MathHelper.sin(along * 20.0f - time * 3.0f) : 0.0f;
            float blend = MathHelper.clamp(along + shimmer, 0.0f, 1.0f);
            int color = mix(rage ? RAGE_FROM : FROM, rage ? RAGE_TO : TO, blend);
            context.fill(x + i, y, x + i + 1, y + HEIGHT, BubbleGui.fade(color, pulse));
        }
        // Light on the glass: a bright line along the top of the fill.
        context.fill(x, y, x + filled, y + 1, 0x55FFFFFF);
        for (int notch = 1; notch < 10; notch++) {
            int at = x + WIDTH * notch / 10;
            context.fill(at, y + 1, at + 1, y + HEIGHT, NOTCH);
        }
        if (filled > 2) {
            BubbleGui.bubble(context, x + filled, y + HEIGHT / 2, 3, 0.9f, time);
        }
    }

    private static int mix(int from, int to, float amount) {
        int color = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            color |= Math.round(MathHelper.lerp(amount, a, b)) << shift;
        }
        return color;
    }
}
