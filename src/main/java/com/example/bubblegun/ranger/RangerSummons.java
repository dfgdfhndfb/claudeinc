package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.RangerLimits;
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
        FIELD(RangerLimits.MAX_FIELDS);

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

    private static final Map<UUID, Deque<Entity>> CRITTERS = new HashMap<>();
    private static final Map<UUID, Deque<Entity>> FIELDS = new HashMap<>();

    private RangerSummons() {
    }

    private static Map<UUID, Deque<Entity>> map(Kind kind) {
        return kind == Kind.CRITTER ? CRITTERS : FIELDS;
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

    /** Drops lists that hold nothing alive any more (called now and then). */
    public static void prune() {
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
    }
}
