package com.example.bubblegun.client.geo;

import org.jetbrains.annotations.Nullable;

/**
 * What one animation does to one bone: up to one track per channel.
 *
 * @param bone     the bone's name
 * @param rotation the rotation track (radians), or null
 * @param position the position track (model pixels), or null
 * @param scale    the scale track (factors), or null
 */
public record BoneAnimation(String bone, @Nullable KeyframeTrack rotation, @Nullable KeyframeTrack position,
                            @Nullable KeyframeTrack scale) {

    /** The track of a channel, or null. */
    @Nullable
    public KeyframeTrack track(GeoChannel channel) {
        return switch (channel) {
            case ROTATION -> rotation;
            case POSITION -> position;
            case SCALE -> scale;
        };
    }

    /** When its last keyframe is, seconds (0 if it has none). */
    public float lastTime() {
        float last = 0.0f;
        for (GeoChannel channel : GeoChannel.values()) {
            KeyframeTrack track = track(channel);
            if (track != null) {
                last = Math.max(last, track.lastTime());
            }
        }
        return last;
    }
}
