package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.tide.logic.CataclysmShapes;
import com.example.bubblegun.client.tide.logic.LeviathanShapes;
import com.example.bubblegun.client.tide.logic.TideBowShapes;
import com.example.bubblegun.client.tide.logic.TideHammerShapes;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import org.junit.jupiter.api.Test;

import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tide weapons' drawn shapes: every move and stage draws something finite near its place even at the lowest
 * detail, keeps its bodies see-through, draws less at a lower detail, draws nothing before it begins or after it is
 * over; the charge stages build up; the cataclysm's ten steps run in order; the leviathan forms part by part.
 */
class TideShapesTest {

    private static final ExpansionDetail FULL = ExpansionDetail.FULL;
    private static final ExpansionDetail LOWEST = ExpansionDetail.of(FxQuality.LOW, 0.25f, 150.0, 160.0);
    private static final int MAX_BODY_ALPHA = Math.round(0.9f * 255);
    private static final double[] ARC = path(0.0, 65.0, 0.0, 1.6, 2.0, 12);
    private static final double[] FLIGHT = path(0.0, 66.0, 0.0, 0.0, 0.0, 16);
    private static final double[] SPINE = spine(24);

    /** One scene: what it draws at a detail, within {@code bound} blocks of (0, 64, 0) or of its spine. */
    private record Scene(String name, double bound, BiConsumer<FxGeometry.Writer, ExpansionDetail> draw) {
    }

    private static final Scene[] SCENES = {
            new Scene("light arc", 4, (w, d) -> TideHammerShapes.arc(w, ARC, 12, false, 1.0, d, 1, 1f)),
            new Scene("heavy arc and head", 4, (w, d) -> {
                TideHammerShapes.arc(w, ARC, 12, true, 1.0, d, 1, 1f);
                TideHammerShapes.head(w, 1.0, 65.5, 0.0, 0.0, 1.0, 0.0, 1.0, 1.0, d, 1f);
            }),
            new Scene("whirlpool", 3, (w, d) -> TideHammerShapes.whirlpool(w, 0, 65, 0, 0, 1, 0, 1.0, true, 1.0, d,
                    2, 1f)),
            new Scene("pressure", 2, (w, d) -> TideHammerShapes.pressure(w, 0, 65, 0, 0, 1, 0, 5, 1.0, 1.0, d, 1f)),
            new Scene("splash", 4, (w, d) -> TideHammerShapes.splash(w, 0, 64, 0, 1.0, 0.2, d, 3, 1f)),
            new Scene("impact wave", 6, (w, d) -> TideHammerShapes.impactWave(w, 0, 64, 0, 1.0, 0.3, 1.0, d, 3, 1f)),
            new Scene("deep pulse", 5, (w, d) -> TideHammerShapes.deepPulse(w, 0, 64, 0, 0.3, d, 3, 1f)),
            new Scene("tidal impact", 9, (w, d) -> TideHammerShapes.tidalImpact(w, 0, 64, 0, 6, 1.0, 0.6, 2.0, d, 3,
                    1f)),
            new Scene("ocean breaker", 14, (w, d) -> TideHammerShapes.breaker(w,
                    TideHammerShapes.breakerFrame(0, 64, 0, 0, 1, 3), 3, 6, 1.0, d, 3, 1f)),
            new Scene("breaker burst", 10, (w, d) -> TideHammerShapes.breakerBurst(w, 0, 64, 0, 3, 0.4, 1.0, d, 3,
                    1f)),
            new Scene("world gather", 22, (w, d) -> TideHammerShapes.worldGather(w, 0, 64, 0, 16, 0, 67, 0, 0.8,
                    1.0, d, 3, 1f)),
            new Scene("world blow", 30, (w, d) -> TideHammerShapes.worldBlow(w, 0, 64, 0, 16, 0.8, 6, 1.0, d, 3,
                    1f)),
            new Scene("divine charge", 3, (w, d) -> TideBowShapes.charge(w, 0, 65, 0, 1, 65.1, 0,
                    TideBowShapes.DIVINE_AWAKENING, 0.8, true, 1.0, d, 3, 1f)),
            new Scene("arrow trails", 10, (w, d) -> {
                for (TideBowShapes.Arrow arrow : TideBowShapes.Arrow.values()) {
                    TideBowShapes.arrowTrail(w, FLIGHT, 16, arrow, 1.0, d, 3, 1f);
                }
            }),
            new Scene("spear", 10, (w, d) -> TideBowShapes.spearTrail(w, FLIGHT, 16, 0.7, 1.0, d, 3, 1f)),
            new Scene("arrow hits", 4, (w, d) -> {
                TideBowShapes.hit(w, TideBowShapes.Arrow.TIDE, 0, 64, 0, 0, 0, 1, 0.2, 1.0, d, 3, 1f);
                TideBowShapes.hit(w, TideBowShapes.Arrow.ABYSSAL, 0, 64, 0, 0, 0, 1, 0.2, 1.0, d, 3, 1f);
            }),
            new Scene("prismatic blast", 5, (w, d) -> TideBowShapes.prismaticBlast(w, 0, 64.5, 0, 0.2, 1.0, d, 3,
                    1f)),
            new Scene("equip splash and spill", 3, (w, d) -> {
                TideBowShapes.splash(w, 0, 65, 0, 1.0, 0.2, 1.0, d, 3, 1f);
                TideBowShapes.splash(w, 0, 65, 0, 1.4, 0.3, 1.0, d, 4, 1f);
            }),
            new Scene("cataclysm", 24, (w, d) -> {
                for (double age = 0.05; age < CataclysmShapes.LENGTH; age += 0.4) {
                    CataclysmShapes.draw(w, 0, 64, 0, 12, 0.7, age, age, d, 3, 1f);
                }
            }),
            new Scene("leviathan", 30, (w, d) -> {
                LeviathanShapes.body(w, SPINE, 24, 1.0, 1.0, d, 3, 1f);
                LeviathanShapes.wake(w, FLIGHT, 16, 1.0, d, 3, 1f);
                LeviathanShapes.jaws(w, SPINE[0], SPINE[1], SPINE[2], 0, 0, 1, 0.5, 1.0, d, 3, 1f);
                LeviathanShapes.breakApart(w, SPINE, 24, 64, 0.6, 1.0, d, 3, 1f);
            }),
    };

    private static double[] path(double x, double y, double z, double radius, double sweep, int count) {
        double[] points = new double[count * 3];
        for (int index = 0; index < count; index++) {
            double t = index / (double) (count - 1);
            if (radius > 0.0) {
                points[index * 3] = x + Math.cos(t * sweep) * radius;
                points[index * 3 + 1] = y + Math.sin(t * sweep) * radius * 0.5;
                points[index * 3 + 2] = z;
            } else {
                points[index * 3] = x;
                points[index * 3 + 1] = y + t;
                points[index * 3 + 2] = z - 6.0 + 12.0 * t;
            }
        }
        return points;
    }

    private static double[] spine(int count) {
        double[] points = new double[count * 3];
        for (int index = 0; index < count; index++) {
            points[index * 3] = Math.sin(index * 0.35) * 1.5;
            points[index * 3 + 1] = 70.0;
            points[index * 3 + 2] = 10.0 - index * 0.9;
        }
        return points;
    }

    @Test
    void everyMoveDrawsSomethingFiniteAndSeeThroughEvenAtTheLowestDetail() {
        for (Scene scene : SCENES) {
            int full = 0;
            int lowest = 0;
            for (FxEffect.Material pass : FxEffect.Material.values()) {
                Checker checker = new Checker(pass, scene);
                scene.draw().accept(checker, FULL);
                full += checker.pieces;
                Checker thin = new Checker(pass, scene);
                scene.draw().accept(thin, LOWEST);
                lowest += thin.pieces;
            }
            assertTrue(lowest > 0, scene.name() + " shows at the lowest detail");
            assertTrue(lowest <= full, scene.name() + " draws less at a lower detail: " + lowest + " > " + full);
        }
    }

    @Test
    void nothingIsDrawnBeforeItBeginsOrAfterItIsOver() {
        Checker checker = new Checker(null, new Scene("none", 1, (w, d) -> { }));
        TideHammerShapes.splash(checker, 0, 64, 0, 1, 2.0, FULL, 1, 1f);
        TideHammerShapes.impactWave(checker, 0, 64, 0, 1, 2.0, 1.0, FULL, 1, 1f);
        TideHammerShapes.whirlpool(checker, 0, 64, 0, 0, 1, 0, 0.0, false, 1.0, FULL, 1, 1f);
        TideHammerShapes.pressure(checker, 0, 64, 0, 0, 1, 0, 0, 1.0, 1.0, FULL, 1f);
        TideHammerShapes.tidalImpact(checker, 0, 64, 0, 6, 0.0, -1.0, 1.0, FULL, 1, 1f);
        TideHammerShapes.worldGather(checker, 0, 64, 0, 16, 0, 67, 0, 0.0, 1.0, FULL, 1, 1f);
        CataclysmShapes.draw(checker, 0, 64, 0, 12, 0.7, CataclysmShapes.LENGTH + 0.1, 1.0, FULL, 1, 1f);
        CataclysmShapes.draw(checker, 0, 64, 0, 12, 0.7, -0.1, 1.0, FULL, 1, 1f);
        LeviathanShapes.body(checker, SPINE, 24, 0.0, 1.0, FULL, 1, 1f);
        LeviathanShapes.jaws(checker, 0, 70, 0, 0, 0, 1, 5.0, 1.0, FULL, 1, 1f);
        TideBowShapes.charge(checker, 0, 64, 0, 0, 64, 0, 2, 0.5, false, 1.0, FULL, 1, 1f);
        TideBowShapes.hit(checker, TideBowShapes.Arrow.ABYSSAL, 0, 64, 0, 0, 0, 1, TideBowShapes.HIT_SECONDS, 1.0,
                FULL, 1, 1f);
        TideBowShapes.prismaticBlast(checker, 0, 64, 0, TideBowShapes.PRISMATIC_SECONDS + 0.1, 1.0, FULL, 1, 1f);
        TideBowShapes.splash(checker, 0, 64, 0, 1.0, -0.1, 1.0, FULL, 1, 1f);
        assertEquals(0, checker.pieces, "nothing drawn");
    }

    @Test
    void eachChargeStageAddsToTheOnesBefore() {
        int previous = 0;
        for (int stage = TideBowShapes.CONDENSATION; stage <= TideBowShapes.DIVINE_AWAKENING; stage++) {
            int pieces = 0;
            for (FxEffect.Material pass : FxEffect.Material.values()) {
                Checker checker = new Checker(pass, SCENES[0]);
                TideBowShapes.charge(checker, 0, 65, 0, 1, 65.1, 0, stage, 1.0, false, 1.0, FULL, 3, 1f);
                pieces += checker.pieces;
            }
            assertTrue(pieces > previous, "stage " + stage + " draws more than the one before: " + pieces);
            previous = pieces;
        }
    }

    @Test
    void theCataclysmRunsItsTenStepsInOrder() {
        assertEquals(10, CataclysmShapes.Step.values().length);
        double previousStart = -1.0;
        for (CataclysmShapes.Step step : CataclysmShapes.Step.values()) {
            assertTrue(step.end() > step.start() && step.end() <= CataclysmShapes.LENGTH, step + " window");
            assertTrue(step.start() >= 0.0, step + " starts after the impact");
            if (step.ordinal() <= CataclysmShapes.Step.COLUMN.ordinal()) {
                assertTrue(step.start() >= previousStart, step + " follows the step before");
                previousStart = step.start();
            }
        }
        assertTrue(CataclysmShapes.Step.COMPRESS.showing(0.0) && !CataclysmShapes.Step.FOAM.showing(0.0));
        assertTrue(CataclysmShapes.secondaryTime(CataclysmShapes.SECONDARY_BLASTS - 1)
                < CataclysmShapes.Step.SECONDARY.end());
        assertEquals(CataclysmShapes.Step.SECONDARY.start(), CataclysmShapes.secondaryTime(0), 1.0e-9,
                "the secondary step opens with the server's first blast");
    }

    @Test
    void theLeviathanFormsPartByPart() {
        assertEquals(1.0, LeviathanShapes.part(LeviathanShapes.HEAD_DONE, 0.0, LeviathanShapes.HEAD_DONE), 1.0e-9);
        assertEquals(0.0, LeviathanShapes.part(LeviathanShapes.HEAD_DONE, LeviathanShapes.HEAD_DONE,
                LeviathanShapes.BODY_DONE), 1.0e-9);
        assertEquals(0.0, LeviathanShapes.part(Double.NaN, 0.0, 1.0), 1.0e-9);
        assertTrue(LeviathanShapes.HEAD_DONE < LeviathanShapes.BODY_DONE
                && LeviathanShapes.BODY_DONE < LeviathanShapes.FINS_DONE
                && LeviathanShapes.FINS_DONE < LeviathanShapes.RINGS_DONE && LeviathanShapes.RINGS_DONE < 1.0);
        int[] pieces = new int[3];
        double[] formations = {0.15, 0.55, 1.0};
        for (int index = 0; index < formations.length; index++) {
            for (FxEffect.Material pass : FxEffect.Material.values()) {
                Checker checker = new Checker(pass, SCENES[SCENES.length - 1]);
                LeviathanShapes.body(checker, SPINE, 24, formations[index], 1.0, FULL, 3, 1f);
                pieces[index] += checker.pieces;
            }
        }
        assertTrue(pieces[0] < pieces[1] && pieces[1] < pieces[2], "it gains parts as it forms");
    }

    /** Checks every piece of one pass. */
    private static final class Checker implements FxGeometry.Writer {
        private final FxEffect.Material pass;
        private final Scene scene;
        int pieces;

        Checker(FxEffect.Material pass, Scene scene) {
            this.pass = pass;
            this.scene = scene;
        }

        @Override
        public boolean accepts(FxEffect.Material material) {
            return pass == null || material == pass;
        }

        private void point(double x, double y, double z) {
            assertTrue(Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z), scene.name() + " is finite");
            double fromCentre = Math.sqrt(x * x + (y - 64.0) * (y - 64.0) + z * z);
            double fromSpine = Double.MAX_VALUE;
            for (int index = 0; index < SPINE.length / 3; index++) {
                double dx = x - SPINE[index * 3];
                double dy = y - SPINE[index * 3 + 1];
                double dz = z - SPINE[index * 3 + 2];
                fromSpine = Math.min(fromSpine, Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
            assertTrue(Math.min(fromCentre, fromSpine) <= scene.bound(), scene.name() + " stays near its place: "
                    + fromCentre);
        }

        private void material(FxEffect.Material material, int... colors) {
            assertTrue(pass == null || material == pass, scene.name() + " wrote " + material + " in " + pass);
            if (material == FxEffect.Material.TRANSLUCENT) {
                for (int color : colors) {
                    assertTrue((color >>> 24) <= MAX_BODY_ALPHA, scene.name() + " keeps its bodies see-through");
                }
            }
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            material(material, colorA, colorB);
            point(ax, ay, az);
            point(bx, by, bz);
            assertTrue(widthA >= 0.0f && widthB >= 0.0f, scene.name() + " width");
            pieces++;
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            material(material, color);
            point(x, y, z);
            pieces++;
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            material(FxEffect.Material.IRIDESCENT);
            point(x, y, z);
            pieces++;
        }
    }
}
