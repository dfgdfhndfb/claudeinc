package com.example.bubblegun.armor;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * A piece of warrior armour: normal armour (with the set's knockback resistance) plus melee damage. The tooltip
 * names the set and its bonus for wearing all four pieces (see {@link WarriorSetBonus}).
 */
public class WarriorArmorItem extends ArmorItem implements DecoratedArmor {

    private final WarriorArmorTier tier;
    private final AttributeModifiersComponent modifiers;

    public WarriorArmorItem(RegistryEntry<ArmorMaterial> material, WarriorArmorTier tier, Type type,
                            Settings settings) {
        super(material, type, settings);
        this.tier = tier;
        this.modifiers = buildModifiers(super.getAttributeModifiers(), tier, type);
    }

    public WarriorArmorTier getTier() {
        return tier;
    }

    private static AttributeModifiersComponent buildModifiers(AttributeModifiersComponent armor,
                                                              WarriorArmorTier tier, Type type) {
        AttributeModifiersComponent.Builder builder = AttributeModifiersComponent.builder();
        for (AttributeModifiersComponent.Entry entry : armor.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }
        AttributeModifierSlot slot = AttributeModifierSlot.forEquipmentSlot(type.getEquipmentSlot());
        builder.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(
                Identifier.of(BubbleGunMod.MOD_ID, "armor." + type.getName() + ".attack_damage"),
                tier.pieceAttackDamage(), EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), slot);
        return builder.build();
    }

    @Override
    public AttributeModifiersComponent getAttributeModifiers() {
        return modifiers;
    }

    @Override
    public String decorStyle() {
        return "warrior";
    }

    @Override
    public String decorSetId() {
        return tier.id();
    }

    @Override
    public int decorTier() {
        return tier.ordinal();
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.warrior_armor").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.bubblegun.armor_set", Text.translatable(tier.translationKey()))
                .formatted(Formatting.AQUA));
        tooltip.add(WarriorSetBonus.describe(tier).formatted(Formatting.GRAY));
        tooltip.add(WarriorSetBonus.describeMopFury(tier).formatted(Formatting.AQUA));
    }
}
