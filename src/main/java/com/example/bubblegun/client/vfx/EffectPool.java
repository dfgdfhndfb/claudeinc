package com.example.bubblegun.client.vfx;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Reusable objects (timelines, trail histories): {@link #acquire} hands out a free one or makes one, {@link #release}
 * cleans it and keeps it for next time, up to {@code capacity} kept. Counts what it does, so leaks show: after
 * every effect has ended, {@link #inUse()} must be back to 0.
 *
 * @param <T> what it pools
 */
public final class EffectPool<T> {

    private final String name;
    private final Supplier<T> factory;
    private final Consumer<T> cleaner;
    private final int capacity;
    private final ArrayDeque<T> free = new ArrayDeque<>();
    private final Set<T> lent = Collections.newSetFromMap(new IdentityHashMap<>());
    private long created;
    private long reused;
    private long released;
    private long rejected;

    /**
     * A pool.
     *
     * @param name     what it pools, for statistics
     * @param factory  makes a new object
     * @param cleaner  readies a returned object for reuse (lets go of what it refers to)
     * @param capacity the most free objects kept
     */
    public EffectPool(String name, Supplier<T> factory, Consumer<T> cleaner, int capacity) {
        if (capacity < 0) {
            throw new IllegalArgumentException("a pool keeps 0 or more objects: " + capacity);
        }
        this.name = name;
        this.factory = factory;
        this.cleaner = cleaner;
        this.capacity = capacity;
    }

    /** A free object, made if none is kept. */
    public T acquire() {
        T object = free.pollFirst();
        if (object == null) {
            object = factory.get();
            created++;
        } else {
            reused++;
        }
        lent.add(object);
        return object;
    }

    /**
     * Takes an object back. One that is not lent out (released twice, or never from this pool) is refused and
     * counted, never kept twice.
     *
     * @return whether it was taken back
     */
    public boolean release(T object) {
        if (object == null || !lent.remove(object)) {
            rejected++;
            return false;
        }
        cleaner.accept(object);
        released++;
        if (free.size() < capacity) {
            free.addFirst(object);
        }
        return true;
    }

    /** What it pools. */
    public String name() {
        return name;
    }

    /** Objects lent out now. */
    public int inUse() {
        return lent.size();
    }

    /** Objects kept for reuse now. */
    public int free() {
        return free.size();
    }

    /** Objects made in all. */
    public long created() {
        return created;
    }

    /** Times a kept object was handed out again. */
    public long reused() {
        return reused;
    }

    /** Objects taken back. */
    public long released() {
        return released;
    }

    /** Objects refused (released twice or never lent). */
    public long rejected() {
        return rejected;
    }

    /** Forgets every kept object (lent ones stay lent until released). */
    public void trim() {
        free.clear();
    }
}
