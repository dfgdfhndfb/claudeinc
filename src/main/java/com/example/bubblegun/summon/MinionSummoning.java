package com.example.bubblegun.summon;

import com.example.bubblegun.ModAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.TypeFilter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Summoning rules shared by all summoner weapons: every minion takes one slot, and when the slots are full
 * the oldest minion pops to make room for the new one.
 */
public final class MinionSummoning {

    private MinionSummoning() {
    }

    /** How many minion slots the player has, rounded down. */
    public static int slots(PlayerEntity player) {
        return (int) Math.floor(player.getAttributeValue(ModAttributes.MINION_SLOTS));
    }

    /** All minions of the player in this world, oldest first. */
    public static List<MinionEntity> minionsOf(ServerWorld world, PlayerEntity player) {
        List<MinionEntity> minions = new ArrayList<>(world.getEntitiesByType(TypeFilter.instanceOf(MinionEntity.class),
                minion -> minion.isAlive() && minion.isOwnedBy(player)));
        minions.sort(Comparator.comparingLong(MinionEntity::getSummonedAt));
        return minions;
    }

    /**
     * Spawns {@code minion} for {@code player}, popping their oldest minions if the slots are full,
     * and shows the new minion count above the hotbar.
     *
     * @return {@code false} if the player has no minion slots at all (nothing is spawned then)
     */
    public static boolean summon(ServerWorld world, PlayerEntity player, MinionEntity minion) {
        int slots = slots(player);
        if (slots <= 0) {
            player.sendMessage(Text.translatable("message.bubblegun.no_minion_slots"), true);
            return false;
        }
        List<MinionEntity> minions = minionsOf(world, player);
        int toPop = minions.size() + 1 - slots;
        for (int i = 0; i < toPop; i++) {
            minions.get(i).pop();
        }
        minion.setOwner(player);
        world.spawnEntity(minion);
        int count = minions.size() - Math.max(0, toPop) + 1;
        player.sendMessage(Text.translatable("message.bubblegun.minions", count, slots), true);
        return true;
    }
}
