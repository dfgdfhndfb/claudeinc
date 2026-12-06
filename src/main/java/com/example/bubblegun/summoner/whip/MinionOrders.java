package com.example.bubblegun.summoner.whip;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What a summoner's weapons tell their minions to do: the commands of the whips and artefacts, on top of the
 * minions' own behaviour (see {@code CombatMinionEntity}).
 *
 * <ul>
 *   <li><b>Focus</b>: a priority target every minion goes for (and hits a little harder) while it lives.</li>
 *   <li><b>Synchronized strike</b>: every minion's next attack is ready at once.</li>
 *   <li><b>Mode</b>: guard the owner (fight only what comes near), come back (stop fighting and gather), or hold
 *       a formation round the owner; each for a while.</li>
 *   <li><b>Buffs</b>: more damage, faster attacks, faster movement, critical hits; each for a while. A buff
 *       does not add up with itself: a new one keeps the stronger amount and the later end, and every buff has
 *       a ceiling ({@link #MAX_DAMAGE}, ...), so no stack of them grows without bound.</li>
 * </ul>
 *
 * <p>Orders belong to one player and are forgotten when they leave; every change is sent to the players near them
 * ({@link OrdersPayload}), whose clients show it (strings to the minions, auras, the formation).
 */
public final class MinionOrders {

    /** Extra damage share minions deal to their focus. */
    public static final float FOCUS_DAMAGE_BONUS = 0.1f;
    /** Ceilings of the buffs, as extra shares (damage, attack speed, speed) or a chance (critical hits). */
    public static final float MAX_DAMAGE = 1.0f;
    public static final float MAX_ATTACK_SPEED = 1.0f;
    public static final float MAX_SPEED = 0.6f;
    public static final float MAX_CRIT = 0.5f;
    /** Players this close to a commander see their orders. */
    private static final double VIEW_DISTANCE = 48.0;

    /** How the minions behave besides fighting their own targets. */
    public enum Mode {
        /** Their own way. */
        FREE,
        /** Close by the owner, fighting only what comes near or hurts them. */
        GUARD,
        /** Back to the owner, not fighting. */
        RETURN,
        /** In a ring round the owner, striking out from it. */
        FORMATION
    }

    /** What a buff improves. */
    public enum Buff {
        DAMAGE(MAX_DAMAGE),
        ATTACK_SPEED(MAX_ATTACK_SPEED),
        SPEED(MAX_SPEED),
        CRIT(MAX_CRIT);

        private final float ceiling;

        Buff(float ceiling) {
            this.ceiling = ceiling;
        }

        /** The most it can be. */
        public float ceiling() {
            return ceiling;
        }
    }

    /** One buff: how much, until when (world time). */
    private record Active(float amount, long until) {
    }

    /** One player's orders. */
    private static final class Orders {
        @Nullable
        UUID focus;
        long focusUntil;
        Mode mode = Mode.FREE;
        long modeUntil;
        long syncStrike = Long.MIN_VALUE;
        final Map<Buff, Active> buffs = new EnumMap<>(Buff.class);
    }

    private static final Map<UUID, Orders> ORDERS = new HashMap<>();

    private MinionOrders() {
    }

    /** Registers the network message and forgets players who leave. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(OrdersPayload.ID, OrdersPayload.CODEC);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ORDERS.remove(handler.player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ORDERS.clear());
    }

    /** Sets every minion of {@code owner} on {@code target} for {@code ticks}. */
    public static void focus(PlayerEntity owner, LivingEntity target, int ticks) {
        Orders orders = orders(owner);
        orders.focus = target.getUuid();
        orders.focusUntil = owner.getWorld().getTime() + ticks;
        send(owner, orders);
    }

    /** Makes every minion's next attack ready now. */
    public static void syncStrike(PlayerEntity owner) {
        Orders orders = orders(owner);
        orders.syncStrike = owner.getWorld().getTime();
        send(owner, orders);
    }

    /** Puts the minions in {@code mode} for {@code ticks} ({@link Mode#FREE} ends any mode at once). */
    public static void mode(PlayerEntity owner, Mode mode, int ticks) {
        Orders orders = orders(owner);
        orders.mode = mode;
        orders.modeUntil = owner.getWorld().getTime() + Math.max(0, ticks);
        send(owner, orders);
    }

    /**
     * Buffs the minions by {@code amount} for {@code ticks}: the stronger of this and the buff already there, the
     * later of the two ends, never above the buff's ceiling.
     */
    public static void buff(PlayerEntity owner, Buff buff, float amount, int ticks) {
        Orders orders = orders(owner);
        long now = owner.getWorld().getTime();
        Active old = orders.buffs.get(buff);
        float kept = old != null && old.until > now ? old.amount : 0.0f;
        long until = Math.max(now + ticks, old != null ? old.until : now);
        orders.buffs.put(buff, new Active(Math.min(buff.ceiling(), Math.max(kept, amount)), until));
        send(owner, orders);
    }

    /** The current amount of a buff (0 when none). */
    public static float buff(PlayerEntity owner, Buff buff) {
        Orders orders = ORDERS.get(owner.getUuid());
        if (orders == null) {
            return 0.0f;
        }
        Active active = orders.buffs.get(buff);
        return active != null && active.until > owner.getWorld().getTime() ? active.amount : 0.0f;
    }

    /** Damage multiplier of the owner's minions from buffs. */
    public static float damageMultiplier(PlayerEntity owner) {
        return 1.0f + buff(owner, Buff.DAMAGE);
    }

    /** Chance of a critical minion hit from buffs. */
    public static float critChance(PlayerEntity owner) {
        return buff(owner, Buff.CRIT);
    }

    /** Attack speed multiplier of the owner's minions from buffs. */
    public static double attackSpeedMultiplier(PlayerEntity owner) {
        return 1.0 + buff(owner, Buff.ATTACK_SPEED);
    }

    /** Movement speed multiplier of the owner's minions from buffs. */
    public static double speedMultiplier(PlayerEntity owner) {
        return 1.0 + buff(owner, Buff.SPEED);
    }

    /** The minions' mode now. */
    public static Mode mode(PlayerEntity owner) {
        Orders orders = ORDERS.get(owner.getUuid());
        if (orders == null || orders.mode != Mode.FREE && orders.modeUntil <= owner.getWorld().getTime()) {
            return Mode.FREE;
        }
        return orders.mode;
    }

    /** The focused target if it is still alive and in the owner's world, else {@code null}. */
    @Nullable
    public static LivingEntity focus(PlayerEntity owner) {
        Orders orders = ORDERS.get(owner.getUuid());
        if (orders == null || orders.focus == null || orders.focusUntil <= owner.getWorld().getTime()
                || !(owner.getWorld() instanceof ServerWorld world)) {
            return null;
        }
        Entity entity = world.getEntity(orders.focus);
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    /** Whether {@code target} is the owner's focus. */
    public static boolean isFocus(PlayerEntity owner, LivingEntity target) {
        Orders orders = ORDERS.get(owner.getUuid());
        return orders != null && target.getUuid().equals(orders.focus)
                && orders.focusUntil > owner.getWorld().getTime();
    }

    /** World time of the owner's last synchronized strike ({@link Long#MIN_VALUE} if none). */
    public static long syncStrikeTime(PlayerEntity owner) {
        Orders orders = ORDERS.get(owner.getUuid());
        return orders == null ? Long.MIN_VALUE : orders.syncStrike;
    }

    private static Orders orders(PlayerEntity owner) {
        return ORDERS.computeIfAbsent(owner.getUuid(), id -> new Orders());
    }

    /** Tells the players near the owner (and the owner) what the orders are now. */
    private static void send(PlayerEntity owner, Orders orders) {
        if (!(owner.getWorld() instanceof ServerWorld world)) {
            return;
        }
        long now = world.getTime();
        LivingEntity focus = focus(owner);
        int buffs = 0;
        int longest = 0;
        for (Map.Entry<Buff, Active> entry : orders.buffs.entrySet()) {
            if (entry.getValue().until > now) {
                buffs |= 1 << entry.getKey().ordinal();
                longest = (int) Math.max(longest, entry.getValue().until - now);
            }
        }
        Mode mode = mode(owner);
        int modeTicks = mode == Mode.FREE ? 0 : (int) Math.max(0, orders.modeUntil - now);
        int focusTicks = focus == null ? 0 : (int) Math.max(0, orders.focusUntil - now);
        OrdersPayload payload = new OrdersPayload(owner.getId(), mode, modeTicks, focus == null ? -1 : focus.getId(),
                focusTicks, buffs, longest);
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, owner.getPos(), VIEW_DISTANCE)) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }
}
