package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * A warrior weapon. Its attacks do not go through vanilla attacking: the client sends the player's moves and
 * {@link WarriorCombat} lands them. The attack damage and speed modifiers are there for the tooltip and for
 * enchantment and attribute bonuses; the reach modifier also lets the player aim further.
 */
public class WarriorWeaponItem extends Item {

    private final WarriorWeaponSpec spec;
    private final WeaponBehavior behavior;
    private final WeaponSounds sounds;

    private final int enchantability;

    /**
     * @param enchantability how well it takes enchantments (iron sword: 14, gold: 22, netherite: 15)
     */
    public WarriorWeaponItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds, Rarity rarity,
                             int enchantability) {
        this(spec, behavior, sounds, settings(spec, rarity), enchantability);
    }

    /**
     * A weapon with settings of its own (start them from {@link #settings}).
     *
     * @param enchantability how well it takes enchantments
     */
    protected WarriorWeaponItem(WarriorWeaponSpec spec, WeaponBehavior behavior, WeaponSounds sounds,
                                Settings settings, int enchantability) {
        super(settings);
        this.spec = spec;
        this.behavior = behavior;
        this.sounds = sounds;
        this.enchantability = enchantability;
    }

    @Override
    public int getEnchantability() {
        return enchantability;
    }

    /** The settings every warrior-framework weapon starts from: durability, rarity and its attribute modifiers. */
    protected static Settings settings(WarriorWeaponSpec spec, Rarity rarity) {
        return new Settings().maxDamage(spec.durability()).rarity(rarity)
                .component(DataComponentTypes.ATTRIBUTE_MODIFIERS, modifiers(spec));
    }

    private static AttributeModifiersComponent modifiers(WarriorWeaponSpec spec) {
        Identifier reach = Identifier.of(BubbleGunMod.MOD_ID, "warrior_reach");
        AttributeModifiersComponent.Builder builder = AttributeModifiersComponent.builder();
        if (!spec.summoner()) {
            // A whip's damage comes from summon damage (see WarriorCombat), not from the attack damage attribute.
            builder.add(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(
                    BASE_ATTACK_DAMAGE_MODIFIER_ID, spec.damage() - 1.0, EntityAttributeModifier.Operation.ADD_VALUE),
                    AttributeModifierSlot.MAINHAND);
        }
        return builder
                .add(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(BASE_ATTACK_SPEED_MODIFIER_ID,
                        spec.attackSpeed() - 4.0, EntityAttributeModifier.Operation.ADD_VALUE),
                        AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.PLAYER_ENTITY_INTERACTION_RANGE, new EntityAttributeModifier(reach,
                        spec.reach(), EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .build();
    }

    /** The weapon's numbers. */
    public WarriorWeaponSpec spec() {
        return spec;
    }

    /** What the weapon's moves do. */
    public WeaponBehavior behavior() {
        return behavior;
    }

    /** The weapon's sounds. */
    public WeaponSounds sounds() {
        return sounds;
    }

    /** The warrior weapon in the player's main hand, or {@code null}. */
    public static WarriorWeaponItem held(PlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof WarriorWeaponItem weapon ? weapon : null;
    }

    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return !miner.isCreative();
    }

    @Override
    public Text getName(ItemStack stack) {
        Text name = super.getName(stack);
        return spec.legendary() ? name.copy().formatted(Formatting.GOLD) : name;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        String key = getTranslationKey();
        tooltip.add(Text.translatable("tooltip.bubblegun.warrior_stage", spec.stage(),
                Text.translatable("tooltip.bubblegun.warrior_stage." + spec.stage())).formatted(Formatting.GRAY));
        tooltip.add(Text.translatable(key + ".role").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable(key + ".special").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("tooltip.bubblegun.warrior_controls").formatted(Formatting.DARK_GRAY));
    }
}
