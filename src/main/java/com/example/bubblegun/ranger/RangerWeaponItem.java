package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.RangerFireMode;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * One of the fifty ranger weapons. It does not shoot through vanilla item use: the client sends the player's
 * actions ({@code RangerInputPayload}) and {@link RangerCombat} fires on the server by the weapon's
 * {@link RangerWeaponSpec}. The stack keeps the rounds loaded, the fire mode and the picked ammunition
 * ({@link RangerComponents}).
 */
public class RangerWeaponItem extends Item {

    private static final int BASE_ENCHANTABILITY = 8;

    private final RangerWeaponSpec spec;

    /** A weapon with the numbers of {@code spec}. */
    public RangerWeaponItem(RangerWeaponSpec spec) {
        super(new Settings().maxDamage(spec.durability()).rarity(vanillaRarity(spec.rarity())));
        this.spec = spec;
    }

    private static Rarity vanillaRarity(RangerRarity rarity) {
        return switch (rarity) {
            case COMMON -> Rarity.COMMON;
            case UNCOMMON -> Rarity.UNCOMMON;
            case RARE -> Rarity.RARE;
            case EPIC, LEGENDARY, MYTHIC, SUPREME -> Rarity.EPIC;
        };
    }

    /** The weapon's numbers. */
    public RangerWeaponSpec spec() {
        return spec;
    }

    /** The ranger weapon in the player's main hand, or {@code null}. */
    @Nullable
    public static RangerWeaponItem held(PlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof RangerWeaponItem weapon ? weapon : null;
    }

    /** Rounds loaded in this stack. */
    public static int magazine(ItemStack stack) {
        return stack.getOrDefault(RangerComponents.MAGAZINE, 0);
    }

    /** Fire mode index stored in this stack. */
    public static int modeIndex(ItemStack stack) {
        return stack.getOrDefault(RangerComponents.FIRE_MODE, 0);
    }

    /** The ammunition picked for this stack, or {@code null} if none was picked (or it is unknown). */
    @Nullable
    public static AmmoKind selectedAmmo(ItemStack stack) {
        return AmmoKind.byId(stack.getOrDefault(RangerComponents.AMMO, "")).orElse(null);
    }

    @Override
    public int getEnchantability() {
        return BASE_ENCHANTABILITY + 2 * spec.stage();
    }

    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return !miner.isCreative();
    }

    /** Loading rounds and switching modes change the stack; the weapon must not bob as if swapped. */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return !oldStack.isOf(this) || !newStack.isOf(this);
    }

    @Override
    public Text getName(ItemStack stack) {
        return Text.translatable(getTranslationKey()).setStyle(Style.EMPTY.withColor(spec.rarity().color()
                & 0xFFFFFF));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        String key = getTranslationKey();
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_stage",
                Text.translatable("ranger_rarity.bubblegun." + spec.rarity().id())
                        .setStyle(Style.EMPTY.withColor(spec.rarity().color() & 0xFFFFFF)),
                Text.translatable("ranger_category.bubblegun." + spec.category().id()), spec.stage())
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable(key + ".role").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable(key + ".special").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_stats", number(spec.damage()),
                number(20.0f / spec.intervalFor(spec.mode(0))), magazineText()).formatted(Formatting.DARK_GREEN));
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_mode",
                modeText(spec.mode(modeIndex(stack)))).formatted(Formatting.AQUA));
        AmmoKind ammo = selectedAmmo(stack);
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_ammo", ammo == null
                ? Text.translatable("tooltip.bubblegun.ranger_ammo_basic")
                : Text.translatable("item.bubblegun." + ammo.id())).formatted(Formatting.AQUA));
        if (spec.hasSpecial()) {
            tooltip.add(Text.translatable("tooltip.bubblegun.ranger_special_cooldown",
                    number(spec.specialCooldownTicks() / 20.0f)).formatted(Formatting.DARK_PURPLE));
        }
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_controls." + spec.category().id())
                .formatted(Formatting.DARK_GRAY));
    }

    private MutableText magazineText() {
        return spec.directFeed() ? Text.translatable("tooltip.bubblegun.ranger_quiver")
                : Text.literal(Integer.toString(spec.magazine()));
    }

    private static MutableText modeText(RangerFireMode mode) {
        return Text.translatable("ranger_mode.bubblegun." + mode.id());
    }

    private static String number(float value) {
        return String.format(Locale.ROOT, value == Math.rint(value) ? "%.0f" : "%.1f", value);
    }
}
