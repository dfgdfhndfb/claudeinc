package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.warrior.weapon.TidalBreaker;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Reading and changing the Ocean Pressure kept in a Tidal Breaker ({@link TideComponents#OCEAN_PRESSURE}), on the
 * server. Gaining and spending write the component (so clients see it); draining does not (it follows the time).
 */
public final class TidePressure {

    private TidePressure() {
    }

    /** The pressure in a stack (none if it is not a Tidal Breaker or has none). */
    public static OceanPressure of(ItemStack stack) {
        if (!TidalBreaker.is(stack)) {
            return OceanPressure.NONE;
        }
        OceanPressure pressure = stack.get(TideComponents.OCEAN_PRESSURE);
        return pressure == null ? OceanPressure.NONE : pressure;
    }

    /** The stacks in the Tidal Breaker the player holds in the main hand now, 0 without one. */
    public static int held(PlayerEntity player) {
        return of(player.getMainHandStack()).at(player.getWorld().getTime());
    }

    /** Adds stacks to the Tidal Breaker in the player's main hand; returns the new count (0 without one). */
    public static int gain(PlayerEntity player, int amount) {
        ItemStack stack = player.getMainHandStack();
        if (!TidalBreaker.is(stack) || amount <= 0) {
            return held(player);
        }
        long now = player.getWorld().getTime();
        OceanPressure next = of(stack).gain(now, amount);
        stack.set(TideComponents.OCEAN_PRESSURE, next);
        return next.at(now);
    }

    /**
     * Spends stacks of a Tidal Breaker.
     *
     * @return how many were spent (fewer if it had fewer)
     */
    public static int spend(PlayerEntity player, ItemStack stack, int amount) {
        if (!TidalBreaker.is(stack) || amount <= 0) {
            return 0;
        }
        long now = player.getWorld().getTime();
        OceanPressure pressure = of(stack);
        int had = pressure.at(now);
        int spent = Math.min(had, amount);
        if (spent > 0) {
            set(stack, pressure.spend(now, spent), now);
        }
        return spent;
    }

    /** Puts stacks back into a Tidal Breaker (an ability called off before it struck). */
    public static void refund(PlayerEntity player, ItemStack stack, int amount) {
        if (TidalBreaker.is(stack) && amount > 0) {
            long now = player.getWorld().getTime();
            stack.set(TideComponents.OCEAN_PRESSURE, of(stack).gain(now, amount));
        }
    }

    /**
     * The player's Tidal Breaker with the most pressure now, held or anywhere in the inventory (the Ocean God
     * synergy works with the hammer on the back), or null if none has any.
     */
    @Nullable
    public static ItemStack strongest(PlayerEntity player) {
        long now = player.getWorld().getTime();
        ItemStack best = null;
        int bestStacks = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            int stacks = of(stack).at(now);
            if (stacks > bestStacks) {
                best = stack;
                bestStacks = stacks;
            }
        }
        return best;
    }

    /** Drops the component once nothing is left, so an idle hammer stacks with others again. */
    public static void tidy(ItemStack stack, long now) {
        OceanPressure pressure = stack.get(TideComponents.OCEAN_PRESSURE);
        if (pressure != null && pressure.empty(now)) {
            stack.remove(TideComponents.OCEAN_PRESSURE);
        }
    }

    private static void set(ItemStack stack, OceanPressure pressure, long now) {
        if (pressure.empty(now)) {
            stack.remove(TideComponents.OCEAN_PRESSURE);
        } else {
            stack.set(TideComponents.OCEAN_PRESSURE, pressure);
        }
    }
}
