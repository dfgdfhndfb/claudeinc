package com.example.bubblegun.summoner;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * A summoner accessory worn in the accessory bag. Its tooltip names what it does ({@code <key>.ability}) and, for
 * accessories with a price, the drawback ({@code <key>.drawback}) in red.
 */
public class SummonerAccessoryItem extends Item {

    private final boolean hasDrawback;

    /**
     * @param hasDrawback whether the tooltip shows a drawback line
     */
    public SummonerAccessoryItem(Settings settings, boolean hasDrawback) {
        super(settings);
        this.hasDrawback = hasDrawback;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".ability").formatted(Formatting.LIGHT_PURPLE));
        if (hasDrawback) {
            tooltip.add(Text.translatable(getTranslationKey() + ".drawback").formatted(Formatting.RED));
        }
        tooltip.add(Text.translatable("tooltip.bubblegun.accessory_worn").formatted(Formatting.DARK_GRAY));
    }
}
