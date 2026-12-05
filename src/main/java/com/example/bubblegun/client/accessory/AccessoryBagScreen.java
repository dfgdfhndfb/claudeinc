package com.example.bubblegun.client.accessory;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.accessory.AccessoryBagItem;
import com.example.bubblegun.accessory.AccessoryBagLayout;
import com.example.bubblegun.accessory.AccessoryBagScreenHandler;
import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.accessory.AccessorySlotType;
import com.example.bubblegun.client.ui.UiSounds;
import com.example.bubblegun.client.ui.WindowAnimation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The accessory bag window in the "bubble fantasy" style: header with the fill counter and a close button, the
 * equipment panel (eight body slots around the player figure) on the left, the 6x6 storage grid in the middle,
 * the item info panel on the right, the player inventory below and the control hints along the bottom.
 * Frames show each accessory's rarity; legendary ones glow and mythic ones shimmer through the rainbow.
 *
 * <p>Left click chooses an accessory for the info panel (and picks it up as usual), right click on one in the
 * bag shows its whole description, shift-click puts it on, Q drops it.
 */
@Environment(EnvType.CLIENT)
public class AccessoryBagScreen extends HandledScreen<AccessoryBagScreenHandler> {

    private static final int CLOSE_SIZE = 9;
    private static final int PLAYER_FIGURE_SIZE = 30;
    private static final float PLAYER_FIGURE_OFFSET = 0.0625f;
    private static final float SLOT_LABEL_SCALE = 0.5f;
    private static final int RISING_BUBBLES = 9;
    /** Bubbles stuck to the outer edge of the window: x share of the width, y share of the height, radius. */
    private static final float[][] EDGE_BUBBLES = {
        {0.02f, 0.10f, 5}, {-0.01f, 0.18f, 2}, {0.98f, 0.30f, 4}, {1.01f, 0.37f, 2},
        {0.30f, 1.0f, 3}, {0.62f, 0.995f, 5}, {0.66f, 1.03f, 2}, {0.90f, -0.005f, 3}, {0.45f, -0.01f, 2},
        {-0.005f, 0.72f, 4},
    };
    private static final String[] HINT_KEYS = {"lmb", "rmb", "shift", "esc", "q"};

    @Nullable
    private Slot selected;
    private boolean expanded;
    private AccessoryInfoPanel info;
    private final WindowAnimation animation = new WindowAnimation();

    public AccessoryBagScreen(AccessoryBagScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = AccessoryBagLayout.WIDTH;
        this.backgroundHeight = AccessoryBagLayout.HEIGHT;
        this.playerInventoryTitleX = AccessoryBagLayout.PLAYER_INVENTORY_X;
        this.playerInventoryTitleY = AccessoryBagLayout.PLAYER_LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        info = new AccessoryInfoPanel(textRenderer, x + AccessoryBagLayout.INFO_X, y + AccessoryBagLayout.INFO_Y,
                AccessoryBagLayout.INFO_WIDTH, AccessoryBagLayout.INFO_HEIGHT);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (focusedSlot instanceof AccessoryBagScreenHandler.EquipmentSlot equipment && !equipment.hasStack()
                && handler.getCursorStack().isEmpty()) {
            context.drawTooltip(textRenderer, equipmentTooltip(equipment.getType()), mouseX, mouseY);
        } else {
            drawMouseoverTooltip(context, mouseX, mouseY);
        }
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        float time = BubbleGui.seconds();
        drawFrame(context, time);
        drawEquipmentPanel(context, mouseX, mouseY, time);
        BubbleGui.panel(context, x + AccessoryBagLayout.GRID_PANEL_X, y + AccessoryBagLayout.GRID_PANEL_Y,
                AccessoryBagLayout.GRID_PANEL_WIDTH, AccessoryBagLayout.GRID_PANEL_HEIGHT, BubbleGui.GLASS_BLUE,
                BubbleGui.OUTLINE);
        drawRisingBubbles(context, AccessoryBagLayout.GRID_PANEL_X, AccessoryBagLayout.GRID_PANEL_Y,
                AccessoryBagLayout.GRID_PANEL_WIDTH, AccessoryBagLayout.GRID_PANEL_HEIGHT, time, 7);
        drawSlots(context, time);
        drawInfo(context, mouseX, mouseY, time);
    }

    /** The window body, header, divider, close button and the bubbles on its edge. */
    private void drawFrame(DrawContext context, float time) {
        BubbleGui.panel(context, x, y, backgroundWidth, backgroundHeight, BubbleGui.fade(BubbleGui.DEEP_BLUE, 0.95f),
                BubbleGui.fade(BubbleGui.TURQUOISE, 0.7f));
        BubbleGui.bubble(context, x + 12, y + 10, 5, 1.0f, time);
        BubbleGui.rainbowLine(context, x + AccessoryBagLayout.MARGIN, y + AccessoryBagLayout.DIVIDER_Y,
                backgroundWidth - 2 * AccessoryBagLayout.MARGIN, time);
        for (int i = 0; i < EDGE_BUBBLES.length; i++) {
            float[] bubble = EDGE_BUBBLES[i];
            float bob = 1.5f * (float) Math.sin(time * 1.1f + i * 1.7f);
            BubbleGui.bubble(context, x + Math.round(bubble[0] * backgroundWidth),
                    y + Math.round(bubble[1] * backgroundHeight + bob), (int) bubble[2], 0.85f, time + i);
        }
    }

    private void drawEquipmentPanel(DrawContext context, int mouseX, int mouseY, float time) {
        int panelX = x + AccessoryBagLayout.EQUIPMENT_PANEL_X;
        int panelY = y + AccessoryBagLayout.EQUIPMENT_PANEL_Y;
        BubbleGui.panel(context, panelX, panelY, AccessoryBagLayout.EQUIPMENT_PANEL_WIDTH,
                AccessoryBagLayout.EQUIPMENT_PANEL_HEIGHT, BubbleGui.GLASS_BLUE, BubbleGui.OUTLINE);
        drawRisingBubbles(context, AccessoryBagLayout.EQUIPMENT_PANEL_X, AccessoryBagLayout.EQUIPMENT_PANEL_Y,
                AccessoryBagLayout.EQUIPMENT_PANEL_WIDTH, AccessoryBagLayout.EQUIPMENT_PANEL_HEIGHT, time, 3);
        // The player figure on a bubble pedestal between the two slot columns.
        int figureLeft = x + AccessoryBagLayout.EQUIPMENT_LEFT_X + 18;
        int figureRight = x + AccessoryBagLayout.EQUIPMENT_RIGHT_X - 2;
        int figureTop = y + AccessoryBagLayout.EQUIPMENT_TOP_Y;
        int figureBottom = y + AccessoryBagLayout.equipmentY(AccessoryBagLayout.EQUIPMENT_PER_COLUMN - 1) + 17;
        int pedestalY = figureBottom - 3;
        context.fill(figureLeft + 4, pedestalY, figureRight - 4, pedestalY + 2,
                BubbleGui.fade(BubbleGui.TURQUOISE, 0.35f));
        context.fill(figureLeft + 7, pedestalY + 2, figureRight - 7, pedestalY + 3,
                BubbleGui.fade(BubbleGui.TURQUOISE, 0.2f));
        if (client != null && client.player != null) {
            InventoryScreen.drawEntity(context, figureLeft, figureTop, figureRight, figureBottom, PLAYER_FIGURE_SIZE,
                    PLAYER_FIGURE_OFFSET, mouseX, mouseY, client.player);
        }
    }

    /** Small bubbles slowly rising through a panel and starting again at its bottom. */
    private void drawRisingBubbles(DrawContext context, int panelX, int panelY, int width, int height, float time,
                                   int seed) {
        for (int i = 0; i < RISING_BUBBLES; i++) {
            int hash = (i * 73 + seed * 151) * 0x9E3779B1;
            float speed = 4.0f + (hash >>> 28);
            float start = ((hash >>> 8) & 0xFF) / 255.0f;
            float progress = (time * speed / height + start) % 1.0f;
            int radius = 1 + ((hash >>> 4) & 1);
            int bubbleX = x + panelX + 4 + Math.floorMod(hash >>> 16, Math.max(1, width - 8))
                    + Math.round(1.5f * (float) Math.sin(time * 1.7f + i));
            int bubbleY = y + panelY + height - 3 - Math.round(progress * (height - 6));
            // Fade in at the bottom and out at the top.
            float alpha = Math.min(1.0f, Math.min(progress, 1.0f - progress) * 5.0f) * 0.55f;
            BubbleGui.bubble(context, bubbleX, bubbleY, radius, alpha, time + i);
        }
    }

    /** Frames of every slot, rarity frames of the accessories, and the worn markers. */
    private void drawSlots(DrawContext context, float time) {
        for (int index = 0; index < handler.slots.size(); index++) {
            Slot slot = handler.slots.get(index);
            int slotX = x + slot.x;
            int slotY = y + slot.y;
            BubbleGui.slot(context, slotX, slotY);
            if (index >= AccessoryBagItem.TOTAL_SLOTS) {
                continue;
            }
            boolean equipment = index >= AccessoryBagItem.STORAGE_SLOTS;
            if (equipment) {
                drawWornMarker(context, index - AccessoryBagItem.STORAGE_SLOTS, slot.hasStack(), slotX, slotY);
            }
            if (!slot.hasStack()) {
                continue;
            }
            AccessoryRarity rarity = AccessoryRarity.of(slot.getStack());
            int color = AccessoryInfoPanel.frameColor(rarity, time, index);
            BubbleGui.slotFrame(context, slotX, slotY, color);
            if (rarity.glows()) {
                float pulse = 0.3f + 0.3f * (float) Math.sin(time * 3.0f + index);
                BubbleGui.slotGlow(context, slotX, slotY, BubbleGui.fade(color, pulse));
                BubbleGui.sparkles(context, slotX, slotY, color, time, index);
            } else if (equipment) {
                BubbleGui.slotGlow(context, slotX, slotY, BubbleGui.fade(BubbleGui.TURQUOISE, 0.45f));
            }
            if (slot == selected) {
                BubbleGui.slotGlow(context, slotX, slotY, BubbleGui.ICE_BLUE);
            }
        }
    }

    /** The occupancy dot of an equipment slot, on the side facing the player figure. */
    private static void drawWornMarker(DrawContext context, int equipmentIndex, boolean worn, int slotX, int slotY) {
        boolean leftColumn = equipmentIndex < AccessoryBagLayout.EQUIPMENT_PER_COLUMN;
        int dotX = leftColumn ? slotX + 19 : slotX - 4;
        int color = worn ? BubbleGui.TURQUOISE : 0xFF3A3866;
        context.fill(dotX, slotY + 6, dotX + 2, slotY + 10, color);
        if (worn) {
            context.fill(dotX, slotY + 6, dotX + 1, slotY + 7, 0xFFFFFFFF);
        }
    }

    private void drawInfo(DrawContext context, int mouseX, int mouseY, float time) {
        Shown shown = shown();
        if (shown == null) {
            info.drawEmpty(context, time);
            return;
        }
        info.draw(context, shown.stack(), shown.action(), expanded,
                info.isOnButton(mouseX, mouseY), time);
    }

    /** What the info panel shows and which button it offers. */
    private record Shown(ItemStack stack, AccessoryInfoPanel.Action action) {
    }

    /**
     * The hovered accessory as a preview (no button), else the chosen one (with its button), else an
     * accessory on the cursor.
     */
    @Nullable
    private Shown shown() {
        if (focusedSlot != null && focusedSlot != selected && AccessoryBagItem.isAccessory(focusedSlot.getStack())) {
            return new Shown(focusedSlot.getStack(), AccessoryInfoPanel.Action.NONE);
        }
        if (selected != null && selected.hasStack()) {
            int index = selected.id;
            AccessoryInfoPanel.Action action = index < AccessoryBagItem.STORAGE_SLOTS
                    ? AccessoryInfoPanel.Action.EQUIP
                    : index < AccessoryBagItem.TOTAL_SLOTS ? AccessoryInfoPanel.Action.UNEQUIP
                    : AccessoryInfoPanel.Action.NONE;
            return new Shown(selected.getStack(), action);
        }
        ItemStack cursor = handler.getCursorStack();
        return AccessoryBagItem.isAccessory(cursor) ? new Shown(cursor, AccessoryInfoPanel.Action.NONE) : null;
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        Text heading = Text.translatable("gui.bubblegun.accessory_bag.title");
        context.drawText(textRenderer, heading, 21, 6, BubbleGui.TEXT, true);
        drawCloseButton(context, mouseX - x, mouseY - y);
        String counter = handler.storedCount() + " / " + AccessoryBagItem.STORAGE_SLOTS;
        int counterX = backgroundWidth - AccessoryBagLayout.MARGIN - CLOSE_SIZE - 6 - textRenderer.getWidth(counter);
        BubbleGui.bubble(context, counterX - 6, 9, 3, 0.9f, BubbleGui.seconds());
        context.drawText(textRenderer, counter, counterX, 6, BubbleGui.TURQUOISE, true);

        Text equipmentTitle = Text.translatable("gui.bubblegun.accessory_bag.equipment");
        context.drawCenteredTextWithShadow(textRenderer, equipmentTitle,
                AccessoryBagLayout.EQUIPMENT_PANEL_X + AccessoryBagLayout.EQUIPMENT_PANEL_WIDTH / 2,
                AccessoryBagLayout.EQUIPMENT_PANEL_Y + 4, BubbleGui.ICE_BLUE);
        drawSlotLabels(context);
        context.drawText(textRenderer, playerInventoryTitle, playerInventoryTitleX, playerInventoryTitleY,
                BubbleGui.SILVER, false);
        drawHints(context);
        animation.drawVeil(context, backgroundWidth, backgroundHeight, BubbleGui.DEEP_BLUE);
    }

    /** Closes after the window has dissolved (see {@link WindowAnimation}). */
    @Override
    public void close() {
        if (!animation.closing()) {
            UiSounds.play(ModSounds.UI_BAG_CLOSE, 1.0f);
        }
        if (animation.requestClose()) {
            super.close();
        }
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        if (animation.readyToClose()) {
            super.close();
        }
    }

    private void drawCloseButton(DrawContext context, int localMouseX, int localMouseY) {
        int left = closeLeft();
        int top = closeTop();
        boolean hovered = localMouseX >= left && localMouseX < left + CLOSE_SIZE
                && localMouseY >= top && localMouseY < top + CLOSE_SIZE;
        int color = hovered ? BubbleGui.PINK : BubbleGui.ICE_BLUE;
        context.fill(left, top, left + CLOSE_SIZE, top + CLOSE_SIZE, hovered ? 0x66F4B5E8 : 0x33A8F3FF);
        for (int i = 1; i < CLOSE_SIZE - 1; i++) {
            context.fill(left + i, top + i, left + i + 1, top + i + 1, color);
            context.fill(left + CLOSE_SIZE - 1 - i, top + i, left + CLOSE_SIZE - i, top + i + 1, color);
        }
    }

    private int closeLeft() {
        return backgroundWidth - AccessoryBagLayout.MARGIN - CLOSE_SIZE;
    }

    private static int closeTop() {
        return 5;
    }

    /** Tiny names under the equipment slots; the tooltip of an empty slot gives the full story. */
    private void drawSlotLabels(DrawContext context) {
        AccessorySlotType[] types = AccessorySlotType.values();
        for (int i = 0; i < types.length; i++) {
            Text label = Text.translatable(types[i].translationKey());
            float centerX = AccessoryBagLayout.equipmentX(i) + 8.0f;
            float top = AccessoryBagLayout.equipmentY(i) + 17.5f;
            context.getMatrices().push();
            context.getMatrices().translate(centerX, top, 0.0f);
            context.getMatrices().scale(SLOT_LABEL_SCALE, SLOT_LABEL_SCALE, 1.0f);
            context.drawText(textRenderer, label, -textRenderer.getWidth(label) / 2, 0, BubbleGui.SILVER, false);
            context.getMatrices().pop();
        }
    }

    /** Key caps with what they do, squeezed to the window width if needed. */
    private void drawHints(DrawContext context) {
        final int gap = 8;
        final int capGap = 3;
        int total = 0;
        for (String key : HINT_KEYS) {
            total += textRenderer.getWidth(Text.translatable("gui.bubblegun.accessory_bag.key." + key)) + 6 + capGap
                    + textRenderer.getWidth(Text.translatable("gui.bubblegun.accessory_bag.hint." + key)) + gap;
        }
        total -= gap;
        int available = backgroundWidth - 2 * AccessoryBagLayout.MARGIN;
        float scale = Math.min(1.0f, available / (float) total);
        context.getMatrices().push();
        context.getMatrices().translate(backgroundWidth / 2.0f - total * scale / 2.0f,
                AccessoryBagLayout.HINTS_Y, 0.0f);
        context.getMatrices().scale(scale, scale, 1.0f);
        int cursor = 0;
        for (String key : HINT_KEYS) {
            cursor += BubbleGui.keyCap(context, textRenderer,
                    Text.translatable("gui.bubblegun.accessory_bag.key." + key).getString(), cursor, 0) + capGap;
            Text hint = Text.translatable("gui.bubblegun.accessory_bag.hint." + key);
            context.drawText(textRenderer, hint, cursor, 1, BubbleGui.DIM_TEXT, false);
            cursor += textRenderer.getWidth(hint) + gap;
        }
        context.getMatrices().pop();
    }

    private static List<Text> equipmentTooltip(AccessorySlotType type) {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable(type.translationKey()).formatted(Formatting.AQUA));
        lines.add(Text.translatable("gui.bubblegun.accessory_bag.slot_hint." + type.name().toLowerCase(Locale.ROOT)).formatted(Formatting.GRAY));
        return lines;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (animation.closing()) {
            return true;
        }
        double localX = mouseX - x;
        double localY = mouseY - y;
        if (button == 0 && localX >= closeLeft() && localX < closeLeft() + CLOSE_SIZE
                && localY >= closeTop() && localY < closeTop() + CLOSE_SIZE) {
            close();
            return true;
        }
        Shown shown = shown();
        if (button == 0 && shown != null && shown.action() != AccessoryInfoPanel.Action.NONE
                && selected != null && info.isOnButton(mouseX, mouseY) && client != null
                && client.interactionManager != null) {
            int id = shown.action() == AccessoryInfoPanel.Action.EQUIP
                    ? selected.id
                    : AccessoryBagScreenHandler.UNEQUIP_BUTTON + selected.id - AccessoryBagItem.STORAGE_SLOTS;
            client.interactionManager.clickButton(handler.syncId, id);
            UiSounds.play(ModSounds.UI_CLICK, 1.0f);
            selected = null;
            return true;
        }
        Slot clicked = focusedSlot;
        boolean bagSlot = clicked != null && clicked.id < AccessoryBagItem.TOTAL_SLOTS;
        if (button == 1 && bagSlot && clicked.hasStack() && handler.getCursorStack().isEmpty()) {
            // Right click shows the whole description instead of picking up half a stack.
            expanded = clicked != selected || !expanded;
            selected = clicked;
            return true;
        }
        if (button == 0 && clicked != null && AccessoryBagItem.isAccessory(clicked.getStack())) {
            if (clicked != selected) {
                expanded = false;
            }
            selected = clicked;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
