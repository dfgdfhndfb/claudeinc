package com.example.bubblegun.client.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.CutscenePath;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;
import org.junit.jupiter.api.Test;

/** The cutscene's camera path and the ultimates' drawn shapes. */
class UltimateClientLogicTest {

    private static final ApocalypseTimeline TIMELINE = new ApocalypseTimeline(40, 40, 50, 45.0, 8.0);
    private static final Point EYE = new Point(0.0, 65.6, 0.0);
    private static final Point TARGET = new Point(0.0, 64.0, 30.0);
    private static final CutscenePath PATH = new CutscenePath(EYE, TARGET,
            TIMELINE.start(TARGET, 0.0, 1.0), TIMELINE);

    @Test
    void theCameraNeverJumpsBetweenShots() {
        CutscenePath.Pose previous = PATH.at(0.0);
        for (double tick = 0.25; tick < PATH.length(); tick += 0.25) {
            CutscenePath.Pose pose = PATH.at(tick);
            double moved = pose.position().distanceTo(previous.position());
            assertTrue(moved < 1.6, "jumped " + moved + " at tick " + tick);
            assertTrue(pose.position().finite() && pose.lookAt().finite());
            previous = pose;
        }
    }

    @Test
    void itStartsBehindTheCasterAndWatchesTheMeteorFall() {
        CutscenePath.Pose first = PATH.at(0.0);
        assertTrue(first.position().z() < EYE.z(), "behind the caster");
        assertTrue(first.position().distanceTo(EYE) < 4.0, "close to them");
        CutscenePath.Pose falling = PATH.at(TIMELINE.fallTick() + 20.0);
        Point meteor = TIMELINE.meteorAt(PATH.start(), TARGET, 20.0);
        assertEquals(0.0, falling.lookAt().distanceTo(meteor), 1.0e-9);
        CutscenePath.Pose blast = PATH.at(TIMELINE.impactTick() + 30.0);
        double distance = blast.position().distanceTo(TARGET);
        assertTrue(distance > 18.0 && distance < 45.0, "a wide shot of the blast: " + distance);
        assertEquals(0.0, PATH.returnShare(TIMELINE.impactTick() + 10.0), 1.0e-9);
        assertEquals(1.0, PATH.returnShare(PATH.length()), 1.0e-9);
    }

    @Test
    void yawAndPitchFollowTheGameConvention() {
        CutscenePath.Pose south = new CutscenePath.Pose(Point.ZERO, new Point(0.0, 0.0, 5.0));
        assertEquals(0.0f, south.yaw(), 1.0e-4f);
        CutscenePath.Pose west = new CutscenePath.Pose(Point.ZERO, new Point(-5.0, 0.0, 0.0));
        assertEquals(90.0f, west.yaw(), 1.0e-4f);
        CutscenePath.Pose up = new CutscenePath.Pose(Point.ZERO, new Point(0.0, 5.0, 5.0));
        assertEquals(-45.0f, up.pitch(), 1.0e-4f);
    }

    @Test
    void shapesWriteOnlyWhatThePassDrawsAndStayFinite() {
        for (FxEffect.Material pass : FxEffect.Material.values()) {
            CountingWriter writer = new CountingWriter(pass);
            int[] palette = {0xFF66E0FF, 0xFFB98CFF, 0xFFFFE08A, 0xFFFF7AD9};
            UltimateShapes.shell(writer, 0, 100, 0, 8.0, 0.4, 1.3, 0.8f, 0.9f, palette, 7L, 1.0f);
            UltimateShapes.core(writer, 0, 100, 0, 2.0, 1.3, 0xFFFFFFFF, 0xFF66E0FF, 7L, 1.0f);
            UltimateShapes.shockRing(writer, 0, 64, 0, 9.0, 0.3f, 0.6f, 0xFF66E0FF, 0.2);
            UltimateShapes.sphereWave(writer, 0, 68, 0, 7.0, 0.5f, 0xFFB98CFF, 0.2);
            UltimateShapes.fragments(writer, 0, 66, 0, 20, 0.4, 18.0, 2.0, 3L, 1.0f);
            UltimateShapes.groundMark(writer, 0, 64, 0, 14.0, 0.7f, 0.5, 0xFF66E0FF, 0xFFFFE08A, 1.0f);
            UltimateShapes.spiral(writer, 0, 68, 0, 10.0, 3, 8, 0.3, 0.6, 9L, 1.0f);
            UltimateShapes.abyss(writer, 0, 68, 0, 5.0, 1.0, 0xFF120022, 0xFFB98CFF, 0xFF40F0E0, 9L, 1.0f);
            UltimateShapes.discharge(writer, 0, 68, 0, 3, 70, 1, 1.0, 12.0, 0.08f, 0xFFFFFFFF, 4L);
            assertTrue(writer.pieces > 0 || pass == FxEffect.Material.TRANSLUCENT && writer.pieces > 0,
                    "pass " + pass + " drew something");
        }
    }

    @Test
    void cracksGrowWithInstability() {
        CountingWriter calm = new CountingWriter(FxEffect.Material.EMISSIVE);
        UltimateShapes.cracks(calm, 0, 0, 0, 8.0, 8.0, 0.0, 0.0f, 0xFFFFFFFF, 3L, 1.0f);
        CountingWriter breaking = new CountingWriter(FxEffect.Material.EMISSIVE);
        UltimateShapes.cracks(breaking, 0, 0, 0, 8.0, 8.0, 0.0, 1.0f, 0xFFFFFFFF, 3L, 1.0f);
        assertEquals(0, calm.pieces);
        assertEquals(UltimateShapes.MAX_CRACKS * (UltimateShapes.CRACK_POINTS - 1), breaking.pieces);
    }

    /** Counts pieces of one pass's material and checks they are finite. */
    private static final class CountingWriter implements FxGeometry.Writer {
        private final FxEffect.Material pass;
        private int pieces;

        CountingWriter(FxEffect.Material pass) {
            this.pass = pass;
        }

        @Override
        public boolean accepts(FxEffect.Material material) {
            return material == pass;
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            assertEquals(pass, material);
            assertTrue(Double.isFinite(ax + ay + az + bx + by + bz) && Float.isFinite(widthA + widthB));
            pieces++;
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            assertEquals(pass, material);
            assertTrue(Double.isFinite(x + y + z) && Float.isFinite(size));
            pieces++;
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            assertEquals(FxEffect.Material.IRIDESCENT, pass);
            assertTrue(Double.isFinite(x + y + z) && Float.isFinite(size));
            pieces++;
        }
    }
}
