package com.example.bubblegun.client.fx;

/**
 * A handful of short kicks that add up and die away: camera shake, field-of-view kicks, screen pulses. Each kick
 * rises over the first {@code attack} part of its life and then falls off as the square of the time left, so it
 * settles smoothly instead of stopping dead. Fixed size, allocation free.
 */
public final class FxImpulses {

    /** The most kicks running at once; a new one past that replaces the faintest. */
    public static final int CAPACITY = 16;

    private final float attack;
    private final float[] strength = new float[CAPACITY];
    private final float[] duration = new float[CAPACITY];
    private final float[] age = new float[CAPACITY];
    private int count;

    /**
     * @param attack the part of each kick's life spent rising, 0..1 (0: full strength at once)
     * @throws IllegalArgumentException if the attack is outside 0..1 (1 itself is not allowed: it would never fall)
     */
    public FxImpulses(float attack) {
        if (!(attack >= 0.0f && attack < 1.0f)) {
            throw new IllegalArgumentException("attack must be within 0..1 (exclusive), not " + attack);
        }
        this.attack = attack;
    }

    /**
     * How much of a kick is felt {@code distance} blocks away when it reaches {@code radius}: 1 at the source,
     * falling as a square to 0 at the radius. A radius that is not a number above 0 gives 0.
     */
    public static float falloff(float distance, float radius) {
        if (!(radius > 0.0f) || !Float.isFinite(radius) || Float.isNaN(distance)) {
            return 0.0f;
        }
        float near = 1.0f - Math.max(0.0f, distance) / radius;
        return near <= 0.0f ? 0.0f : near * near;
    }

    /**
     * Starts a kick. One with no strength, or no duration, or numbers that are not numbers, is ignored.
     *
     * @param kickStrength how hard (negative kicks the other way)
     * @param seconds      how long it takes to die away
     */
    public void add(float kickStrength, float seconds) {
        if (kickStrength == 0.0f || !Float.isFinite(kickStrength) || !(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        int slot = count < CAPACITY ? count++ : faintest();
        strength[slot] = kickStrength;
        duration[slot] = seconds;
        age[slot] = 0.0f;
    }

    /** Moves time on; kicks that are over are dropped. A step that is not a number or not above 0 does nothing. */
    public void step(float seconds) {
        if (!(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        for (int slot = count - 1; slot >= 0; slot--) {
            age[slot] += seconds;
            if (age[slot] >= duration[slot]) {
                count--;
                strength[slot] = strength[count];
                duration[slot] = duration[count];
                age[slot] = age[count];
            }
        }
    }

    /** All kicks added up, now. */
    public float value() {
        float sum = 0.0f;
        for (int slot = 0; slot < count; slot++) {
            sum += current(slot);
        }
        return sum;
    }

    /** How many kicks are running. */
    public int count() {
        return count;
    }

    /** Drops every kick. */
    public void clear() {
        count = 0;
    }

    private float current(int slot) {
        return strength[slot] * envelope(age[slot] / duration[slot]);
    }

    /** 0..1 over a kick's life {@code t} (0..1). */
    float envelope(float t) {
        if (!(t >= 0.0f) || t >= 1.0f) {
            return 0.0f;
        }
        if (t < attack) {
            float rise = t / attack;
            return rise * rise * (3.0f - 2.0f * rise);
        }
        float left = (1.0f - t) / (1.0f - attack);
        return left * left;
    }

    private int faintest() {
        int faintest = 0;
        for (int slot = 1; slot < count; slot++) {
            if (Math.abs(current(slot)) < Math.abs(current(faintest))) {
                faintest = slot;
            }
        }
        return faintest;
    }
}
