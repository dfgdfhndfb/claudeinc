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
 * Summoning rules shared by all summoner weapons: every minion takes its slot cost out of the owner's minion
 * slots, and when they are full the oldest minions pop to make room for the new one. A minion costing more slots
 * than the owner has is not summoned at all, so minions can never pile up. Temporary minions (called up by a
 * weapon's ability for a while) take no slot and are never popped to make room.
 */
public final class MinionSummoning {

    /** The most temporary minions (spirits, a court) a player can have at once. */
    public static final int MAX_TEMPORARY = 8;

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

    /** Minion slots the player's minions take up (temporary minions take none). */
    public static int usedSlots(ServerWorld world, PlayerEntity player) {
        return minionsOf(world, player).stream().filter(minion -> !minion.isTemporary())
                .mapToInt(MinionEntity::slotCost).sum();
    }

    /**
     * Spawns {@code minion} for {@code player}, popping their oldest minions until its slot cost fits.
     * The client shows the new minion count in its HUD.
     *
     * @return {@code false} if the minion costs more slots than the player has (nothing is spawned then)
     */
    public static boolean summon(ServerWorld world, PlayerEntity player, MinionEntity minion) {
        int slots = slots(player);
        int cost = minion.slotCost();
        if (slots <= 0) {
            player.sendMessage(Text.translatable("message.bubblegun.no_minion_slots"), true);
            return false;
        }
        if (cost > slots) {
            player.sendMessage(Text.translatable("message.bubblegun.not_enough_minion_slots", cost, slots), true);
            return false;
        }
        List<MinionEntity> minions = minionsOf(world, player);
        minions.removeIf(MinionEntity::isTemporary);
        int used = minions.stream().mapToInt(MinionEntity::slotCost).sum();
        for (int i = 0; i < minions.size() && used + cost > slots; i++) {
            MinionEntity oldest = minions.get(i);
            if (oldest.slotCost() > 0) {
                used -= oldest.slotCost();
                oldest.pop();
            }
        }
        minion.setOwner(player);
        minion.onSummoned(player);
        world.spawnEntity(minion);
        return true;
    }

    /**
     * Spawns a follower minion that takes no slot of its own (such as the bees that come with the hive's leader
     * bee); it lives only as long as the minion it follows.
     *
     * @throws IllegalArgumentException if the minion does take slots
     */
    public static void summonFollower(ServerWorld world, PlayerEntity player, MinionEntity follower) {
        if (follower.slotCost() != 0) {
            throw new IllegalArgumentException("a follower must not take minion slots, got " + follower.slotCost());
        }
        follower.setOwner(player);
        follower.onSummoned(player);
        world.spawnEntity(follower);
    }

    /**
     * Spawns a temporary minion for {@code player}: it takes no slot, fights like any other and pops after
     * {@code ticks}. A player keeps at most {@value #MAX_TEMPORARY} of them; past that the one closest to popping
     * pops now.
     */
    public static void summonTemporary(ServerWorld world, PlayerEntity player, MinionEntity minion, int ticks) {
        minion.makeTemporary(ticks);
        List<MinionEntity> temporary = minionsOf(world, player).stream().filter(MinionEntity::isTemporary)
                .sorted(Comparator.comparingInt(MinionEntity::lifeTicksLeft)).toList();
        for (int index = 0; index <= temporary.size() - MAX_TEMPORARY; index++) {
            temporary.get(index).pop();
        }
        minion.setOwner(player);
        minion.onSummoned(player);
        world.spawnEntity(minion);
    }

    /**
     * Calls all of the player's minions back: they pop with a little flourish.
     *
     * @return how many minions were recalled
     */
    public static int recallAll(ServerWorld world, PlayerEntity player) {
        List<MinionEntity> minions = minionsOf(world, player);
        minions.forEach(MinionEntity::pop);
        return minions.size();
    }
}
