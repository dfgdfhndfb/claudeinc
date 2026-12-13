package com.example.bubblegun.ranger.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.RangerModifiers;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Set bonus of ranger armour: twice a second every player's armour is checked; wearing all four pieces of one set
 * adds that set's attribute bonuses as temporary modifiers (taken off with a piece). The set's other bonuses
 * (stronger frost and venom, damage on marked creatures, elemental damage, shorter special cooldowns, extra
 * bubbles) are read by the combat code through {@link #fullSet(PlayerEntity)}.
 */
public final class RangerSetBonus {

    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    private RangerSetBonus() {
    }

    /** Starts the checks. Called once by {@link RangerArmor#initialize()}. */
    static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(RangerSetBonus::onServerTick);
    }

    /** The ranger set worn in full by the player, or {@code null}. */
    @Nullable
    public static RangerArmorTier fullSet(PlayerEntity player) {
        RangerArmorTier tier = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!(stack.getItem() instanceof RangerArmorItem piece)) {
                return null;
            }
            if (tier == null) {
                tier = piece.tier();
            } else if (tier != piece.tier()) {
                return null;
            }
        }
        return tier;
    }

    private static Identifier modifierId(RangerArmorTier.AttributeBonus bonus) {
        String attribute = bonus.attribute().getKey().map(key -> key.getValue().getPath()).orElse("attribute");
        return Identifier.of(BubbleGunMod.MOD_ID, "ranger_set." + attribute);
    }

    private static void onServerTick(MinecraftServer server) {
        if (server.getTicks() % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            RangerArmorTier worn = fullSet(player);
            for (RangerArmorTier tier : RangerArmorTier.values()) {
                for (RangerArmorTier.AttributeBonus bonus : tier.setBonuses()) {
                    if (worn != tier && worn != null && worn.setBonuses().stream()
                            .anyMatch(other -> other.attribute().equals(bonus.attribute()))) {
                        // The worn set sets this attribute's bonus itself.
                        continue;
                    }
                    double value = worn == tier ? bonus.amount() : 0.0;
                    RangerModifiers.set(player, bonus.attribute(), modifierId(bonus), value,
                            EntityAttributeModifier.Operation.ADD_VALUE);
                }
            }
        }
    }
}
