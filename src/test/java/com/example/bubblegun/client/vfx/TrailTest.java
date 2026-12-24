package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

/** Trail paths and the geometry drawn from them. */
class TrailTest {

    private static final double EPSILON = 1.0e-6;

    /** One piece the geometry wrote. */
    private record Piece(boolean glow, double ax, double ay, double az, float widthA, int colorA, double bx,
                         double by, double bz, float widthB, int colorB) {
    }

    private static final class Recorder implements TrailGeometry.Writer {
        final List<Piece> pieces = new ArrayList<>();

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            pieces.add(new Piece(false, ax, ay, az, widthA, colorA, bx, by, bz, widthB, colorB));
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            pieces.add(new Piece(true, x, y, z, size, color, x, y, z, size, color));
        }
    }

    private static VfxProfile profile(String layers) {
        return VfxProfileParser.parse("t", JsonParser.parseString("{\"palette\": {\"core\": \"#FFFF8040\"},"
                + " \"trail\": {\"length\": 1, \"layers\": [" + layers + "]}}").getAsJsonObject(), name -> null,
                warning -> {
                    throw new AssertionError(warning);
                });
    }

    /** A straight flight along +x at 10 blocks a second, a point every 0.05 s, from t=0 to t=1. */
    private static TrailPath straight() {
        TrailPath path = new TrailPath(64);
        for (int step = 0; step <= 20; step++) {
            path.add(step * 0.5, 64.0, 0.0, step * 0.05f);
        }
        return path;
    }

    private static TrailGeometry.Frame frame(float now, double headX, PerformanceManager.Detail detail) {
        return new TrailGeometry.Frame(now, headX, 64.0, 0.0, 1.0f, detail, FxQuality.HIGH, true);
    }

    @Test
    void thePathKeepsTheNewestPointsAndMergesStandingStill() {
        TrailPath path = new TrailPath(4);
        for (int step = 0; step < 6; step++) {
            path.add(step, 0, 0, step);
        }
        assertEquals(4, path.size());
        assertEquals(5.0, path.x(0), EPSILON, "newest first");
        assertEquals(2.0, path.x(3), EPSILON, "the oldest kept");
        path.add(5.01, 0, 0, 6.0f);
        assertEquals(4, path.size(), "a tiny move replaces the newest");
        assertEquals(5.01, path.x(0), EPSILON);
        assertEquals(5.0f, path.time(0), 1.0e-6f, "keeping its time");
        path.add(Double.NaN, 0, 0, 7.0f);
        assertEquals(4, path.size(), "broken points ignored");
        path.trim(6.0f, 2.5f);
        assertEquals(2, path.size(), "points older than 2.5 s (made at 2 and 3) dropped");
        assertThrows(IndexOutOfBoundsException.class, () -> path.x(2));
        path.reset(8);
        assertEquals(0, path.size());
        assertEquals(8, path.capacity());
    }

    @Test
    void aCoreNarrowsAndFadesAlongItsOwnFade() {
        VfxProfile profile = profile("{\"kind\": \"core\", \"width\": [[0, 0.1], [1, 0]], \"color\": \"core\","
                + " \"fade\": 0.2}");
        Recorder recorder = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(1.0f, 10.2, PerformanceManager.Detail.FULL), recorder);
        assertTrue(recorder.pieces.size() >= 4, "segments back to the fade: " + recorder.pieces.size());
        Piece first = recorder.pieces.get(0);
        assertEquals(10.2, first.ax(), EPSILON, "starts at the live head");
        assertEquals(0.1f, first.widthA(), 1.0e-5f);
        assertEquals(0xFF, first.colorA() >>> 24, "fully opaque at the head");
        Piece last = recorder.pieces.get(recorder.pieces.size() - 1);
        assertEquals(10.0 - 0.2 * 10.0 + 0.0, last.bx(), 1.0e-4, "ends exactly where the fade runs out (0.2 s back)");
        assertEquals(0.0f, last.widthB(), 1.0e-5f);
        assertEquals(0, last.colorB() >>> 24, "transparent at its end");
        for (int index = 1; index < recorder.pieces.size(); index++) {
            assertTrue(recorder.pieces.get(index).widthA() <= recorder.pieces.get(index - 1).widthA() + 1.0e-6f);
        }
    }

    @Test
    void layersFadeAtTheirOwnPaceOnceTheProjectileIsGone() {
        VfxProfile profile = profile("{\"kind\": \"core\", \"fade\": 0.1},"
                + "{\"kind\": \"sheath\", \"fade\": 0.4, \"material\": \"translucent\"}");
        TrailPath path = straight();
        assertEquals(0.4f, TrailGeometry.lingers(profile.trail()), 1.0e-6f);
        Recorder soon = new Recorder();
        TrailGeometry.draw(path, profile, frame(1.05f, Double.NaN, PerformanceManager.Detail.FULL), soon);
        assertTrue(soon.pieces.size() > 2, "both layers still there just after");
        Recorder later = new Recorder();
        TrailGeometry.draw(path, profile, frame(1.2f, Double.NaN, PerformanceManager.Detail.FULL), later);
        assertTrue(later.pieces.stream().allMatch(piece -> piece.widthA() > 0.06f),
                "only the sheath (wide) after the core's fade");
        Recorder gone = new Recorder();
        TrailGeometry.draw(path, profile, frame(1.5f, Double.NaN, PerformanceManager.Detail.FULL), gone);
        assertTrue(gone.pieces.isEmpty(), "nothing after the slowest fade");
    }

    @Test
    void bandsTwistAtTheirRadiusAroundThePath() {
        VfxProfile profile = profile("{\"kind\": \"bands\", \"count\": 2, \"radius\": 0.25, \"twist\": 360,"
                + " \"fade\": 0.5}");
        Recorder recorder = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(1.0f, 10.0, PerformanceManager.Detail.FULL), recorder);
        assertTrue(recorder.pieces.size() > 10, "two bands of several segments");
        for (Piece piece : recorder.pieces) {
            double distance = Math.hypot(piece.ay() - 64.0, piece.az());
            assertEquals(0.25, distance, 1.0e-6, "each band point is its radius off the path");
        }
        Recorder reduced = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(1.0f, 10.0, PerformanceManager.Detail.REDUCED), reduced);
        assertTrue(reduced.pieces.isEmpty(), "bands are left out at reduced detail");
    }

    @Test
    void afterimagesStayWhereTheProjectileWas() {
        VfxProfile profile = profile("{\"kind\": \"afterimage\", \"every\": 0.1, \"fade\": 0.35,"
                + " \"width\": 0.3}");
        Recorder one = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(0.95f, 9.5, PerformanceManager.Detail.FULL), one);
        Recorder two = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(0.98f, 9.8, PerformanceManager.Detail.FULL), two);
        assertEquals(4, one.pieces.size(), "copies at 0.9, 0.8, 0.7, 0.6");
        assertEquals(one.pieces.get(0).ax(), two.pieces.get(0).ax(), EPSILON, "a copy does not slide");
        assertEquals(9.0, one.pieces.get(0).ax(), 1.0e-4);
        assertTrue(one.pieces.get(0).colorA() >>> 24 > one.pieces.get(3).colorA() >>> 24, "older copies fainter");
        Recorder off = new Recorder();
        TrailGeometry.draw(straight(), profile, new TrailGeometry.Frame(0.95f, 9.5, 64.0, 0.0, 1.0f,
                PerformanceManager.Detail.FULL, FxQuality.HIGH, false), off);
        assertTrue(off.pieces.isEmpty(), "no afterimages when the budget forbids them");
    }

    @Test
    void minimalDetailKeepsOnlyTheCore() {
        VfxProfile profile = profile("{\"kind\": \"core\", \"fade\": 0.2},"
                + "{\"kind\": \"sheath\", \"fade\": 0.2, \"width\": 0.3}");
        Recorder recorder = new Recorder();
        TrailGeometry.draw(straight(), profile, frame(1.0f, 10.0, PerformanceManager.Detail.MINIMAL), recorder);
        assertTrue(!recorder.pieces.isEmpty() && recorder.pieces.stream().allMatch(piece -> piece.widthA() < 0.1f),
                "the core alone");
        assertEquals(0x80FFFFFF, TrailGeometry.fadeColor(0xFFFFFFFF, 0.5f) | 0x00FFFFFF);
        assertEquals(0, TrailGeometry.fadeColor(0xFFFFFFFF, Float.NaN) >>> 24);
    }
}
