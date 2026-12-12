package com.example.bubblegun.client.fx;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * Every live particle, packed into parallel arrays sized once up front, so spawning, moving and drawing thousands
 * of particles a frame allocates nothing. Live particles are always slots {@code 0 .. size() - 1}: removing one moves
 * the last into its place, so loops that remove must walk backwards.
 *
 * <p>When full, a new particle takes the place of the oldest one, so a burst that overflows the limit still shows
 * and the newest effects win.
 *
 * <p>A particle's world position is its anchor plus its local position plus its orbit offset. The anchor is where
 * the thing it follows is (zero for particles that do not follow anything); the orbit offset is where it is on its
 * circle (zero for particles that do not circle).
 *
 * <p>Fields are package private for {@link ParticleSimulation} and the renderer, which read and write them in tight
 * loops; everyone else goes through the methods.
 */
public final class ParticlePool {

    /** The most points a ribbon trail keeps. */
    public static final int MAX_TRAIL = 32;

    private final int capacity;
    private int size;
    private long nextSerial;

    final FxEffect.Particle[] definition;
    final Object[] source;
    final long[] serial;
    final float[] x;
    final float[] y;
    final float[] z;
    final float[] anchorX;
    final float[] anchorY;
    final float[] anchorZ;
    final float[] orbitX;
    final float[] orbitZ;
    final float[] velocityX;
    final float[] velocityY;
    final float[] velocityZ;
    final float[] age;
    final float[] life;
    /** Seconds left before a particle that lost what it followed is gone; negative while it is not fading. */
    final float[] fade;
    final float[] angle;
    final float[] spin;
    final float[] phase;
    final float[] seed;
    final float[] scale;
    final int[] tint;
    final float[] directionX;
    final float[] directionY;
    final float[] directionZ;
    final float[] trail;
    final int[] trailHead;
    final int[] trailLength;
    final float[] trailTimer;

    /**
     * @param capacity the most particles alive at once (above 0)
     * @throws IllegalArgumentException if the capacity is not above 0
     */
    public ParticlePool(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("a particle pool needs room for at least one, not " + capacity);
        }
        this.capacity = capacity;
        definition = new FxEffect.Particle[capacity];
        source = new Object[capacity];
        serial = new long[capacity];
        x = new float[capacity];
        y = new float[capacity];
        z = new float[capacity];
        anchorX = new float[capacity];
        anchorY = new float[capacity];
        anchorZ = new float[capacity];
        orbitX = new float[capacity];
        orbitZ = new float[capacity];
        velocityX = new float[capacity];
        velocityY = new float[capacity];
        velocityZ = new float[capacity];
        age = new float[capacity];
        life = new float[capacity];
        fade = new float[capacity];
        angle = new float[capacity];
        spin = new float[capacity];
        phase = new float[capacity];
        seed = new float[capacity];
        scale = new float[capacity];
        tint = new int[capacity];
        directionX = new float[capacity];
        directionY = new float[capacity];
        directionZ = new float[capacity];
        trail = new float[capacity * MAX_TRAIL * 3];
        trailHead = new int[capacity];
        trailLength = new int[capacity];
        trailTimer = new float[capacity];
    }

    /** The most particles alive at once. */
    public int capacity() {
        return capacity;
    }

    /** How many particles are alive. */
    public int size() {
        return size;
    }

    /**
     * Takes a slot for a new particle, the oldest particle's if the pool is full, and resets it: no source, no
     * anchor, no motion, age 0, colour untinted, scale 1. The caller fills in the rest.
     *
     * @param particle what it is
     * @param lifetime how long it lives, seconds (above 0)
     * @return the slot
     * @throws IllegalArgumentException if the lifetime is not above 0
     */
    public int add(FxEffect.Particle particle, float lifetime) {
        if (!(lifetime > 0.0f) || !Float.isFinite(lifetime)) {
            throw new IllegalArgumentException("a particle must live for some time, not " + lifetime);
        }
        if (size == capacity) {
            remove(oldest());
        }
        int slot = size++;
        definition[slot] = particle;
        source[slot] = null;
        serial[slot] = nextSerial++;
        x[slot] = 0.0f;
        y[slot] = 0.0f;
        z[slot] = 0.0f;
        anchorX[slot] = 0.0f;
        anchorY[slot] = 0.0f;
        anchorZ[slot] = 0.0f;
        orbitX[slot] = 0.0f;
        orbitZ[slot] = 0.0f;
        velocityX[slot] = 0.0f;
        velocityY[slot] = 0.0f;
        velocityZ[slot] = 0.0f;
        age[slot] = 0.0f;
        life[slot] = lifetime;
        fade[slot] = -1.0f;
        angle[slot] = 0.0f;
        spin[slot] = 0.0f;
        phase[slot] = 0.0f;
        seed[slot] = 0.0f;
        scale[slot] = 1.0f;
        tint[slot] = 0xFFFFFFFF;
        directionX[slot] = 0.0f;
        directionY[slot] = 0.0f;
        directionZ[slot] = 0.0f;
        trailHead[slot] = 0;
        trailLength[slot] = 0;
        trailTimer[slot] = 0.0f;
        return slot;
    }

    /**
     * Removes the particle in {@code slot}; the last particle moves into its place.
     *
     * @throws IndexOutOfBoundsException if no particle is in that slot
     */
    public void remove(int slot) {
        if (slot < 0 || slot >= size) {
            throw new IndexOutOfBoundsException("no particle in slot " + slot + " of " + size);
        }
        int last = --size;
        if (slot != last) {
            move(last, slot);
        }
        definition[last] = null;
        source[last] = null;
    }

    /** Removes every particle. */
    public void clear() {
        Arrays.fill(definition, 0, size, null);
        Arrays.fill(source, 0, size, null);
        size = 0;
    }

    /** Removes every particle that follows {@code target} (an aura being taken off, say). */
    public void removeFollowing(Object target) {
        for (int slot = size - 1; slot >= 0; slot--) {
            if (source[slot] == target) {
                remove(slot);
            }
        }
    }

    /** What the particle in {@code slot} is. */
    public FxEffect.Particle definition(int slot) {
        check(slot);
        return definition[slot];
    }

    /** What the particle in {@code slot} follows, or null. */
    public @Nullable Object source(int slot) {
        check(slot);
        return source[slot];
    }

    /** How far through its life the particle in {@code slot} is, 0..1. */
    public float progress(int slot) {
        check(slot);
        return Math.min(1.0f, age[slot] / life[slot]);
    }

    /** The world x of the particle in {@code slot}. */
    public float worldX(int slot) {
        check(slot);
        return anchorX[slot] + x[slot] + orbitX[slot];
    }

    /** The world y of the particle in {@code slot}. */
    public float worldY(int slot) {
        check(slot);
        return anchorY[slot] + y[slot];
    }

    /** The world z of the particle in {@code slot}. */
    public float worldZ(int slot) {
        check(slot);
        return anchorZ[slot] + z[slot] + orbitZ[slot];
    }

    /** The turn of the particle in {@code slot}, radians. */
    public float angle(int slot) {
        check(slot);
        return angle[slot];
    }

    /** A fixed random number in [0, 1) for the particle in {@code slot}, for looks that differ between particles. */
    public float seed(int slot) {
        check(slot);
        return seed[slot];
    }

    /** The size multiplier of the particle in {@code slot}. */
    public float scale(int slot) {
        check(slot);
        return scale[slot];
    }

    /** The tint of the particle in {@code slot}, 0xAARRGGBB. */
    public int tint(int slot) {
        check(slot);
        return tint[slot];
    }

    /**
     * The direction the particle in {@code slot} was aimed along (unit length), into {@code out}; all 0 if none.
     */
    public void direction(int slot, float[] out) {
        check(slot);
        out[0] = directionX[slot];
        out[1] = directionY[slot];
        out[2] = directionZ[slot];
    }

    /**
     * How much of the particle in {@code slot} is left while it fades out after losing what it followed: 1 while it
     * is not fading, falling to 0.
     */
    public float fadeAlpha(int slot) {
        check(slot);
        float left = fade[slot];
        return left < 0.0f ? 1.0f : Math.max(0.0f, Math.min(1.0f, left / ParticleSimulation.ORPHAN_FADE));
    }

    /** The serial number of the particle in {@code slot}: higher for later ones, never reused. */
    public long serial(int slot) {
        check(slot);
        return serial[slot];
    }

    /** How many trail points the particle in {@code slot} has recorded. */
    public int trailLength(int slot) {
        check(slot);
        return trailLength[slot];
    }

    /**
     * Records a trail point for the particle in {@code slot}, dropping the oldest when its trail is as long as its
     * definition allows.
     */
    public void pushTrail(int slot, float worldX, float worldY, float worldZ) {
        check(slot);
        int limit = Math.max(2, Math.min(MAX_TRAIL, definition[slot].ribbonLength()));
        int head = (trailHead[slot] + 1) % MAX_TRAIL;
        int base = (slot * MAX_TRAIL + head) * 3;
        trail[base] = worldX;
        trail[base + 1] = worldY;
        trail[base + 2] = worldZ;
        trailHead[slot] = head;
        trailLength[slot] = Math.min(limit, trailLength[slot] + 1);
    }

    /**
     * Copies trail point {@code back} (0 the newest) of the particle in {@code slot} into {@code out} at
     * {@code offset} as x, y, z.
     *
     * @throws IndexOutOfBoundsException if the trail has fewer points
     */
    public void trailPoint(int slot, int back, float[] out, int offset) {
        check(slot);
        if (back < 0 || back >= trailLength[slot]) {
            throw new IndexOutOfBoundsException("trail point " + back + " of " + trailLength[slot]);
        }
        int index = Math.floorMod(trailHead[slot] - back, MAX_TRAIL);
        int base = (slot * MAX_TRAIL + index) * 3;
        out[offset] = trail[base];
        out[offset + 1] = trail[base + 1];
        out[offset + 2] = trail[base + 2];
    }

    private int oldest() {
        int oldest = 0;
        for (int slot = 1; slot < size; slot++) {
            if (serial[slot] < serial[oldest]) {
                oldest = slot;
            }
        }
        return oldest;
    }

    private void move(int from, int to) {
        definition[to] = definition[from];
        source[to] = source[from];
        serial[to] = serial[from];
        x[to] = x[from];
        y[to] = y[from];
        z[to] = z[from];
        anchorX[to] = anchorX[from];
        anchorY[to] = anchorY[from];
        anchorZ[to] = anchorZ[from];
        orbitX[to] = orbitX[from];
        orbitZ[to] = orbitZ[from];
        velocityX[to] = velocityX[from];
        velocityY[to] = velocityY[from];
        velocityZ[to] = velocityZ[from];
        age[to] = age[from];
        life[to] = life[from];
        fade[to] = fade[from];
        angle[to] = angle[from];
        spin[to] = spin[from];
        phase[to] = phase[from];
        seed[to] = seed[from];
        scale[to] = scale[from];
        tint[to] = tint[from];
        directionX[to] = directionX[from];
        directionY[to] = directionY[from];
        directionZ[to] = directionZ[from];
        trailHead[to] = trailHead[from];
        trailLength[to] = trailLength[from];
        trailTimer[to] = trailTimer[from];
        System.arraycopy(trail, from * MAX_TRAIL * 3, trail, to * MAX_TRAIL * 3, MAX_TRAIL * 3);
    }

    private void check(int slot) {
        if (slot < 0 || slot >= size) {
            throw new IndexOutOfBoundsException("no particle in slot " + slot + " of " + size);
        }
    }
}
