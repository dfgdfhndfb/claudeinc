package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Rarity;

import java.util.List;

/**
 * Ranger ammunition: a basic round of one family, or a special bubble charge fired in place of a basic round by
 * any compatible weapon. Weapons find it in the player's inventory ({@link RangerAmmo}).
 */
public class RangerAmmoItem extends Item {

    private static final int STACK_SIZE = 64;

    private final AmmoKind kind;

    /** Ammunition of {@code kind}. */
    public RangerAmmoItem(AmmoKind kind) {
        super(new Settings().maxCount(STACK_SIZE).rarity(kind.isSpecial() ? Rarity.UNCOMMON : Rarity.COMMON));
        this.kind = kind;
    }

    /** What kind of ammunition this is. */
    public AmmoKind kind() {
        return kind;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".desc").formatted(Formatting.GRAY));
        MutableText categories = Text.empty();
        boolean first = true;
        for (WeaponCategory category : WeaponCategory.values()) {
            if (kind.fits(category)) {
                if (!first) {
                    categories.append(", ");
                }
                categories.append(Text.translatable("ranger_category.bubblegun." + category.id()));
                first = false;
            }
        }
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_ammo_fits", categories).formatted(Formatting.AQUA));
        tooltip.add(Text.translatable(kind.isSpecial() ? "tooltip.bubblegun.ranger_ammo_special"
                : "tooltip.bubblegun.ranger_ammo_base").formatted(Formatting.DARK_GRAY));
    }
}
