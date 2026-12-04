package com.example.bubblegun.client.accessory;

import com.example.bubblegun.accessory.AccessoryCategory;
import com.example.bubblegun.accessory.AccessoryRarity;
import com.example.bubblegun.accessory.AccessorySlotType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ItemStack;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * The item info panel on the right of the accessory bag: a big icon, name, rarity, kind, description, special
 * abilities, stat bonuses and which slots the accessory fits, plus the equip / take off button.
 *
 * <p>Descriptions come from the language keys {@code <item key>.desc} and {@code <item key>.ability} when they
 * exist, and from the item's lore. Collapsed, the description shows its first lines only.
 */
@Environment(EnvType.CLIENT)
final class AccessoryInfoPanel {

    /** What the button under the info does. */
    enum Action {
        NONE, EQUIP, UNEQUIP
    }

    private static final int PADDING = 5;
    private static final int ICON_BOX = 36;
    private static final int LINE_HEIGHT = 10;
    private static final int COLLAPSED_DESCRIPTION_LINES = 3;
    private static final int BUTTON_HEIGHT = 14;
    private static final float ICON_SCALE = 2.0f;

    private final TextRenderer font;
    private final int x;
    private final int y;
    private final int width;
    private final int height;

    AccessoryInfoPanel(TextRenderer font, int x, int y, int width, int height) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    /** Left, top, right and bottom of the action button. */
    int[] buttonBounds() {
        int top = y + height - PADDING - BUTTON_HEIGHT;
        return new int[] {x + PADDING, top, x + width - PADDING, top + BUTTON_HEIGHT};
    }

    /** Whether the point lies on the action button. */
    boolean isOnButton(double mouseX, double mouseY) {
        int[] bounds = buttonBounds();
        return mouseX >= bounds[0] && mouseX < bounds[2] && mouseY >= bounds[1] && mouseY < bounds[3];
    }

    /** Draws the panel with nothing chosen: a big bubble and a hint. */
    void drawEmpty(DrawContext context, float time) {
        BubbleGui.panel(context, x, y, width, height, BubbleGui.GLASS_BLUE, BubbleGui.OUTLINE);
        int centerX = x + width / 2;
        int centerY = y + height / 2 - 20;
        float bob = 2.0f * (float) Math.sin(time * 1.3f);
        BubbleGui.bubble(context, centerX, Math.round(centerY + bob), 14, 0.9f, time);
        BubbleGui.bubble(context, centerX + 16, Math.round(centerY - 14 - bob), 4, 0.7f, time);
        int lineY = centerY + 24;
        for (OrderedText line : font.wrapLines(Text.translatable("gui.bubblegun.accessory_bag.pick"),
                width - 2 * PADDING)) {
            context.drawCenteredTextWithShadow(font, line, centerX, lineY, BubbleGui.SILVER);
            lineY += LINE_HEIGHT;
        }
    }

    /**
     * Draws everything about the accessory.
     *
     * @param action    the button to show, if any
     * @param expanded  whether to show the whole description
     * @param hovered   whether the mouse is over the button
     */
    void draw(DrawContext context, ItemStack stack, Action action, boolean expanded, boolean hovered, float time) {
        BubbleGui.panel(context, x, y, width, height, BubbleGui.GLASS_BLUE, BubbleGui.OUTLINE);
        AccessoryRarity rarity = AccessoryRarity.of(stack);
        int rarityColor = frameColor(rarity, time, 0);
        int left = x + PADDING;
        int top = y + PADDING + 1;

        // Big icon in a rarity frame.
        context.fill(left, top, left + ICON_BOX, top + ICON_BOX, 0xE00D1726);
        context.drawBorder(left, top, ICON_BOX, ICON_BOX, rarityColor);
        if (rarity.glows()) {
            float pulse = 0.35f + 0.25f * (float) Math.sin(time * 3.0f);
            context.drawBorder(left - 1, top - 1, ICON_BOX + 2, ICON_BOX + 2, BubbleGui.fade(rarityColor, pulse));
        }
        context.getMatrices().push();
        context.getMatrices().translate(left + 2, top + 2, 0);
        context.getMatrices().scale(ICON_SCALE, ICON_SCALE, 1.0f);
        context.drawItem(stack, 0, 0);
        context.getMatrices().pop();

        // Rarity, kind and slots beside the icon.
        int textX = left + ICON_BOX + 4;
        int textWidth = x + width - PADDING - textX;
        context.drawText(font, fit(Text.translatable(rarity.translationKey()), textWidth), textX, top + 2,
                rarityColor, true);
        AccessoryCategory category = AccessoryCategory.of(stack);
        Text kind = category == null
                ? Text.translatable("accessory_category.bubblegun.none")
                : Text.translatable(category.translationKey());
        context.drawText(font, fit(kind, textWidth), textX, top + 14, BubbleGui.SILVER, false);
        context.drawText(font, fit(Text.translatable("gui.bubblegun.accessory_bag.accessory"), textWidth),
                textX, top + 25, BubbleGui.DIM_TEXT, false);

        int[] button = buttonBounds();
        int contentBottom = action == Action.NONE ? y + height - PADDING : button[1] - 3;
        int lineY = top + ICON_BOX + 5;
        context.enableScissor(x + 1, lineY, x + width - 1, contentBottom);
        int innerWidth = width - 2 * PADDING;
        for (OrderedText line : font.wrapLines(stack.getName(), innerWidth)) {
            context.drawText(font, line, left, lineY, rarityColor, true);
            lineY += LINE_HEIGHT;
        }
        BubbleGui.rainbowLine(context, left, lineY, innerWidth, time);
        lineY += 5;
        lineY = drawDescription(context, stack, left, lineY, innerWidth, expanded);
        lineY = drawSection(context, "gui.bubblegun.accessory_bag.abilities", abilityLines(stack), left, lineY,
                innerWidth);
        lineY = drawSection(context, "gui.bubblegun.accessory_bag.bonuses", bonusLines(stack), left, lineY,
                innerWidth);
        drawSection(context, "gui.bubblegun.accessory_bag.requirements", requirementLines(stack), left, lineY,
                innerWidth);
        context.disableScissor();

        if (action != Action.NONE) {
            drawButton(context, action, hovered, button);
        }
    }

    private int drawDescription(DrawContext context, ItemStack stack, int left, int top, int innerWidth,
                                boolean expanded) {
        List<OrderedText> lines = new ArrayList<>();
        String key = stack.getItem().getTranslationKey() + ".desc";
        if (I18n.hasTranslation(key)) {
            lines.addAll(font.wrapLines(Text.translatable(key), innerWidth));
        }
        for (Text lore : stack.getOrDefault(DataComponentTypes.LORE, LoreComponent.DEFAULT).lines()) {
            lines.addAll(font.wrapLines(lore, innerWidth));
        }
        if (lines.isEmpty()) {
            lines.addAll(font.wrapLines(Text.translatable("gui.bubblegun.accessory_bag.no_description"),
                    innerWidth));
        }
        int shown = expanded ? lines.size() : Math.min(lines.size(), COLLAPSED_DESCRIPTION_LINES);
        int lineY = top;
        for (int i = 0; i < shown; i++) {
            context.drawText(font, lines.get(i), left, lineY, BubbleGui.SILVER, false);
            lineY += LINE_HEIGHT;
        }
        if (shown < lines.size()) {
            context.drawText(font, Text.translatable("gui.bubblegun.accessory_bag.more"), left, lineY,
                    BubbleGui.DIM_TEXT, false);
            lineY += LINE_HEIGHT;
        }
        return lineY + 3;
    }

    /** Draws a titled list; nothing if it is empty. Returns where the next section starts. */
    private int drawSection(DrawContext context, String titleKey, List<Text> entries, int left, int top,
                            int innerWidth) {
        if (entries.isEmpty()) {
            return top;
        }
        int lineY = top;
        context.drawText(font, Text.translatable(titleKey), left, lineY, BubbleGui.TURQUOISE, true);
        lineY += LINE_HEIGHT;
        for (Text entry : entries) {
            for (OrderedText line : font.wrapLines(Text.literal("• ").append(entry), innerWidth)) {
                context.drawText(font, line, left, lineY, BubbleGui.TEXT, false);
                lineY += LINE_HEIGHT;
            }
        }
        return lineY + 3;
    }

    private static List<Text> abilityLines(ItemStack stack) {
        String key = stack.getItem().getTranslationKey() + ".ability";
        return I18n.hasTranslation(key) ? List.of(Text.translatable(key).formatted(Formatting.LIGHT_PURPLE))
                : List.of();
    }

    /** Stat bonuses, worded like the vanilla attribute tooltip. */
    private static List<Text> bonusLines(ItemStack stack) {
        AttributeModifiersComponent modifiers = stack.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                AttributeModifiersComponent.DEFAULT);
        if (modifiers.modifiers().isEmpty()) {
            modifiers = stack.getItem().getAttributeModifiers();
        }
        List<Text> lines = new ArrayList<>();
        for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
            EntityAttributeModifier modifier = entry.modifier();
            double value = modifier.value();
            if (value == 0.0) {
                continue;
            }
            boolean percent = modifier.operation() != EntityAttributeModifier.Operation.ADD_VALUE;
            double shown = Math.abs(percent ? value * 100.0 : value);
            String sign = value > 0 ? "plus" : "take";
            MutableText line = Text.translatable("attribute.modifier." + sign + "." + modifier.operation().getId(),
                    AttributeModifiersComponent.DECIMAL_FORMAT.format(shown),
                    Text.translatable(entry.attribute().value().getTranslationKey()));
            lines.add(line.formatted(value > 0 ? Formatting.GREEN : Formatting.RED));
        }
        return lines;
    }

    /** Which equipment slots the accessory fits. */
    private static List<Text> requirementLines(ItemStack stack) {
        MutableText slots = Text.empty();
        boolean first = true;
        for (AccessorySlotType type : AccessorySlotType.values()) {
            if (type.accepts(stack)) {
                if (!first) {
                    slots.append(", ");
                }
                slots.append(Text.translatable(type.translationKey()));
                first = false;
            }
        }
        return List.of(Text.translatable("gui.bubblegun.accessory_bag.slot", slots).formatted(Formatting.AQUA));
    }

    private void drawButton(DrawContext context, Action action, boolean hovered, int[] bounds) {
        int fill = action == Action.EQUIP ? 0xFF2F8C92 : 0xFF8A4A7E;
        if (hovered) {
            fill = action == Action.EQUIP ? 0xFF3FB3B8 : 0xFFB062A1;
        }
        context.fill(bounds[0] + 1, bounds[1], bounds[2] - 1, bounds[3], fill);
        context.fill(bounds[0], bounds[1] + 1, bounds[2], bounds[3] - 1, fill);
        context.fill(bounds[0] + 1, bounds[1], bounds[2] - 1, bounds[1] + 1, BubbleGui.fade(0xFFFFFFFF, 0.55f));
        context.fill(bounds[0] + 1, bounds[3] - 1, bounds[2] - 1, bounds[3], 0x66000000);
        Text label = Text.translatable(action == Action.EQUIP
                ? "gui.bubblegun.accessory_bag.equip" : "gui.bubblegun.accessory_bag.unequip");
        context.drawCenteredTextWithShadow(font, label, (bounds[0] + bounds[2]) / 2, bounds[1] + 3,
                BubbleGui.TEXT);
    }

    /** Text cut to the width, with an ellipsis if it does not fit. */
    private OrderedText fit(Text text, int maxWidth) {
        if (font.getWidth(text) <= maxWidth) {
            return text.asOrderedText();
        }
        String ellipsis = "…";
        String trimmed = font.trimToWidth(text.getString(), Math.max(0, maxWidth - font.getWidth(ellipsis)));
        return Text.literal(trimmed + ellipsis).setStyle(text.getStyle()).asOrderedText();
    }

    /**
     * Frame colour of a rarity at this moment: mythic runs through the rainbow, legendary pulses.
     *
     * @param seed keeps neighbouring frames out of step
     */
    static int frameColor(AccessoryRarity rarity, float time, int seed) {
        return switch (rarity) {
            case MYTHIC -> BubbleGui.rainbow(time * 0.4f + seed * 0.09f);
            case LEGENDARY -> BubbleGui.fade(rarity.color(), 0.75f + 0.25f * (float) Math.sin(time * 3.0f + seed));
            default -> rarity.color();
        };
    }
}
