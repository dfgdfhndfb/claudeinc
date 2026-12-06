package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

/** Sampling keyframes: edges, single keyframes, coinciding times and each interpolation. */
class KeyframeTrackTest {

    private static final float EPSILON = 1.0e-5f;

    private static Keyframe key(float time, float value, Interpolation interpolation) {
        return new Keyframe(time, new float[] {value, value, value}, new float[] {value, value, value},
                interpolation);
    }

    private static float at(KeyframeTrack track, float time) {
        float[] out = new float[3];
        track.sample(time, out);
        return out[0];
    }

    @Test
    void holdsTheEndsBeforeTheFirstAndAfterTheLastKeyframe() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.5f, 2.0f, Interpolation.LINEAR),
                key(1.0f, 4.0f, Interpolation.LINEAR)));
        assertEquals(2.0f, at(track, 0.0f), EPSILON);
        assertEquals(2.0f, at(track, 0.5f), EPSILON);
        assertEquals(4.0f, at(track, 1.0f), EPSILON);
        assertEquals(4.0f, at(track, 50.0f), EPSILON);
        assertEquals(3.0f, at(track, 0.75f), EPSILON);
    }

    @Test
    void aSingleKeyframeIsAConstant() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.0f, 7.0f, Interpolation.CATMULLROM)));
        assertEquals(7.0f, at(track, 0.0f), EPSILON);
        assertEquals(7.0f, at(track, 1.0f), EPSILON);
        assertEquals(7.0f, at(track, -1.0f), EPSILON);
        assertEquals(7.0f, at(track, Float.NaN), EPSILON);
    }

    @Test
    void keyframesAtTheSameTimeJumpWithoutDividingByZero() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.0f, 0.0f, Interpolation.LINEAR),
                key(1.0f, 1.0f, Interpolation.LINEAR), key(1.0f, 5.0f, Interpolation.LINEAR),
                key(2.0f, 5.0f, Interpolation.LINEAR)));
        assertEquals(0.5f, at(track, 0.5f), EPSILON);
        assertEquals(5.0f, at(track, 1.0f), EPSILON);
        assertEquals(5.0f, at(track, 1.5f), EPSILON);
        for (float time = 0.0f; time <= 2.0f; time += 0.01f) {
            assertTrue(Float.isFinite(at(track, time)));
        }
    }

    @Test
    void preAndPostMakeAJump() {
        Keyframe jump = new Keyframe(1.0f, new float[] {1, 1, 1}, new float[] {9, 9, 9}, Interpolation.LINEAR);
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.0f, 0.0f, Interpolation.LINEAR), jump,
                key(2.0f, 9.0f, Interpolation.LINEAR)));
        assertEquals(0.999f, at(track, 0.999f), 1.0e-3f);
        assertEquals(9.0f, at(track, 1.0f), EPSILON);
    }

    @Test
    void stepHoldsUntilTheNextKeyframe() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.0f, 1.0f, Interpolation.STEP),
                key(1.0f, 3.0f, Interpolation.STEP)));
        assertEquals(1.0f, at(track, 0.0f), EPSILON);
        assertEquals(1.0f, at(track, 0.999f), EPSILON);
        assertEquals(3.0f, at(track, 1.0f), EPSILON);
    }

    @Test
    void catmullRomPassesThroughItsKeyframes() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(0.0f, 0.0f, Interpolation.CATMULLROM),
                key(1.0f, 10.0f, Interpolation.CATMULLROM), key(2.0f, 0.0f, Interpolation.CATMULLROM),
                key(3.0f, 10.0f, Interpolation.CATMULLROM)));
        assertEquals(0.0f, at(track, 0.0f), EPSILON);
        assertEquals(10.0f, at(track, 1.0f), EPSILON);
        assertEquals(0.0f, at(track, 2.0f), EPSILON);
        assertEquals(10.0f, at(track, 3.0f), EPSILON);
        // Rounded over the peak: past the straight line's value just after it.
        assertTrue(at(track, 1.1f) > 9.0f);
        assertEquals(5.0f, KeyframeTrack.catmullRom(0, 0, 10, 10, 0.5f), EPSILON);
    }

    @Test
    void sortsKeyframesAndRefusesNone() {
        KeyframeTrack track = new KeyframeTrack(List.of(key(1.0f, 1.0f, Interpolation.LINEAR),
                key(0.0f, 0.0f, Interpolation.LINEAR)));
        assertEquals(0.5f, at(track, 0.5f), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> new KeyframeTrack(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Keyframe(Float.NaN, new float[3], new float[3],
                Interpolation.LINEAR));
    }
}
