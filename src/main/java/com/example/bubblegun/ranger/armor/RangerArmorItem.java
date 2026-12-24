package com.example.bubblegun.ranger.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Locale;

/**
 * A piece of ranger armour: normal armour plus ranged damage and ammunition efficiency. The tooltip names the set
 * and what wearing all four pieces adds ({@link RangerSetBonus}).
 */
public class RangerArmorItem extends ArmorItem {

    private final RangerArmorTier tier;
    private final AttributeModifiersComponent modifiers;

    public RangerArmorItem(RegistryEntry<ArmorMaterial> material, RangerArmorTier tier, Type type,
                           Settings settings) {
        super(material, type, settings);
        this.tier = tier;
        this.modifiers = buildModifiers(super.getAttributeModifiers(), tier, type);
    }

    /** The set this piece belongs to. */
    public RangerArmorTier tier() {
        return tier;
    }

    private static AttributeModifiersComponent buildModifiers(AttributeModifiersComponent armor,
                                                              RangerArmorTier tier, Type type) {
        AttributeModifiersComponent.Builder builder = AttributeModifiersComponent.builder();
        for (AttributeModifiersComponent.Entry entry : armor.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }
        AttributeModifierSlot slot = AttributeModifierSlot.forEquipmentSlot(type.getEquipmentSlot());
        builder.add(ModAttributes.RANGED_DAMAGE, new EntityAttributeModifier(
                Identifier.of(BubbleGunMod.MOD_ID, "ranger_armor." + type.getName() + ".ranged_damage"),
                tier.pieceRangedDamage(), EntityAttributeModifier.Operation.ADD_VALUE), slot);
        if (tier.pieceAmmoEfficiency() > 0.0) {
            builder.add(ModAttributes.AMMO_EFFICIENCY, new EntityAttributeModifier(
                    Identifier.of(BubbleGunMod.MOD_ID, "ranger_armor." + type.getName() + ".ammo_efficiency"),
                    tier.pieceAmmoEfficiency(), EntityAttributeModifier.Operation.ADD_VALUE), slot);
        }
        return builder.build();
    }

    @Override
    public AttributeModifiersComponent getAttributeModifiers() {
        return modifiers;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_armor").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.bubblegun.armor_set", Text.translatable(tier.translationKey()))
                .formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_set_bonus").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("armor_set.bubblegun." + tier.id() + ".bonus").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.bubblegun.ranger_piece_bonus",
                percent(tier.pieceRangedDamage()), percent(tier.pieceAmmoEfficiency())).formatted(Formatting.BLUE));
    }

    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.1f", share * 100.0).replace(".0", "");
    }
}
