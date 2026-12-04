package com.example.bubblegun.client.anim;

import java.util.Arrays;

/**
 * The values of every channel of every part of a {@link Rig} at one moment. Mutable and reused between frames,
 * so animating allocates nothing.
 */
public final class Pose {

    private final Rig rig;
    private final float[] values;

    /** A pose of the rig at rest. */
    public Pose(Rig rig) {
        this.rig = rig;
        this.values = new float[rig.size() * Channel.COUNT];
        reset();
    }

    /** The rig this pose belongs to. */
    public Rig rig() {
        return rig;
    }

    /** Puts every part back at rest. */
    public void reset() {
        for (int part = 0; part < rig.size(); part++) {
            for (Channel channel : Channel.values()) {
                values[slot(part, channel)] = channel.rest();
            }
        }
    }

    /** A value. */
    public float get(int part, Channel channel) {
        return values[slot(part, channel)];
    }

    /** Sets a value. */
    public void set(int part, Channel channel, float value) {
        values[slot(part, channel)] = value;
    }

    /** Adds to a value (for layering small motions such as trembling or a hit kick on top of a pose). */
    public void add(int part, Channel channel, float amount) {
        values[slot(part, channel)] += amount;
    }

    /** Multiplies a value (for scales). */
    public void multiply(int part, Channel channel, float factor) {
        values[slot(part, channel)] *= factor;
    }

    /**
     * Copies another pose of the same rig into this one.
     *
     * @throws IllegalArgumentException if the poses belong to different rigs
     */
    public void copyFrom(Pose other) {
        requireSameRig(other);
        System.arraycopy(other.values, 0, values, 0, values.length);
    }

    /**
     * Sets this pose between two others of the same rig.
     *
     * @param amount 0 gives {@code from}, 1 gives {@code to}
     * @throws IllegalArgumentException if the poses belong to different rigs
     */
    public void blend(Pose from, Pose to, float amount) {
        requireSameRig(from);
        requireSameRig(to);
        for (int i = 0; i < values.length; i++) {
            values[i] = from.values[i] + (to.values[i] - from.values[i]) * amount;
        }
    }

    /** Number of values (parts times channels). */
    int slots() {
        return values.length;
    }

    /** A value by its flat index. */
    float slotValue(int slot) {
        return values[slot];
    }

    /** Sets a value by its flat index. */
    void setSlot(int slot, float value) {
        values[slot] = value;
    }

    /** Flat index of a part's channel. */
    static int slot(int part, Channel channel) {
        return part * Channel.COUNT + channel.ordinal();
    }

    private void requireSameRig(Pose other) {
        if (other.rig != rig) {
            throw new IllegalArgumentException("Poses of different rigs");
        }
    }

    @Override
    public String toString() {
        return "Pose" + Arrays.toString(values);
    }
}
