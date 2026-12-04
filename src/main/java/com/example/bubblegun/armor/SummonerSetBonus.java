package com.example.bubblegun.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummoning;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Set bonuses of summoner armour, and keeping minions within the player's slots.
 *
 * <p>Twice a second every player's armour is checked: wearing all four pieces of one set adds that set's bonus
 * as temporary attribute modifiers, and taking a piece off removes it again. Whenever a player's minion slots
 * drop (armour taken off), their oldest minions pop until they fit again.
 */
public final class SummonerSetBonus {

    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final Identifier SET_SLOTS_ID = Identifier.of(BubbleGunMod.MOD_ID, "set_bonus.minion_slots");
    private static final Identifier SET_DAMAGE_ID = Identifier.of(BubbleGunMod.MOD_ID, "set_bonus.summon_damage");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    /** Minion slots each player had at the last check. */
    private static final Map<UUID, Integer> LAST_SLOTS = new HashMap<>();

    private SummonerSetBonus() {
    }

    /** Starts the checks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(SummonerSetBonus::onServerTick);
    }

    /** Tooltip line describing the set bonus of a tier. */
    public static MutableText describe(SummonerArmorTier tier) {
        int percent = (int) Math.round(tier.setSummonDamage() * 100);
        return percent > 0
                ? Text.translatable("tooltip.bubblegun.set_bonus_slots_damage", tier.setMinionSlots(), percent)
                : Text.translatable("tooltip.bubblegun.set_bonus_slots", tier.setMinionSlots());
    }

    /** The set worn in full by the player, or {@code null}. */
    @Nullable
    public static SummonerArmorTier fullSet(PlayerEntity player) {
        SummonerArmorTier tier = null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!(stack.getItem() instanceof SummonerArmorItem piece)) {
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
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
        LAST_SLOTS.keySet().removeIf(id -> server.getPlayerManager().getPlayer(id) == null);
        for (ServerPlayerEntity player : players) {
            updateBonus(player);
            fitMinionsInSlots(player);
        }
    }

    private static void updateBonus(ServerPlayerEntity player) {
        SummonerArmorTier worn = fullSet(player);
        TemporaryModifiers.set(player, ModAttributes.MINION_SLOTS, SET_SLOTS_ID,
                worn == null ? 0.0 : worn.setMinionSlots(), EntityAttributeModifier.Operation.ADD_VALUE);
        TemporaryModifiers.set(player, ModAttributes.SUMMON_DAMAGE, SET_DAMAGE_ID,
                worn == null ? 0.0 : worn.setSummonDamage(), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void fitMinionsInSlots(ServerPlayerEntity player) {
        int slots = MinionSummoning.slots(player);
        Integer last = LAST_SLOTS.put(player.getUuid(), slots);
        if (last == null || slots >= last) {
            return;
        }
        List<MinionEntity> minions = MinionSummoning.minionsOf(player.getServerWorld(), player);
        for (int i = 0; i < minions.size() - Math.max(0, slots); i++) {
            minions.get(i).pop();
        }
    }
}
