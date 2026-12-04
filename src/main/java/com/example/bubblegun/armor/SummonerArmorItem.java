package com.example.bubblegun.armor;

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

/**
 * A piece of summoner armour: normal armour plus summon damage, and minion slots on the chestplate.
 * The tooltip also names the set and its bonus for wearing all four pieces (see {@link SummonerSetBonus}).
 */
public class SummonerArmorItem extends ArmorItem implements DecoratedArmor {

    private final SummonerArmorTier tier;
    private final AttributeModifiersComponent modifiers;

    public SummonerArmorItem(RegistryEntry<ArmorMaterial> material, SummonerArmorTier tier, Type type,
                             Settings settings) {
        super(material, type, settings);
        this.tier = tier;
        this.modifiers = buildModifiers(super.getAttributeModifiers(), tier, type);
    }

    public SummonerArmorTier getTier() {
        return tier;
    }

    @Override
    public String decorStyle() {
        return "summoner";
    }

    @Override
    public String decorSetId() {
        return tier.id();
    }

    @Override
    public int decorTier() {
        return tier.ordinal();
    }

    private static AttributeModifiersComponent buildModifiers(AttributeModifiersComponent armor,
                                                              SummonerArmorTier tier, Type type) {
        AttributeModifiersComponent.Builder builder = AttributeModifiersComponent.builder();
        for (AttributeModifiersComponent.Entry entry : armor.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }
        AttributeModifierSlot slot = AttributeModifierSlot.forEquipmentSlot(type.getEquipmentSlot());
        String prefix = "armor." + type.getName() + ".";
        builder.add(ModAttributes.SUMMON_DAMAGE, new EntityAttributeModifier(
                Identifier.of(BubbleGunMod.MOD_ID, prefix + "summon_damage"),
                tier.pieceSummonDamage(), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE), slot);
        if (type == Type.CHESTPLATE && tier.chestMinionSlots() > 0) {
            builder.add(ModAttributes.MINION_SLOTS, new EntityAttributeModifier(
                    Identifier.of(BubbleGunMod.MOD_ID, prefix + "minion_slots"),
                    tier.chestMinionSlots(), EntityAttributeModifier.Operation.ADD_VALUE), slot);
        }
        return builder.build();
    }

    @Override
    public AttributeModifiersComponent getAttributeModifiers() {
        return modifiers;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.summoner_armor").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("tooltip.bubblegun.armor_set", Text.translatable(tier.translationKey()))
                .formatted(Formatting.AQUA));
        tooltip.add(SummonerSetBonus.describe(tier).formatted(Formatting.GRAY));
        if (getType() == Type.HELMET) {
            tooltip.add(Text.translatable("tooltip.bubblegun.bubble_hat").formatted(Formatting.DARK_AQUA));
        }
    }
}
