package com.example.bubblegun.ranger.special;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.RangerCombat;
import com.example.bubblegun.ranger.RangerComponents;
import com.example.bubblegun.ranger.ability.RangerAbility;
import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.SpecialKind;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Runs the cinematic special attacks on the server: starts one when its weapon's special is used, ticks every
 * running one at the end of each server tick and forgets it once it has ended. A player runs one at a time, and the
 * whole server at most {@link #MAX_RUNNING}; everything still running when the server stops is ended.
 */
public final class SpecialAttacks {

    /** The most special attacks running on the whole server at once. */
    public static final int MAX_RUNNING = 32;

    private static final List<ActiveSpecial> RUNNING = new ArrayList<>();
    private static int nextId = 1;

    private SpecialAttacks() {
    }

    /** Hooks the attacks into the server's ticks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
    }

    /**
     * Starts a weapon's cinematic special: spends its round and runs it. Nothing happens if the player already
     * runs one, the server runs too many, or there is no round.
     *
     * @param draw how far the weapon was drawn or charged when the special was used, 0..1
     * @return whether it started
     */
    public static boolean begin(RangerAbility.ShotContext context, SpecialKind kind, float draw) {
        ServerPlayerEntity player = context.player();
        if (running(player) || RUNNING.size() >= MAX_RUNNING) {
            return false;
        }
        RangerCombat.SpecialRound round = RangerCombat.spendSpecialRound(context);
        if (round == null) {
            return false;
        }
        int id = nextId;
        nextId = nextId == Integer.MAX_VALUE ? 1 : nextId + 1;
        long seed = player.getRandom().nextInt(1 << 24);
        float damage = round.base().damage();
        String weapon = context.spec().id();
        ActiveSpecial attack = switch (kind) {
            case PHOENIX_FUGA -> new PhoenixFuga(player, id, damage, weapon, round.base().traits(), seed,
                    PhoenixFuga.variantFor(draw));
            case INFINITY_BUBBLE -> new InfinityBubble(player, id, damage, weapon, round.base().traits(), seed);
            case PURPLE_COLLAPSE -> new PurpleCollapse(player, id, damage, weapon, round.base().traits(), seed);
            case GATE_OF_BUBBLES -> new GateOfBubbles(player, id, damage, weapon, round.base().traits(), seed,
                    gateMode(player.getMainHandStack()), round.ammo());
            case BUBBLE_ARMAGEDDON -> new BubbleArmageddon(player, id, damage, weapon, round.base().traits(),
                    seed);
            case LEVIATHAN_TIDE -> new LeviathanTide(player, id, damage, weapon, round.base().traits(), seed);
        };
        RUNNING.add(attack);
        return true;
    }

    /** Whether a player runs a special attack now. */
    public static boolean running(ServerPlayerEntity player) {
        for (ActiveSpecial attack : RUNNING) {
            if (attack.owner() == player && !attack.ended()) {
                return true;
            }
        }
        return false;
    }

    /** Gate of Bubbles' mode kept on a weapon. */
    public static GateMode gateMode(ItemStack stack) {
        Integer mode = stack.get(RangerComponents.SPECIAL_MODE);
        return GateMode.byIndex(mode == null ? 0 : mode);
    }

    /** Switches Gate of Bubbles to its next mode and tells the player which. */
    public static void cycleGateMode(ServerPlayerEntity player, ItemStack stack) {
        GateMode next = gateMode(stack).next();
        stack.set(RangerComponents.SPECIAL_MODE, next.ordinal());
        player.sendMessage(Text.translatable("ranger.bubblegun.gate_mode",
                Text.translatable("ranger.bubblegun.gate_mode." + next.name().toLowerCase(Locale.ROOT))),
                true);
    }

    /** How many attacks run now (for statistics). */
    public static int count() {
        return RUNNING.size();
    }

    private static void tick() {
        for (int index = RUNNING.size() - 1; index >= 0; index--) {
            ActiveSpecial attack = RUNNING.get(index);
            boolean done;
            try {
                done = attack.tick();
            } catch (RuntimeException exception) {
                // A broken attack must not take the server down with it: end it and say why.
                BubbleGunMod.LOGGER.error("Bubble Gun: a special attack failed and was ended", exception);
                attack.end();
                done = true;
            }
            if (done) {
                RUNNING.remove(index);
            }
        }
    }

    private static void clear() {
        for (ActiveSpecial attack : RUNNING) {
            attack.end();
        }
        RUNNING.clear();
    }
}
