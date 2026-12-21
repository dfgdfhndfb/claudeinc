package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ranger.logic.TideCorona;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Tidebreaker's water flame while drawn: its life from the first wisps to the full-draw flare, the release and
 * the cancel; its strength growing with the draw; a bounded number of pieces at every quality however long it is
 * held; every piece near the spear and finite; and, in the holder's own view, tongues kept out of the lens.
 */
class TideCoronaTest {

    private static final int[] PALETTE = {0xFF3FE6E0, 0xFF9AF4FF, 0xFF5AF0FF, 0xFF7A4BFF, 0xFFF2FBFF, 0xFFEFFFFD,
        0xFF123A6E};
    /** The spear from the nock to the head, pointing along +z, a camera behind and above it (third person). */
    private static final TideCorona.Place BEHIND = new TideCorona.Place(0.0, 1.5, 0.0, 0.0, 1.5, 1.0, 0.0, 3.0,
            -4.0, false);
    /** Every piece stays within this many blocks of the spear's head. */
    private static final double MAX_REACH = 8.0;

    /** Counts what the corona writes and checks every piece is finite and near the head. */
    private static final class Counter implements FxGeometry.Writer {
        private final double headX;
        private final double headY;
        private final double headZ;
        private int segments;
        private int glows;
        private int bubbles;
        private double farthest;
        private boolean finite = true;

        Counter(TideCorona.Place place) {
            headX = place.headX();
            headY = place.headY();
            headZ = place.headZ();
        }

        @Override
        public boolean accepts(FxEffect.Material material) {
            return true;
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            segments++;
            see(ax, ay, az);
            see(bx, by, bz);
            finite &= Float.isFinite(widthA) && Float.isFinite(widthB) && widthA >= 0.0f && widthB >= 0.0f;
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            glows++;
            see(x, y, z);
            finite &= Float.isFinite(size);
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            bubbles++;
            see(x, y, z);
        }

        private void see(double x, double y, double z) {
            finite &= Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
            farthest = Math.max(farthest, Math.sqrt((x - headX) * (x - headX) + (y - headY) * (y - headY)
                    + (z - headZ) * (z - headZ)));
        }
    }

    private static TideCorona.State drawn(float draw) {
        TideCorona.State state = new TideCorona.State();
        state.advance(draw, false, 0.05f);
        return state;
    }

    /** Advances a state at sixty frames a second for {@code seconds}. */
    private static void hold(TideCorona.State state, float draw, float seconds) {
        for (float done = 0.0f; done < seconds; done += 1.0f / 60.0f) {
            state.advance(draw, false, 1.0f / 60.0f);
        }
    }

    private static Counter frame(TideCorona.State state, TideCorona.Place place, FxQuality quality, float time) {
        Counter counter = new Counter(place);
        TideCorona.draw(counter, state, place, TideCorona.Budget.of(quality), PALETTE, time);
        return counter;
    }

    @Test
    void aDrawGrowsFlaresWhenFullAndIsSweptAwayOnRelease() {
        TideCorona.State state = new TideCorona.State();
        assertFalse(state.active(), "nothing before a draw");
        state.advance(0.3f, false, 0.05f);
        assertEquals(TideCorona.Phase.DRAWING, state.phase());
        assertTrue(state.flare() < 0.0f, "no flare while drawing");
        state.advance(1.0f, false, 0.05f);
        assertEquals(TideCorona.Phase.FULL, state.phase());
        assertEquals(0.0f, state.flare(), 1.0e-6f);
        assertTrue(state.intensity() > 1.0f, "the flare surges past full strength");
        state.advance(1.0f, false, 0.2f);
        assertEquals(0.2f / TideCorona.FLARE_SECONDS, state.flare(), 1.0e-4f);
        hold(state, 1.0f, TideCorona.FLARE_SECONDS);
        assertTrue(state.flare() < 0.0f, "the flare is over while the draw is held");
        assertEquals(1.0f, state.intensity(), 1.0e-6f);
        state.advance(0.0f, true, 0.016f);
        assertEquals(TideCorona.Phase.RELEASED, state.phase());
        float before = state.intensity();
        state.advance(0.0f, false, TideCorona.RELEASE_SECONDS * 0.5f);
        assertTrue(state.intensity() < before, "the corona dies as it is swept away");
        hold(state, 0.0f, TideCorona.RELEASE_SECONDS);
        assertEquals(TideCorona.Phase.IDLE, state.phase());
        assertFalse(state.active(), "nothing left after the release");
    }

    @Test
    void aCancelledDrawCollapsesAndANewDrawStartsAfresh() {
        TideCorona.State state = drawn(0.6f);
        int round = state.round();
        state.advance(0.0f, false, 0.016f);
        assertEquals(TideCorona.Phase.CANCELLED, state.phase());
        state.advance(0.0f, false, TideCorona.CANCEL_SECONDS * 0.5f);
        assertTrue(state.active(), "it drips for a while");
        state.advance(0.2f, false, 0.016f);
        assertEquals(TideCorona.Phase.DRAWING, state.phase());
        assertTrue(state.round() != round, "a new draw changes the pattern");
        state.advance(0.0f, false, 0.016f);
        hold(state, 0.0f, TideCorona.CANCEL_SECONDS + 0.1f);
        assertFalse(state.active(), "the collapse ends");
    }

    @Test
    void strangeInputsDoNotBreakIt() {
        TideCorona.State state = new TideCorona.State();
        state.advance(Float.NaN, false, Float.NaN);
        assertFalse(state.active(), "a draw that is not a number is no draw");
        state.advance(5.0f, true, -3.0f);
        assertEquals(TideCorona.Phase.FULL, state.phase());
        assertEquals(1.0f, state.draw(), 1.0e-6f);
        Counter counter = frame(state, new TideCorona.Place(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, true),
                FxQuality.ULTRA, 1.0f);
        assertTrue(counter.finite, "a spear of no length and a camera inside it still give finite pieces");
    }

    @Test
    void itsStrengthGrowsWithTheDraw() {
        assertEquals(0.0f, TideCorona.strength(0.0f), 1.0e-6f);
        assertEquals(TideCorona.START_INTENSITY, TideCorona.strength(1.0e-6f), 1.0e-3f);
        assertEquals(1.0f, TideCorona.strength(1.0f), 1.0e-6f);
        float previous = 0.0f;
        for (int step = 1; step <= 20; step++) {
            float strength = TideCorona.strength(step / 20.0f);
            assertTrue(strength > previous, "stronger at a draw of " + step / 20.0f);
            previous = strength;
        }
        int wisps = frame(drawn(0.1f), BEHIND, FxQuality.HIGH, 0.7f).segments;
        int corona = frame(drawn(1.0f), BEHIND, FxQuality.HIGH, 0.7f).segments;
        assertTrue(corona > 2 * wisps, "a full draw roars, the start only wisps: " + wisps + " vs " + corona);
    }

    @Test
    void everyFrameIsBoundedFiniteAndNearTheSpear() {
        for (FxQuality quality : FxQuality.values()) {
            TideCorona.Budget budget = TideCorona.Budget.of(quality);
            TideCorona.State state = new TideCorona.State();
            state.advance(1.0f, false, 0.0f);
            // Held for a long time: the cost must not grow with it.
            for (int frame = 0; frame < 600; frame++) {
                float time = frame / 60.0f;
                state.advance(1.0f, false, 1.0f / 60.0f);
                Counter counter = frame(state, BEHIND, quality, time);
                assertTrue(counter.finite, quality + ": finite pieces");
                assertTrue(counter.segments <= budget.maxSegments(), quality + ": " + counter.segments
                        + " segments, budget " + budget.maxSegments());
                assertTrue(counter.farthest <= MAX_REACH, quality + ": a piece " + counter.farthest + " blocks out");
                assertTrue(counter.bubbles <= budget.bubbles(), quality + ": bubbles within budget");
            }
        }
        assertTrue(TideCorona.Budget.of(FxQuality.LOW).maxSegments()
                < TideCorona.Budget.of(FxQuality.ULTRA).maxSegments(), "Low costs less than Ultra");
        TideCorona.Budget far = TideCorona.Budget.of(FxQuality.ULTRA).scaled(0.5f);
        assertTrue(far.maxSegments() < TideCorona.Budget.of(FxQuality.ULTRA).maxSegments(), "far costs less");
        TideCorona.Budget least = TideCorona.Budget.of(FxQuality.LOW).scaled(0.0f);
        assertTrue(least.tongues() >= 4 && least.points() >= 3, "still readable when cut to nothing");
    }

    @Test
    void theFlareThrowsARingAndDrops() {
        TideCorona.State state = drawn(0.9f);
        int drawing = frame(state, BEHIND, FxQuality.MEDIUM, 0.5f).segments;
        state.advance(1.0f, false, 0.0f);
        state.advance(1.0f, false, 0.1f);
        int flaring = frame(state, BEHIND, FxQuality.MEDIUM, 0.5f).segments;
        assertTrue(flaring > drawing + 20, "the flare adds its ring and drops: " + drawing + " vs " + flaring);
    }

    @Test
    void inTheHoldersOwnViewTonguesKeepOutOfTheLens() {
        // The camera just behind and above the nock, looking along the spear.
        TideCorona.Place own = new TideCorona.Place(0.0, 1.5, 0.0, 0.0, 1.5, 1.0, 0.0, 1.7, -0.5, true);
        TideCorona.Place seen = new TideCorona.Place(0.0, 1.5, 0.0, 0.0, 1.5, 1.0, 0.0, 1.7, -0.5, false);
        TideCorona.State state = drawn(1.0f);
        double[] path = new double[5 * 3];
        double ownTowards = 0.0;
        double seenTowards = 0.0;
        for (int index = 0; index < 30; index++) {
            for (int frame = 0; frame < 20; frame++) {
                float time = frame * 0.11f;
                ownTowards += towardsCamera(state, own, index, time, path);
                seenTowards += towardsCamera(state, seen, index, time, path);
            }
        }
        assertTrue(ownTowards < seenTowards * 0.5, "tongues reach towards the lens far less in first person: "
                + ownTowards + " vs " + seenTowards);
    }

    /** How far a tongue's tip comes towards the camera from its root, blocks (0 if it goes away). */
    private static double towardsCamera(TideCorona.State state, TideCorona.Place place, int index, float time,
                                        double[] path) {
        TideCorona.tongue(state, place, index, 5, time, path);
        double rootDistance = distance(path, 0, place);
        double tipDistance = distance(path, 4 * 3, place);
        return Math.max(0.0, rootDistance - tipDistance);
    }

    private static double distance(double[] path, int at, TideCorona.Place place) {
        double dx = path[at] - place.cameraX();
        double dy = path[at + 1] - place.cameraY();
        double dz = path[at + 2] - place.cameraZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Test
    void dropsArcAndFall() {
        TideCorona.State state = drawn(1.0f);
        double[] out = new double[4];
        for (int index = 0; index < 10; index++) {
            double highest = -Double.MAX_VALUE;
            double last = 0.0;
            double share = -1.0;
            for (int step = 0; step < 200; step++) {
                TideCorona.drop(state, BEHIND, index, step * 0.005f, 0.0f, out);
                if (share >= 0.0 && out[3] < share) {
                    break;
                }
                share = out[3];
                highest = Math.max(highest, out[1]);
                last = out[1];
            }
            assertTrue(last < highest, "drop " + index + " falls back down");
        }
        TideCorona.State cancelled = drawn(1.0f);
        cancelled.advance(0.0f, false, 0.016f);
        TideCorona.drop(cancelled, BEHIND, 0, 0.3f, 0.0f, out);
        double early = out[1];
        TideCorona.drop(cancelled, BEHIND, 0, 0.3f, 0.0f, out);
        assertEquals(early, out[1], 1.0e-9, "the same drop at the same time is in the same place on every client");
    }
}
