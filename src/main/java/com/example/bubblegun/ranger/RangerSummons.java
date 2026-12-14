package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.RateBudget;
import net.minecraft.entity.Entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps each player's critters and fields within {@link RangerLimits#MAX_CRITTERS} and
 * {@link RangerLimits#MAX_FIELDS}: a new one past the limit makes the oldest pop. Lists are keyed by player UUID,
 * hold only entities still in the world (gone ones are dropped as they are found), and are emptied when the player
 * leaves, dies or changes world ({@link #discardAll(UUID)}). Server thread only.
 */
public final class RangerSummons {

    /** What kind of thing is counted. */
    public enum Kind {
        CRITTER(RangerLimits.MAX_CRITTERS),
        FIELD(RangerLimits.MAX_FIELDS),
        /** Fields over in a second (bursts, portal flashes): counted apart so they never push out lasting ones. */
        FLEETING_FIELD(RangerLimits.MAX_FLEETING_FIELDS);

        private final int limit;

        Kind(int limit) {
            this.limit = limit;
        }

        /** How many a player may have. */
        public int limit() {
            return limit;
        }
    }

    /** Something that can be told to pop early, with its effect and sound. */
    public interface Poppable {
        /** Pops now (it is over the limit or its owner is gone). */
        void popEarly();
    }

    /** Ticks in which a player may make {@link RangerLimits#MAX_CRITTERS_PER_SECOND} critters. */
    private static final int CRITTER_RATE_TICKS = 20;

    private static final Map<UUID, Deque<Entity>> CRITTERS = new HashMap<>();
    private static final Map<UUID, Deque<Entity>> FIELDS = new HashMap<>();
    private static final Map<UUID, Deque<Entity>> FLEETING_FIELDS = new HashMap<>();
    private static final Map<UUID, RateBudget> CRITTER_RATE = new HashMap<>();

    private RangerSummons() {
    }

    private static Map<UUID, Deque<Entity>> map(Kind kind) {
        return switch (kind) {
            case CRITTER -> CRITTERS;
            case FIELD -> FIELDS;
            case FLEETING_FIELD -> FLEETING_FIELDS;
        };
    }

    /** The kind a field of this length counts as. */
    public static Kind fieldKind(int durationTicks) {
        return durationTicks <= RangerLimits.FLEETING_FIELD_TICKS ? Kind.FLEETING_FIELD : Kind.FIELD;
    }

    /**
     * Whether {@code owner} may make another critter at {@code now}: at most
     * {@link RangerLimits#MAX_CRITTERS_PER_SECOND} a second, however fast they fire. Takes one if so.
     */
    public static boolean allowCritter(UUID owner, long now) {
        return CRITTER_RATE.computeIfAbsent(owner,
                id -> new RateBudget(RangerLimits.MAX_CRITTERS_PER_SECOND, CRITTER_RATE_TICKS)).tryTake(now);
    }

    /**
     * Counts a new critter or field of {@code owner}; if that puts them over the limit, the oldest ones pop.
     * Call right after spawning it.
     */
    public static void add(UUID owner, Kind kind, Entity entity) {
        Deque<Entity> list = map(kind).computeIfAbsent(owner, id -> new ArrayDeque<>());
        list.removeIf(Entity::isRemoved);
        list.addLast(entity);
        while (list.size() > kind.limit()) {
            Entity oldest = list.pollFirst();
            if (oldest != null && !oldest.isRemoved()) {
                if (oldest instanceof Poppable poppable) {
                    poppable.popEarly();
                } else {
                    oldest.discard();
                }
            }
        }
    }

    /** How many critters or fields {@code owner} has alive. */
    public static int count(UUID owner, Kind kind) {
        Deque<Entity> list = map(kind).get(owner);
        if (list == null) {
            return 0;
        }
        list.removeIf(Entity::isRemoved);
        return list.size();
    }

    /** Pops everything of {@code owner} and forgets them (they left, died or changed world). */
    public static void discardAll(UUID owner) {
        CRITTER_RATE.remove(owner);
        for (Kind kind : Kind.values()) {
            Deque<Entity> list = map(kind).remove(owner);
            if (list != null) {
                for (Entity entity : list) {
                    if (!entity.isRemoved()) {
                        entity.discard();
                    }
                }
            }
        }
    }

    /** Drops lists that hold nothing alive any more and rate budgets past their second (called now and then). */
    public static void prune(long now) {
        CRITTER_RATE.values().removeIf(rate -> rate.idle(now));
        for (Kind kind : Kind.values()) {
            map(kind).values().removeIf(list -> {
                list.removeIf(Entity::isRemoved);
                return list.isEmpty();
            });
        }
    }

    /** Forgets everything (the server stopped). */
    public static void clear() {
        CRITTERS.clear();
        FIELDS.clear();
        FLEETING_FIELDS.clear();
        CRITTER_RATE.clear();
    }
}
