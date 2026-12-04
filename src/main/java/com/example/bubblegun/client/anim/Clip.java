package com.example.bubblegun.client.anim;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * A named motion of several parts of a {@link Rig}: one {@link Track} per animated channel. Applying a clip sets
 * the channels it animates and leaves the others as they were, so a clip of the arms can play over a base pose
 * of the whole body. A looping clip repeats every {@link #length()} ticks; a one-shot clip holds its last frame.
 *
 * <pre>{@code
 * Clip lunge = Clip.builder(rig, 10)
 *         .channel("main_arm", Channel.PITCH, k -> k.key(0, -1.35f).key(3, -1.6f, Ease.BACK_OUT).key(10, -0.7f))
 *         .build();
 * }</pre>
 */
public final class Clip {

    private final Rig rig;
    private final float length;
    private final boolean looping;
    private final int[] parts;
    private final Channel[] channels;
    private final Track[] tracks;

    private Clip(Builder builder) {
        this.rig = builder.rig;
        this.length = builder.length;
        this.looping = builder.looping;
        int count = builder.bindings.size();
        this.parts = new int[count];
        this.channels = new Channel[count];
        this.tracks = new Track[count];
        for (int i = 0; i < count; i++) {
            Binding binding = builder.bindings.get(i);
            parts[i] = binding.part();
            channels[i] = binding.channel();
            tracks[i] = binding.track();
        }
    }

    /**
     * A new builder.
     *
     * @param length length in ticks; must be positive
     * @throws IllegalArgumentException if the length is not positive
     */
    public static Builder builder(Rig rig, float length) {
        if (!(length > 0.0f)) {
            throw new IllegalArgumentException("Clip length must be positive, got " + length);
        }
        return new Builder(rig, length);
    }

    /**
     * Sets the animated channels of a pose to their values at a time.
     *
     * @throws IllegalArgumentException if the pose belongs to another rig
     */
    public void apply(Pose pose, float time) {
        if (pose.rig() != rig) {
            throw new IllegalArgumentException("Clip and pose belong to different rigs");
        }
        float local = localTime(time);
        for (int i = 0; i < tracks.length; i++) {
            pose.set(parts[i], channels[i], tracks[i].sample(local));
        }
    }

    /**
     * Plays the clip stretched to a different length: at {@code time = duration} it is at its end.
     *
     * @param duration how long the clip should take, in ticks; non-positive values play it at its own speed
     */
    public void applyStretched(Pose pose, float time, float duration) {
        apply(pose, duration > 0.0f ? time * length / duration : time);
    }

    /** Length in ticks. */
    public float length() {
        return length;
    }

    private float localTime(float time) {
        if (!looping) {
            return time;
        }
        float wrapped = time % length;
        return wrapped < 0.0f ? wrapped + length : wrapped;
    }

    private record Binding(int part, Channel channel, Track track) {
    }

    /** Collects the tracks of a clip. */
    public static final class Builder {

        private final Rig rig;
        private final float length;
        private final List<Binding> bindings = new ArrayList<>();
        private boolean looping;

        private Builder(Rig rig, float length) {
            this.rig = rig;
            this.length = length;
        }

        /** Makes the clip repeat; its tracks should end where they start for a seamless loop. */
        public Builder looping() {
            this.looping = true;
            return this;
        }

        /**
         * Animates one channel of a part.
         *
         * @param keys adds the keyframes to the given track builder and returns it
         * @throws IllegalArgumentException if the rig has no such part or the channel is already animated
         */
        public Builder channel(String part, Channel channel, UnaryOperator<Track.Builder> keys) {
            return channel(part, channel, keys.apply(Track.builder()).build());
        }

        /**
         * Animates one channel of a part with a ready track (to share a curve with other code).
         *
         * @throws IllegalArgumentException if the rig has no such part or the channel is already animated
         */
        public Builder channel(String part, Channel channel, Track track) {
            int index = rig.part(part);
            for (Binding binding : bindings) {
                if (binding.part() == index && binding.channel() == channel) {
                    throw new IllegalArgumentException("Channel " + part + "." + channel + " animated twice");
                }
            }
            bindings.add(new Binding(index, channel, track));
            return this;
        }

        /** The clip. */
        public Clip build() {
            return new Clip(this);
        }
    }
}
