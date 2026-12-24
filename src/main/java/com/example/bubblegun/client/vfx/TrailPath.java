package com.example.bubblegun.client.vfx;

/**
 * Where a projectile has been: a fixed-size ring of points, each with the time it was there, newest first. The
 * trail is drawn from it layer by layer, each layer reaching back as far as its own fade, so layers fade at their
 * own pace and the trail bends exactly where the flight did. Points closer than {@link #MIN_STEP} to the newest
 * move it rather than add another, so a slow or stuck projectile does not fill the ring with one spot.
 *
 * <p>Paths are pooled ({@link EffectPool}): {@link #reset} readies one for a new projectile.
 */
public final class TrailPath {

    /** Points closer than this to the newest replace it, blocks. */
    public static final double MIN_STEP = 0.05;

    private double[] xs;
    private double[] ys;
    private double[] zs;
    private float[] times;
    private int head;
    private int size;

    /** A path holding up to {@code capacity} points (at least 2). */
    public TrailPath(int capacity) {
        allocate(Math.max(2, capacity));
    }

    /** Empties it and sets how many points it holds (the quality setting's smoothness). */
    public void reset(int capacity) {
        int wanted = Math.max(2, capacity);
        if (wanted != xs.length) {
            allocate(wanted);
        }
        head = 0;
        size = 0;
    }

    /** How many points it can hold. */
    public int capacity() {
        return xs.length;
    }

    /** How many points it holds. */
    public int size() {
        return size;
    }

    /**
     * Adds where the projectile is now. A point near the newest moves the newest instead (keeping the older time,
     * so the trail does not stretch while it hovers). Points that are not finite are ignored.
     */
    public void add(double x, double y, double z, float time) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(time)) {
            return;
        }
        if (size > 0) {
            double dx = x - xs[head];
            double dy = y - ys[head];
            double dz = z - zs[head];
            if (dx * dx + dy * dy + dz * dz < MIN_STEP * MIN_STEP) {
                xs[head] = x;
                ys[head] = y;
                zs[head] = z;
                return;
            }
            head = (head + 1) % xs.length;
        }
        xs[head] = x;
        ys[head] = y;
        zs[head] = z;
        times[head] = time;
        size = Math.min(xs.length, size + 1);
    }

    /** Forgets points older than {@code maxAge} seconds at {@code now}, keeping the newest. */
    public void trim(float now, float maxAge) {
        while (size > 1 && now - time(size - 1) > maxAge) {
            size--;
        }
    }

    /** The x of the {@code index}-th newest point (0 is the newest). */
    public double x(int index) {
        return xs[slot(index)];
    }

    /** The y of the {@code index}-th newest point. */
    public double y(int index) {
        return ys[slot(index)];
    }

    /** The z of the {@code index}-th newest point. */
    public double z(int index) {
        return zs[slot(index)];
    }

    /** When the projectile was at the {@code index}-th newest point. */
    public float time(int index) {
        return times[slot(index)];
    }

    /** How long ago the newest point was made, or infinity for an empty path. */
    public float ageOfNewest(float now) {
        return size == 0 ? Float.POSITIVE_INFINITY : now - time(0);
    }

    private int slot(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("point " + index + " of " + size);
        }
        return Math.floorMod(head - index, xs.length);
    }

    private void allocate(int capacity) {
        xs = new double[capacity];
        ys = new double[capacity];
        zs = new double[capacity];
        times = new float[capacity];
    }
}
