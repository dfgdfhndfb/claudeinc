package com.example.bubblegun.mop;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The Bubble Mop Spear: a long battle mop soaked with soap, used as a spear and a two-handed pole weapon.
 *
 * <p>Held in the main hand it has medium-high damage, medium speed, more reach than a sword and extra
 * knockback. Left click swings it in a wide arc (combos and random critical hits, see {@link MopCombat}), left
 * click in a jump slams it down, holding right click charges a thrust, and the ability key spins a Bubble Sweep
 * (tap) or charges a Soap Strike (hold). Every move wears the mop down; a worn mop hits softer and looks
 * frayed. White wool or slime balls repair it on an anvil.
 */
public class BubbleMopItem extends Item {

    /** Durability of a new mop. */
    public static final int DURABILITY = 600;
    /** Attack speed attribute of a player holding the mop (4 base + the modifier below), for timing. */
    public static final double BASE_ATTACK_SPEED = 1.2;

    private static final double ATTACK_DAMAGE = 6.0;
    private static final double ATTACK_SPEED_MODIFIER = BASE_ATTACK_SPEED - 4.0;
    private static final double EXTRA_REACH = 1.5;
    private static final double EXTRA_KNOCKBACK = 0.6;

    public BubbleMopItem(Settings settings) {
        super(settings.maxDamage(DURABILITY).attributeModifiers(createModifiers()));
    }

    private static AttributeModifiersComponent createModifiers() {
        return AttributeModifiersComponent.builder()
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(BASE_ATTACK_DAMAGE_MODIFIER_ID,
                        ATTACK_DAMAGE, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(BASE_ATTACK_SPEED_MODIFIER_ID,
                        ATTACK_SPEED_MODIFIER, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, new EntityAttributeModifier(
                        Identifier.of(BubbleGunMod.MOD_ID, "mop.reach"), EXTRA_REACH,
                        EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.GENERIC_ATTACK_KNOCKBACK, new EntityAttributeModifier(
                        Identifier.of(BubbleGunMod.MOD_ID, "mop.knockback"), EXTRA_KNOCKBACK,
                        EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .build();
    }

    /** Whether the stack is so worn that the mop hits softer and looks frayed. */
    public static boolean isWorn(ItemStack stack) {
        return stack.isDamageable()
                && 1.0 - (double) stack.getDamage() / stack.getMaxDamage() < MopConfig.get().wornBelow();
    }

    /** Damage factor from wear: 1 normally, less when worn. */
    public static double efficiency(ItemStack stack) {
        return isWorn(stack) ? MopConfig.get().wornEfficiency() : 1.0;
    }

    /**
     * Uses durability, unless the soap saving of the holder's amulets spares it.
     *
     * @param amount durability points the move costs
     */
    public static void wear(ItemStack stack, PlayerEntity player, int amount) {
        if (amount <= 0 || player.getAbilities().creativeMode) {
            return;
        }
        double saving = player.getAttributeValue(ModAttributes.SOAP_SAVING);
        int used = 0;
        for (int i = 0; i < amount; i++) {
            if (player.getRandom().nextDouble() >= saving) {
                used++;
            }
        }
        if (used > 0) {
            stack.damage(used, player, EquipmentSlot.MAINHAND);
        }
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof PlayerEntity player && !player.getWorld().isClient()) {
            MopCombat.onSwingHit(player, stack, target);
        }
        return true;
    }

    @Override
    public void postDamageEntity(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof PlayerEntity player) {
            wear(stack, player, 1);
        }
    }

    @Override
    public boolean canRepair(ItemStack stack, ItemStack ingredient) {
        return ingredient.isOf(Items.SLIME_BALL) || ingredient.isOf(Items.WHITE_WOOL);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.mop_fury").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.bubblegun.mop_swing").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.mop_thrust").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.mop_slam").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.mop_special").formatted(Formatting.LIGHT_PURPLE));
        if (isWorn(stack)) {
            tooltip.add(Text.translatable("tooltip.bubblegun.mop_worn").formatted(Formatting.RED));
        }
    }
}
