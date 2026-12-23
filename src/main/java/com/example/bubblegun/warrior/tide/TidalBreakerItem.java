package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.WeaponBehavior;
import com.example.bubblegun.warrior.WeaponSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Tidal Breaker as an item: a warrior weapon that keeps its Ocean Pressure ({@link TideComponents}) and does
 * not bob in the hand when the pressure changes. Once the pressure has drained away the component is dropped, so
 * an idle hammer is the plain item again.
 */
public class TidalBreakerItem extends WarriorWeaponItem {

    /** Drained pressure is tidied away this often, ticks. */
    private static final int TIDY_EVERY = 20;

    /**
     * @param enchantability how well it takes enchantments
     */
    public TidalBreakerItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds, Rarity rarity,
                            int enchantability) {
        super(spec, behavior, sounds, settings(spec, rarity), enchantability);
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, world, entity, slot, selected);
        if (!world.isClient() && world.getTime() % TIDY_EVERY == 0) {
            TidePressure.tidy(stack, world.getTime());
        }
    }

    /** Gaining and spending pressure change the stack; the hammer must not bob as if swapped. */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return !oldStack.isOf(this) || !newStack.isOf(this);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        String key = getTranslationKey();
        tooltip.add(Text.translatable(key + ".passive").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable(key + ".breaker").formatted(Formatting.BLUE));
        tooltip.add(Text.translatable(key + ".ultimate").formatted(Formatting.GOLD));
    }
}
