package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

/** The shapes special attacks are built of, and the named stages their profiles hold. */
class SpecialShapesTest {

    private static final class Points implements FxGeometry.Writer {
        final List<double[]> segments = new ArrayList<>();
        int glows;

        @Override
        public boolean accepts(FxEffect.Material material) {
            return true;
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            segments.add(new double[] {ax, ay, az, bx, by, bz});
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            glows++;
        }
    }

    @Test
    void aRingLiesOnItsRadiusSquareToItsAxis() {
        Points points = new Points();
        SpecialShapes.ring(points, 1.0, 2.0, 3.0, 0.3, 0.5, -0.8, 2.0, 0.1f, 0xFFFFFFFF, 0.7, 1.0);
        assertTrue(points.segments.size() >= 8);
        double length = Math.sqrt(0.3 * 0.3 + 0.5 * 0.5 + 0.8 * 0.8);
        for (double[] segment : points.segments) {
            double dx = segment[0] - 1.0;
            double dy = segment[1] - 2.0;
            double dz = segment[2] - 3.0;
            assertEquals(2.0, Math.sqrt(dx * dx + dy * dy + dz * dz), 1.0e-9, "on its radius");
            assertEquals(0.0, (dx * 0.3 + dy * 0.5 - dz * 0.8) / length, 1.0e-9, "square to its axis");
        }
        Points half = new Points();
        SpecialShapes.ring(half, 0, 0, 0, 0, 1, 0, 2.0, 0.1f, 0xFFFFFFFF, 0.0, 0.5);
        assertTrue(half.segments.size() < points.segments.size(), "a half-open ring draws part of itself");
        Points none = new Points();
        SpecialShapes.ring(none, 0, 0, 0, 0, 0, 0, 2.0, 0.1f, 0xFFFFFFFF, 0.0, 1.0);
        SpecialShapes.ring(none, 0, 0, 0, 0, 1, 0, 2.0, 0.1f, 0x00FFFFFF, 0.0, 1.0);
        assertTrue(none.segments.isEmpty(), "no axis or no colour draws nothing");
    }

    @Test
    void basesAreSquareAndShapesWriteSomething() {
        double[] u = new double[3];
        double[] v = new double[3];
        for (double[] axis : new double[][] {{0, 1, 0}, {1, 0, 0}, {0.2, -0.9, 0.3}, {0, -1, 0}}) {
            assertTrue(SpecialShapes.basis(axis[0], axis[1], axis[2], u, v));
            double n = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
            assertEquals(0.0, (u[0] * axis[0] + u[1] * axis[1] + u[2] * axis[2]) / n, 1.0e-9);
            assertEquals(0.0, u[0] * v[0] + u[1] * v[1] + u[2] * v[2], 1.0e-9);
            assertEquals(1.0, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1.0e-9);
        }
        assertFalse(SpecialShapes.basis(0, 0, 0, u, v));
        Points points = new Points();
        SpecialShapes.orb(points, 0, 0, 0, 0.5f, 0xFFFF0000);
        SpecialShapes.beam(points, 0, 0, 0, 0, 10, 0, 0.5f, 0xFFFF0000);
        SpecialShapes.converging(points, 0, 0, 0, 3.0, 0.2, 12, 5L, 0.05f, 0xFFFFFFFF);
        assertEquals(3, points.glows, "an orb is a halo, a body and a heart");
        assertEquals(2 + 12, points.segments.size());
        assertEquals(0xFF00FF00, SpecialShapes.rainbow(1.0 / 3.0), "a third of the way round is green");
        assertEquals(0xFFFF0000, SpecialShapes.rainbow(-1.0), "hues wrap");
        assertEquals(0xFF808080, SpecialShapes.mix(0xFF000000, 0xFFFFFFFF, 0.5f), "half way is grey");
    }

    @Test
    void profilesHoldNamedStages() {
        List<String> warnings = new ArrayList<>();
        VfxProfile profile = VfxProfileParser.parse("special/x", JsonParser.parseString("""
                {"palette": {"gold": "#FFC84A"},
                 "stages": {"pillar": [{"fx": "ranger/vfx/pillar", "tint": "gold"}],
                            "wave": [{"sound": "ranger.explosion", "volume": 2}]}}""").getAsJsonObject(),
                name -> null, warnings::add);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(1, profile.stage("pillar").size());
        assertEquals("bubblegun:ranger.explosion", profile.stage("wave").get(0).sound());
        assertTrue(profile.stage("nothing").isEmpty());
        VfxTimeline<String> timeline = new VfxTimeline<>();
        timeline.startStage(profile, "pillar", "s", 0.0f, 1.0f, FxQuality.LOW);
        List<String> played = new ArrayList<>();
        assertTrue(timeline.advance(0.0f, (line, cue, n) -> played.add(cue.fx())));
        assertEquals(List.of("bubblegun:ranger/vfx/pillar"), played);
        assertEquals("pillar", timeline.stage());
        assertEquals(null, timeline.phase());
    }
}
