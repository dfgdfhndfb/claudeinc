package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summoner.MinionProjectileEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The marks summoner weapons leave on creatures, and what they do to minion hits (Terraria's whip tags, done the
 * Bubble Mod way; see {@link MarkType}).
 *
 * <p>A creature wears at most {@value #MAX_MARKS} marks (a new kind pushes out the one nearest to running out);
 * each belongs to the player who struck it and helps only that player's minions. A strike refreshes a mark and
 * adds stacks up to its limit; a mark not refreshed runs out. Every change is sent to the players who see the
 * creature ({@link MarkPayload}), whose clients draw the marks over it.
 *
 * <p>Minion hits go through {@link #minionDamage} (called for every hit a minion or its shot lands, from the
 * damage mixin): the owner's marks on the target add their bonuses, and the owner's orders
 * ({@link MinionOrders}) their buffs; a mark's own on-hit effect ({@link #onMinionHit}) runs after a hit lands.
 */
public final class MinionMarks {

    /** The most marks one creature wears at once. */
    public static final int MAX_MARKS = 3;
    /** Damage multiplier of a critical minion hit. */
    public static final float CRIT_MULTIPLIER = 1.5f;
    private static final int CLEANUP_INTERVAL_TICKS = 10;

    /** What a mark does on a minion hit beyond its bonus damage (poison, fire, slowness...). */
    @FunctionalInterface
    public interface HitEffect {
        /** Called after a minion of {@code owner} hurt {@code target}, which wears {@code mark}. */
        void apply(ServerWorld world, PlayerEntity owner, LivingEntity target, Mark mark);
    }

    /** A mark's extra damage share for minions under a condition (a poisoned or burning target...). */
    @FunctionalInterface
    public interface DamageBonus {
        /** The extra damage share a minion of the mark's owner deals {@code target} now (0 for none). */
        float extra(LivingEntity target, Mark mark);
    }

    /** One mark on a creature. */
    public static final class Mark {
        private final MarkType type;
        private final UUID owner;
        private int stacks;
        private long expiresAt;

        private Mark(MarkType type, UUID owner) {
            this.type = type;
            this.owner = owner;
        }

        /** What mark it is. */
        public MarkType type() {
            return type;
        }

        /** Whose it is. */
        public UUID owner() {
            return owner;
        }

        /** How many stacks it has, 1..{@link MarkType#maxStacks}. */
        public int stacks() {
            return stacks;
        }

        /** World time it runs out at. */
        public long expiresAt() {
            return expiresAt;
        }
    }

    /** The marks of one creature, and where it is. */
    private static final class Marked {
        final ServerWorld world;
        final int entityId;
        final List<Mark> marks = new ArrayList<>(MAX_MARKS);

        Marked(ServerWorld world, int entityId) {
            this.world = world;
            this.entityId = entityId;
        }
    }

    private static final Map<UUID, Marked> MARKED = new HashMap<>();
    private static final Map<MarkType, HitEffect> EFFECTS = new EnumMap<>(MarkType.class);
    private static final Map<MarkType, DamageBonus> BONUSES = new EnumMap<>(MarkType.class);

    private MinionMarks() {
    }

    /** Registers the network message and the per-tick clean-up. Call once from the common entrypoint. */
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(MarkPayload.ID, MarkPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(MinionMarks::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MARKED.clear());
    }

    /** Gives a mark its on-hit effect (one per mark; the last registered wins). */
    public static void onHit(MarkType type, HitEffect effect) {
        EFFECTS.put(type, effect);
    }

    /** Sets a mark's conditional damage bonus for minions (one per mark type; a later one replaces it). */
    public static void bonus(MarkType type, DamageBonus bonus) {
        BONUSES.put(type, bonus);
    }

    /**
     * Marks {@code target} for {@code owner}'s minions, or refreshes the mark, adding {@code stacks} up to its
     * limit.
     *
     * @return the mark as it is now
     */
    public static Mark apply(ServerWorld world, PlayerEntity owner, LivingEntity target, MarkType type, int stacks) {
        Marked marked = MARKED.computeIfAbsent(target.getUuid(), id -> new Marked(world, target.getId()));
        Mark mark = find(marked, type, owner.getUuid());
        if (mark == null) {
            if (marked.marks.size() >= MAX_MARKS) {
                marked.marks.stream().min((a, b) -> Long.compare(a.expiresAt, b.expiresAt))
                        .ifPresent(marked.marks::remove);
            }
            mark = new Mark(type, owner.getUuid());
            marked.marks.add(mark);
        }
        mark.stacks = Math.max(1, Math.min(type.maxStacks(), mark.stacks + Math.max(1, stacks)));
        mark.expiresAt = world.getTime() + type.durationTicks();
        send(marked, target);
        return mark;
    }

    /** {@code owner}'s mark of {@code type} on {@code target}, or {@code null}. */
    @Nullable
    public static Mark get(LivingEntity target, MarkType type, PlayerEntity owner) {
        Marked marked = MARKED.get(target.getUuid());
        return marked == null ? null : find(marked, type, owner.getUuid());
    }

    /** Every mark of {@code owner} on {@code target}. */
    public static List<Mark> of(LivingEntity target, PlayerEntity owner) {
        Marked marked = MARKED.get(target.getUuid());
        if (marked == null) {
            return List.of();
        }
        List<Mark> mine = new ArrayList<>(marked.marks.size());
        for (Mark mark : marked.marks) {
            if (mark.owner.equals(owner.getUuid())) {
                mine.add(mark);
            }
        }
        return mine;
    }

    /** Whether {@code target} wears any mark of {@code owner}. */
    public static boolean isMarkedBy(LivingEntity target, PlayerEntity owner) {
        return !of(target, owner).isEmpty();
    }

    /** Takes a mark off (spent by an ability). */
    public static void remove(LivingEntity target, MarkType type, PlayerEntity owner) {
        Marked marked = MARKED.get(target.getUuid());
        if (marked != null && marked.marks.removeIf(mark -> mark.type == type
                && mark.owner.equals(owner.getUuid()))) {
            send(marked, target);
        }
    }

    /** How much faster {@code owner}'s minions attack {@code target}: 1 plus every mark's bonus. */
    public static double attackSpeedFactor(PlayerEntity owner, @Nullable LivingEntity target) {
        if (target == null) {
            return 1.0;
        }
        double factor = 1.0;
        for (Mark mark : of(target, owner)) {
            factor += mark.type.attackSpeedBonus() * mark.stacks;
        }
        return factor;
    }

    /**
     * The damage of a hit about to land, with the marks and orders of the minion's owner applied. Hits that are
     * not from a minion (or its shot) are left as they are.
     */
    public static float minionDamage(LivingEntity target, DamageSource source, float amount) {
        PlayerEntity owner = minionOwner(source);
        if (owner == null || !(target.getWorld() instanceof ServerWorld)) {
            return amount;
        }
        float flat = 0.0f;
        float multiplier = MinionOrders.damageMultiplier(owner);
        float critChance = MinionOrders.critChance(owner);
        for (Mark mark : of(target, owner)) {
            flat += mark.type.flatBonus() * mark.stacks;
            multiplier += mark.type.damageBonus() * mark.stacks;
            DamageBonus bonus = BONUSES.get(mark.type);
            if (bonus != null) {
                multiplier += Math.max(0.0f, bonus.extra(target, mark));
            }
            critChance += mark.type.critChance();
        }
        if (MinionOrders.isFocus(owner, target)) {
            multiplier += MinionOrders.FOCUS_DAMAGE_BONUS;
        }
        float damage = (amount + flat) * multiplier;
        if (critChance > 0.0f && target.getRandom().nextFloat() < Math.min(MinionOrders.MAX_CRIT, critChance)) {
            damage *= CRIT_MULTIPLIER;
        }
        return damage;
    }

    /** Runs the on-hit effects of the owner's marks after a minion's hit landed. */
    public static void onMinionHit(LivingEntity target, DamageSource source) {
        PlayerEntity owner = minionOwner(source);
        if (owner == null || !(target.getWorld() instanceof ServerWorld world)) {
            return;
        }
        for (Mark mark : of(target, owner)) {
            HitEffect effect = EFFECTS.get(mark.type);
            if (effect != null) {
                effect.apply(world, owner, target, mark);
            }
        }
    }

    /** The player whose minion dealt this damage (by hand or by shot), or {@code null}. */
    @Nullable
    public static PlayerEntity minionOwner(DamageSource source) {
        Entity direct = source.getSource();
        boolean fromMinion = direct instanceof MinionEntity
                || direct instanceof MinionProjectileEntity shot && shot.getOwner() instanceof MinionEntity;
        return fromMinion && source.getAttacker() instanceof PlayerEntity player ? player : null;
    }

    @Nullable
    private static Mark find(Marked marked, MarkType type, UUID owner) {
        for (Mark mark : marked.marks) {
            if (mark.type == type && mark.owner.equals(owner)) {
                return mark;
            }
        }
        return null;
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % CLEANUP_INTERVAL_TICKS != 0) {
            return;
        }
        Iterator<Map.Entry<UUID, Marked>> entries = MARKED.entrySet().iterator();
        while (entries.hasNext()) {
            Marked marked = entries.next().getValue();
            Entity entity = marked.world.getEntityById(marked.entityId);
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
                entries.remove();
                continue;
            }
            long now = marked.world.getTime();
            if (marked.marks.removeIf(mark -> mark.expiresAt <= now)) {
                send(marked, living);
            }
            if (marked.marks.isEmpty()) {
                entries.remove();
            }
        }
    }

    /** Sends a creature's marks to everyone who sees it. */
    private static void send(Marked marked, LivingEntity target) {
        long now = marked.world.getTime();
        List<MarkPayload.Entry> entries = new ArrayList<>(marked.marks.size());
        for (Mark mark : marked.marks) {
            entries.add(new MarkPayload.Entry(mark.type, (int) Math.max(0, mark.expiresAt - now), mark.stacks));
        }
        MarkPayload payload = new MarkPayload(target.getId(), entries);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(target)) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }
}
