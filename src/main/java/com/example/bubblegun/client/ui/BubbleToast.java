package com.example.bubblegun.client.ui;

import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

/**
 * A notice card of the mod in the corner of the screen, in the mod's panel style: a deep blue glass card with a
 * light outline in its accent colour, the item popping in on the left, a title in the accent colour over a line
 * of detail, a pixel bubble in the corner; precious things also get a shimmering rainbow line and sparkles round
 * the icon. Without UI animations the icon simply sits still.
 */
@Environment(EnvType.CLIENT)
public final class BubbleToast implements Toast {

    private static final int WIDTH = 160;
    private static final int HEIGHT = 32;
    private static final long SHOW_MS = 5000L;
    private static final long POP_MS = 350L;
    private static final int ICON_X = 8;
    private static final int ICON_Y = 8;
    private static final int TEXT_X = 30;
    private static final int TEXT_RIGHT_MARGIN = 10;
    private static final float POP_OVERSHOOT = 1.70158f;
    private static final String ELLIPSIS = "…";

    private final ItemStack icon;
    private final Text title;
    private final Text detail;
    private final int accent;
    private final boolean precious;

    /**
     * @param icon     the item shown (may be empty)
     * @param title    the first line
     * @param detail   the second line (cut to fit)
     * @param accent   the accent colour (0xRRGGBB); ignored for rainbow cards
     * @param precious whether the card shimmers (legendary things)
     */
    public BubbleToast(ItemStack icon, Text title, Text detail, int accent, boolean precious) {
        this.icon = icon.copy();
        this.title = title;
        this.detail = detail;
        this.accent = 0xFF000000 | accent;
        this.precious = precious;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public Visibility draw(DrawContext context, ToastManager manager, long startTime) {
        float time = BubbleGui.seconds();
        TextRenderer font = manager.getClient().textRenderer;
        BubbleGui.panel(context, 0, 0, WIDTH, HEIGHT, BubbleGui.fade(BubbleGui.DEEP_BLUE, 0.94f),
                BubbleGui.fade(accent, 0.85f));
        context.fill(2, 4, 3, HEIGHT - 4, BubbleGui.fade(accent, 0.9f));
        BubbleGui.bubble(context, WIDTH - 9, 8, 3, 0.8f, time);
        drawIcon(context, startTime, time);
        int textWidth = WIDTH - TEXT_X - TEXT_RIGHT_MARGIN;
        OrderedText titleLine = trim(font, title, textWidth);
        OrderedText detailLine = trim(font, detail, textWidth);
        context.drawText(font, titleLine, TEXT_X, 7, accent, false);
        context.drawText(font, detailLine, TEXT_X, 18, BubbleGui.TEXT, false);
        if (precious) {
            BubbleGui.rainbowLine(context, 6, HEIGHT - 4, WIDTH - 12, time);
        }
        double shown = SHOW_MS * manager.getNotificationDisplayTimeMultiplier();
        return startTime >= shown ? Visibility.HIDE : Visibility.SHOW;
    }

    /** The item, popping in with a springy overshoot; precious ones twinkle in their frame. */
    private void drawIcon(DrawContext context, long startTime, float time) {
        if (icon.isEmpty()) {
            return;
        }
        float scale = 1.0f;
        if (VisualConfig.get().uiAnimations() && startTime < POP_MS) {
            float back = startTime / (float) POP_MS - 1.0f;
            scale = Math.max(0.1f, 1.0f + (POP_OVERSHOOT + 1.0f) * back * back * back + POP_OVERSHOOT * back * back);
        }
        context.getMatrices().push();
        context.getMatrices().translate(ICON_X + 8.0f, ICON_Y + 8.0f, 0.0f);
        context.getMatrices().scale(scale, scale, 1.0f);
        context.drawItem(icon, -8, -8);
        context.getMatrices().pop();
        if (precious && VisualConfig.get().uiAnimations()) {
            BubbleGui.sparkles(context, ICON_X, ICON_Y, accent, time, MathHelper.floor(time));
        }
    }

    /** The text cut to fit {@code width}, with an ellipsis if anything was cut. */
    private static OrderedText trim(TextRenderer font, Text text, int width) {
        if (font.getWidth(text) <= width) {
            return text.asOrderedText();
        }
        String cut = font.trimToWidth(text.getString(), Math.max(0, width - font.getWidth(ELLIPSIS)));
        return Text.literal(cut + ELLIPSIS).setStyle(text.getStyle()).asOrderedText();
    }
}
