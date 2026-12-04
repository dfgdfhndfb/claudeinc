package com.example.bubblegun.accessory;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * An amulet that changes the bubbles of the bubble blower while worn in the accessory bag. Its bonus is an
 * attribute modifier in the item's {@code attribute_modifiers} component (hidden from the vanilla tooltip, which
 * would name a wrong slot); {@link AccessoryEffects} applies it while the amulet is worn.
 */
public class BubbleAmuletItem extends Item {

    public BubbleAmuletItem(Settings settings) {
        super(settings.maxCount(1));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".ability").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("tooltip.bubblegun.amulet_worn").formatted(Formatting.DARK_GRAY));
    }
}
