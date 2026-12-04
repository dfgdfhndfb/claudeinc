package com.example.bubblegun.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.mop.MopFury;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Set bonus of warrior armour, "Foam Fury": twice a second every player's armour is checked, and wearing all
 * four pieces of one set adds that set's melee damage and attack speed as temporary attribute modifiers;
 * taking a piece off removes them again. Holding the Bubble Mop Spear, warrior armour also makes the player jump
 * higher and fall softer ({@link MopFury}).
 */
public final class WarriorSetBonus {

    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final Identifier SET_DAMAGE_ID = Identifier.of(BubbleGunMod.MOD_ID, "set_bonus.attack_damage");
    private static final Identifier SET_SPEED_ID = Identifier.of(BubbleGunMod.MOD_ID, "set_bonus.attack_speed");
    private static final Identifier MOP_JUMP_ID = Identifier.of(BubbleGunMod.MOD_ID, "mop_fury.jump_strength");
    private static final Identifier MOP_SAFE_FALL_ID = Identifier.of(BubbleGunMod.MOD_ID, "mop_fury.safe_fall");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    private WarriorSetBonus() {
    }

    /** Starts the checks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(WarriorSetBonus::onServerTick);
    }

    /** Tooltip line describing how a whole set of a tier empowers the mop. */
    public static MutableText describeMopFury(WarriorArmorTier tier) {
        float fury = Math.min(MopFury.MAX, tier.mopFury() * MopFury.FULL_SET_SYNERGY);
        return Text.translatable("tooltip.bubblegun.warrior_mop_fury",
                Math.round(fury * MopFury.DAMAGE_PER_FURY * 100.0f),
                Math.round(fury * MopFury.SLAM_DAMAGE_PER_FURY * 100.0f));
    }

    /** Tooltip line describing the set bonus of a tier. */
    public static MutableText describe(WarriorArmorTier tier) {
        int damage = (int) Math.round(tier.setAttackDamage() * 100);
        int speed = (int) Math.round(tier.setAttackSpeed() * 100);
        return speed > 0
                ? Text.translatable("tooltip.bubblegun.warrior_bonus_damage_speed", damage, speed)
                : Text.translatable("tooltip.bubblegun.warrior_bonus_damage", damage);
    }

    /** The warrior set worn in full by the player, or {@code null}. */
    @Nullable
    public static WarriorArmorTier fullSet(PlayerEntity player) {
        WarriorArmorTier tier = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!(stack.getItem() instanceof WarriorArmorItem piece)) {
                return null;
            }
            if (tier == null) {
                tier = piece.getTier();
            } else if (tier != piece.getTier()) {
                return null;
            }
        }
        return tier;
    }

    private static void onServerTick(MinecraftServer server) {
        if (server.getTicks() % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            WarriorArmorTier worn = fullSet(player);
            TemporaryModifiers.set(player, EntityAttributes.GENERIC_ATTACK_DAMAGE, SET_DAMAGE_ID,
                    worn == null ? 0.0 : worn.setAttackDamage(),
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            TemporaryModifiers.set(player, EntityAttributes.GENERIC_ATTACK_SPEED, SET_SPEED_ID,
                    worn == null ? 0.0 : worn.setAttackSpeed(),
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            // Foam Fury of the mop: holding it in warrior armour, the player jumps higher and falls softer.
            float fury = player.getMainHandStack().isOf(ModItems.BUBBLE_MOP) ? MopFury.of(player) : 0.0f;
            TemporaryModifiers.set(player, EntityAttributes.GENERIC_JUMP_STRENGTH, MOP_JUMP_ID,
                    MopFury.JUMP_PER_FURY * fury, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            TemporaryModifiers.set(player, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, MOP_SAFE_FALL_ID,
                    MopFury.SAFE_FALL_PER_FURY * fury, EntityAttributeModifier.Operation.ADD_VALUE);
        }
    }
}
