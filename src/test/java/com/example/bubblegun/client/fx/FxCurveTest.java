package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Curves over a life: the ends, outside the range, jumps, smoothing and bad keys. */
class FxCurveTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void holdsTheEndKeysOutsideThem() {
        FxCurve curve = new FxCurve(new float[] {0.2f, 0.8f}, new float[] {3.0f, 7.0f}, false);
        assertEquals(3.0f, curve.at(0.0f), EPSILON);
        assertEquals(3.0f, curve.at(0.2f), EPSILON);
        assertEquals(5.0f, curve.at(0.5f), EPSILON);
        assertEquals(7.0f, curve.at(0.8f), EPSILON);
        assertEquals(7.0f, curve.at(1.0f), EPSILON);
    }

    @Test
    void clampsTimesOutsideTheLifeAndTakesNotANumberAsTheStart() {
        FxCurve curve = new FxCurve(new float[] {0.0f, 1.0f}, new float[] {1.0f, 0.0f}, false);
        assertEquals(1.0f, curve.at(-5.0f), EPSILON);
        assertEquals(0.0f, curve.at(5.0f), EPSILON);
        assertEquals(1.0f, curve.at(Float.NaN), EPSILON);
        assertEquals(1.0f, curve.at(Float.NEGATIVE_INFINITY), EPSILON);
        assertEquals(0.0f, curve.at(Float.POSITIVE_INFINITY), EPSILON);
    }

    @Test
    void keysAtTheSameTimeJumpWithoutDividingByZero() {
        FxCurve curve = new FxCurve(new float[] {0.0f, 0.5f, 0.5f, 1.0f}, new float[] {0.0f, 1.0f, 5.0f, 5.0f},
                false);
        assertEquals(0.5f, curve.at(0.25f), EPSILON);
        assertEquals(5.0f, curve.at(0.5f), EPSILON);
        assertTrue(Float.isFinite(curve.at(0.4999999f)));
        assertEquals(5.0f, curve.at(0.75f), EPSILON);
    }

    @Test
    void everyKeyAtOneTimeIsStillFinite() {
        FxCurve curve = new FxCurve(new float[] {0.3f, 0.3f, 0.3f}, new float[] {1.0f, 2.0f, 3.0f}, true);
        assertEquals(1.0f, curve.at(0.0f), EPSILON);
        assertEquals(3.0f, curve.at(0.3f), EPSILON);
        assertEquals(3.0f, curve.at(1.0f), EPSILON);
    }

    @Test
    void aSingleKeyIsAConstant() {
        FxCurve curve = FxCurve.constant(4.0f);
        assertEquals(4.0f, curve.at(0.0f), EPSILON);
        assertEquals(4.0f, curve.at(0.5f), EPSILON);
        assertEquals(4.0f, curve.at(1.0f), EPSILON);
        assertEquals(4.0f, curve.max(), EPSILON);
    }

    @Test
    void smoothCurvesMeetLinearOnesAtTheKeysAndTheMiddle() {
        float[] times = {0.0f, 1.0f};
        float[] values = {0.0f, 1.0f};
        FxCurve linear = new FxCurve(times, values, false);
        FxCurve smooth = new FxCurve(times, values, true);
        assertEquals(linear.at(0.5f), smooth.at(0.5f), EPSILON);
        assertEquals(0.0f, smooth.at(0.0f), EPSILON);
        assertEquals(1.0f, smooth.at(1.0f), EPSILON);
        assertTrue(smooth.at(0.25f) < linear.at(0.25f), "eases in");
        assertTrue(smooth.at(0.75f) > linear.at(0.75f), "eases out");
    }

    @Test
    void theLargestValueIsFound() {
        FxCurve curve = new FxCurve(new float[] {0.0f, 0.3f, 1.0f}, new float[] {0.1f, 2.5f, 0.0f}, false);
        assertEquals(2.5f, curve.max(), EPSILON);
    }

    @Test
    void rejectsKeysItCannotUse() {
        assertThrows(IllegalArgumentException.class, () -> new FxCurve(new float[0], new float[0], false));
        assertThrows(IllegalArgumentException.class,
                () -> new FxCurve(new float[] {0.0f}, new float[] {1.0f, 2.0f}, false));
        assertThrows(IllegalArgumentException.class,
                () -> new FxCurve(new float[] {0.5f, 0.2f}, new float[] {1.0f, 2.0f}, false));
        assertThrows(IllegalArgumentException.class,
                () -> new FxCurve(new float[] {0.0f, 1.5f}, new float[] {1.0f, 2.0f}, false));
        assertThrows(IllegalArgumentException.class,
                () -> new FxCurve(new float[] {Float.NaN}, new float[] {1.0f}, false));
        assertThrows(IllegalArgumentException.class,
                () -> new FxCurve(new float[] {0.0f}, new float[] {Float.POSITIVE_INFINITY}, false));
    }

    @Test
    void colourCurvesPackTheirChannels() {
        FxColorCurve fade = new FxColorCurve(FxCurve.ONE, FxCurve.ZERO, FxCurve.constant(0.5f),
                new FxCurve(new float[] {0.0f, 1.0f}, new float[] {1.0f, 0.0f}, false));
        assertEquals(0xFFFF0080, fade.argbAt(0.0f));
        assertEquals(0x00FF0080, fade.argbAt(1.0f));
        assertEquals(0xFFFFFFFF, FxColorCurve.WHITE.argbAt(0.7f));
    }

    @Test
    void colourChannelsOutsideZeroToOneAreClamped() {
        FxColorCurve hot = new FxColorCurve(FxCurve.constant(3.0f), FxCurve.constant(-1.0f), FxCurve.ZERO,
                FxCurve.ONE);
        assertEquals(0xFFFF0000, hot.argbAt(0.5f));
    }
}
