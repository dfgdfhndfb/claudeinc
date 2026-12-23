package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.HeavenTimeline;
import org.junit.jupiter.api.Test;

/** Heaven's Drop's timeline, shared by the server and the clients. */
class HeavenTimelineTest {

    private static final double EPSILON = 1.0e-9;

    @Test
    void partsFollowOneAnother() {
        HeavenTimeline timeline = new HeavenTimeline(50, 40, 4, 32, 50, 30);
        assertEquals(50, timeline.alignTick());
        assertEquals(90, timeline.waveTick(0));
        assertEquals(90 + 3 * 32, timeline.waveTick(3));
        assertEquals(90 + 3 * 32, timeline.waveTick(9), "past the last wave: the last wave");
        assertEquals(90, timeline.waveTick(-2), "before the first: the first");
        assertEquals(90 + 4 * 32, timeline.divineFormTick());
        assertEquals(timeline.divineFormTick() + 50, timeline.divineFallTick());
        assertEquals(timeline.divineFallTick() + 30, timeline.divineImpactTick());
        assertEquals(-1, timeline.waveAt(89));
        assertEquals(0, timeline.waveAt(90));
        assertEquals(1, timeline.waveAt(122));
        assertEquals(3, timeline.waveAt(timeline.divineFormTick() - 1));
        assertEquals(-1, timeline.waveAt(timeline.divineFormTick()));
    }

    @Test
    void sharesRunFromZeroToOne() {
        HeavenTimeline timeline = new HeavenTimeline(40, 40, 2, 20, 40, 20);
        assertEquals(0.0, timeline.domeShare(0.0), EPSILON);
        assertEquals(0.5, timeline.domeShare(20.0), EPSILON);
        assertEquals(1.0, timeline.domeShare(400.0), EPSILON);
        assertEquals(0.25, timeline.alignShare(50.0), EPSILON);
        assertEquals(0.0, timeline.formShare(timeline.divineFormTick() - 10.0), EPSILON);
        assertEquals(1.0, timeline.formShare(timeline.divineFallTick()), EPSILON);
        assertEquals(0.0, timeline.fallShare(timeline.divineFallTick()), EPSILON);
        assertEquals(1.0, timeline.fallShare(timeline.divineImpactTick()), EPSILON);
        double previous = 0.0;
        double previousStep = 0.0;
        for (int tick = 1; tick <= 20; tick++) {
            double share = timeline.fallShare(timeline.divineFallTick() + tick);
            double step = share - previous;
            assertTrue(step > previousStep - EPSILON, "falls faster and faster at " + tick);
            previous = share;
            previousStep = step;
        }
        assertEquals(0.0, timeline.domeShare(Double.NaN), EPSILON);
    }

    @Test
    void theDivineMeteorFallsFromTheDomeOntoTheCentre() {
        HeavenTimeline timeline = new HeavenTimeline(40, 40, 3, 20, 40, 30);
        Point ground = new Point(5.0, 70.0, -3.0);
        double radius = HeavenTimeline.divineRadius(14.0);
        assertEquals(14.0 * HeavenTimeline.DIVINE_METEOR_SHARE, radius, EPSILON);
        assertEquals(1.0, HeavenTimeline.divineRadius(0.5), EPSILON);
        assertEquals(new Point(5.0, 108.0, -3.0), HeavenTimeline.domeCentre(ground, 38.0));
        Point forming = timeline.divineAt(ground, 38.0, radius, timeline.divineFormTick() + 5.0);
        assertEquals(108.0, forming.y(), EPSILON);
        Point landed = timeline.divineAt(ground, 38.0, radius, timeline.divineImpactTick());
        assertEquals(70.0 + radius * HeavenTimeline.LANDING_LIFT, landed.y(), EPSILON);
        assertEquals(5.0, landed.x(), EPSILON);
    }

    @Test
    void brokenNumbersAreKeptSensible() {
        HeavenTimeline timeline = new HeavenTimeline(0, -4, 0, 0, -1, 0);
        assertEquals(1, timeline.domeTicks());
        assertEquals(1, timeline.waves());
        assertEquals(1 + 1 + 1, timeline.divineFormTick());
        assertEquals(timeline.divineFormTick() + 2, timeline.divineImpactTick());
    }
}
