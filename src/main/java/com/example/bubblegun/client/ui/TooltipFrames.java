package com.example.bubblegun.client.ui;

import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.client.ranger.RangerTooltips;
import com.example.bubblegun.visual.RarityVisuals;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/**
 * Tooltips and slots of the mod's items in every inventory, in the mod's panel style. The tooltip of a mod item
 * gets a deep blue-grey glass background and a frame in its rarity's colour (fading downwards; running through
 * the rainbow for mythic ones, with sparkles at the corners for legendary and mythic). In inventories, slots
 * holding rare-or-better mod items glow faintly in their rarity's colour, legendary ones breathing. Ranger weapons
 * use their own rarity's colour and frame ({@link RangerTooltips}).
 *
 * <p>The screen marks which stack's tooltip it is drawing ({@link #begin}/{@link #end}); the tooltip
 * background then asks {@link #current()}.
 */
@Environment(EnvType.CLIENT)
public final class TooltipFrames {

    private static final int BACKGROUND = 0xF0141A2E;
    private static final int TOP_ALPHA = 0xE0;
    private static final int BOTTOM_ALPHA = 0x70;
    private static final int SLOT_FILL_ALPHA = 0x22;
    private static final int SLOT_EDGE_ALPHA = 0x66;
    private static final float BREATH_SPEED = 2.5f;

    private static ItemStack current = ItemStack.EMPTY;

    private TooltipFrames() {
    }

    /** A screen starts drawing the tooltip of {@code stack}. */
    public static void begin(ItemStack stack) {
        current = RarityVisuals.isModItem(stack) ? stack : ItemStack.EMPTY;
    }

    /** The screen is done with the tooltip. */
    public static void end() {
        current = ItemStack.EMPTY;
    }

    /** The mod item whose tooltip is being drawn, or an empty stack. */
    public static ItemStack current() {
        return current;
    }

    /**
     * Redraws a tooltip background (as the game laid it out) for the current mod item.
     *
     * @param x      left of the tooltip's text
     * @param y      top of the tooltip's text
     * @param width  width of the text
     * @param height height of the text
     * @param z      depth to draw at
     */
    public static void drawBackground(DrawContext context, int x, int y, int width, int height, int z) {
        if (current.isEmpty()) {
            return;
        }
        float time = BubbleGui.seconds();
        AccessoryRarity rarity = RarityVisuals.of(current);
        int ranger = RangerTooltips.frameColor(current);
        int rgb = ranger >= 0 ? ranger : RarityVisuals.color(rarity, time * 20.0f);
        boolean sparkles = ranger >= 0 ? RangerTooltips.sparkles(current) : rarity.glows();
        int left = x - 3;
        int top = y - 3;
        int right = x + width + 3;
        int bottom = y + height + 3;
        context.fill(left, top - 1, right, bottom + 1, z, BACKGROUND);
        context.fill(left - 1, top, left, bottom, z, BACKGROUND);
        context.fill(right, top, right + 1, bottom, z, BACKGROUND);
        int topColor = TOP_ALPHA << 24 | rgb;
        int bottomColor = BOTTOM_ALPHA << 24 | rgb;
        context.fill(left, top, right, top + 1, z, topColor);
        context.fill(left, bottom - 1, right, bottom, z, bottomColor);
        context.fillGradient(left, top + 1, left + 1, bottom - 1, z, topColor, bottomColor);
        context.fillGradient(right - 1, top + 1, right, bottom - 1, z, topColor, bottomColor);
        // A faint glint under the top edge, like light on glass.
        context.fill(left + 2, top + 1, left + 6, top + 2, z, 0x50FFFFFF);
        if (sparkles && VisualConfig.get().uiAnimations()) {
            corners(context, left, top, right, bottom, z, rgb, time);
        }
        RangerTooltips.drawCorners(context, current, left, top, right, bottom, z);
    }

    /** Blinking sparkles on the four corners of a precious item's frame. */
    private static void corners(DrawContext context, int left, int top, int right, int bottom, int z, int rgb,
                                float time) {
        int[][] points = {{left, top}, {right - 1, top}, {left, bottom - 1}, {right - 1, bottom - 1}};
        for (int i = 0; i < points.length; i++) {
            float blink = 0.5f + 0.5f * MathHelper.sin(time * 4.0f + i * 1.6f);
            int color = BubbleGui.fade(0xFF000000 | rgb, 0.4f + 0.6f * blink);
            int px = points[i][0];
            int py = points[i][1];
            context.fill(px - 1, py, px + 2, py + 1, z, color);
            context.fill(px, py - 1, px + 1, py + 2, z, color);
        }
    }

    /**
     * A faint glow in a slot holding a rare-or-better mod item (under the item).
     *
     * @param x left of the slot's item, in the screen's coordinates
     * @param y top of the slot's item
     */
    public static void drawSlotGlow(DrawContext context, ItemStack stack, int x, int y) {
        if (!RarityVisuals.isModItem(stack)) {
            return;
        }
        AccessoryRarity rarity = RarityVisuals.of(stack);
        if (rarity.ordinal() < AccessoryRarity.RARE.ordinal()) {
            return;
        }
        float time = BubbleGui.seconds();
        int rgb = RarityVisuals.color(rarity, time * 20.0f);
        float breath = rarity.glows() && VisualConfig.get().uiAnimations()
                ? 0.7f + 0.3f * MathHelper.sin(time * BREATH_SPEED) : 1.0f;
        context.fill(x, y, x + 16, y + 16, Math.round(SLOT_FILL_ALPHA * breath) << 24 | rgb);
        context.drawBorder(x, y, 16, 16, Math.round(SLOT_EDGE_ALPHA * breath) << 24 | rgb);
    }
}
