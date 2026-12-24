package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;

import java.util.EnumMap;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Ranger ammunition in a player's inventory: counting it and spending it. Players in creative mode need none.
 */
public final class RangerAmmo {

    private RangerAmmo() {
    }

    /** Whether the player fires without ammunition (creative mode). */
    public static boolean infinite(PlayerEntity player) {
        return player.getAbilities().creativeMode;
    }

    /** How many rounds of every kind the player carries (kinds they have none of are left out). */
    public static Map<AmmoKind, Integer> counts(PlayerEntity player) {
        Map<AmmoKind, Integer> counts = new EnumMap<>(AmmoKind.class);
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.getItem() instanceof RangerAmmoItem ammo) {
                counts.merge(ammo.kind(), stack.getCount(), RangerAmmo::saturatedSum);
            }
        }
        return counts;
    }

    private static int saturatedSum(int a, int b) {
        long sum = (long) a + b;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    /**
     * Spends one round of {@code kind}, unless the player's ammunition efficiency saves it or they need none.
     *
     * @param efficiency chance 0..0.9 that the round is saved
     * @return whether the shot may go (false: the player has no such round)
     */
    public static boolean spend(PlayerEntity player, AmmoKind kind, float efficiency, RandomGenerator random) {
        if (infinite(player)) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.getItem() instanceof RangerAmmoItem ammo && ammo.kind() == kind && !stack.isEmpty()) {
                if (random.nextFloat() >= efficiency) {
                    stack.decrement(1);
                }
                return true;
            }
        }
        return false;
    }
}
