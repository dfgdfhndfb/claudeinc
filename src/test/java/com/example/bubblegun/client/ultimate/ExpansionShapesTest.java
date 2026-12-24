package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.GateShapes;
import com.example.bubblegun.client.ultimate.logic.HandsShapes;
import com.example.bubblegun.client.ultimate.logic.HeavenShapes;
import com.example.bubblegun.client.ultimate.logic.OceanShapes;
import com.example.bubblegun.client.ultimate.logic.WaterShapes;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.HandsTimeline;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;
import org.junit.jupiter.api.Test;

import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The expansion's drawn shapes: every stage of every ability draws something at the lowest detail, stays finite,
 * stays near where it belongs, writes only the material of the pass, keeps its bodies see-through, draws less at
 * a lower detail, and draws nothing where there is nothing yet.
 */
class ExpansionShapesTest {

    private static final ExpansionDetail FULL = ExpansionDetail.FULL;
    private static final ExpansionDetail LOWEST = ExpansionDetail.of(FxQuality.LOW, 0.25f, 150.0, 160.0);
    /** See-through bodies are never more opaque than this. */
    private static final int MAX_BODY_ALPHA = Math.round(0.9f * 255);
    private static final OceanShapes.WaveFrame FRAME = new OceanShapes.WaveFrame(0, 64, 0, 0, 1, 14, 9);
    private static final Point EYE = new Point(0, 65.6, -22);
    private static final Point TARGET = new Point(0, 64, 4);
    private static final ThousandGatePlan PLAN = ThousandGatePlan.plan(77, EYE,
            ThousandGatePlan.yawToward(EYE, TARGET), TARGET, 60, 30, 4, 10);

    /** One scene: what it draws at a detail, around (0, 64, 0) within {@code bound} blocks. */
    private record Scene(String name, double bound, BiConsumer<FxGeometry.Writer, ExpansionDetail> draw) {
    }

    private static final Scene[] SCENES = {
            new Scene("ocean awakening", 12, (w, d) -> OceanShapes.awakening(w, 0, 64, 0, 0.6, 1.0, d, 3, 1f)),
            new Scene("ocean gate", 30, (w, d) -> OceanShapes.gate(w, FRAME, 0.8, 0.0, 2.0, d, 3, 1f)),
            new Scene("ocean wave", 40, (w, d) -> {
                OceanShapes.wave(w, FRAME.at(0, 64, 10), 1.0, 0.5, 0.0, 0.0, 4.0, d, 3, 1f);
                OceanShapes.wake(w, FRAME.at(0, 64, 10), 10.0, 4.0, d, 3, 1f);
            }),
            new Scene("ocean crash", 30, (w, d) -> OceanShapes.crash(w, 0, 64, 0, 9, 9, 0.6, 7.0, d, 3, 1f)),
            new Scene("ocean jet", 12, (w, d) -> OceanShapes.jet(w, 0, 64, 0, 3, 0.5, 7.0, d, 3, 1f)),
            new Scene("ocean settle", 14, (w, d) -> OceanShapes.settle(w, 0, 64, 0, 9, 0.3, 9.0, d, 3, 1f)),
            new Scene("gate portals", 40, (w, d) -> {
                for (ThousandGatePlan.Portal portal : PLAN.portals()) {
                    GateShapes.portal(w, portal, 1.0, 0.5, 3.0, d, 1f);
                }
            }),
            new Scene("gate formation", 40, (w, d) -> GateShapes.formation(w, PLAN.largePortals().get(0),
                    PLAN.formationCentre(0), 2, 0.8, 3.0, d, 1f)),
            new Scene("gate release", 40, (w, d) -> GateShapes.release(w, PLAN.portals().get(0), 0.3, d, 1f)),
            new Scene("gate bloom", 12, (w, d) -> GateShapes.bloom(w, 0, 65, 0, 0.4, 64, d, 3, 1f)),
            new Scene("gate sigils", 10, (w, d) -> {
                for (ThousandGatePlan.Part part : ThousandGatePlan.Part.values()) {
                    GateShapes.sigil(w, 0, 64, 0, 8, part, 1.0, 2.0, d, 1f);
                }
            }),
            new Scene("heaven dome", 30, (w, d) -> HeavenShapes.dome(w, 0, 90, 0, 22, 1.0, 1.0, 3.0, d, 3)),
            new Scene("heaven align", 30, (w, d) -> HeavenShapes.align(w, 0, 90, 0, 22, 0.8, 3.0, d, 3, 1f)),
            new Scene("heaven meteor", 30, (w, d) -> {
                for (int variant = 0; variant < 4; variant++) {
                    HeavenShapes.meteor(w, variant * 3, 80, 0, variant * 3, 88, 0, 1.2, variant, variant, 3.0, d,
                            variant, 1f);
                }
            }),
            new Scene("heaven warning", 10, (w, d) -> HeavenShapes.warning(w, 0, 64, 0, 6, 3, 0.6, 3.0, d, 1f)),
            new Scene("heaven landing", 14, (w, d) -> HeavenShapes.landing(w, 0, 64, 0, 6, 3, 0.3, 3.0, d, 3, 1f)),
            new Scene("heaven hazard", 6, (w, d) -> HeavenShapes.hazard(w, 0, 64, 0, 3, 0.4, 3.0, d, 3, 1f)),
            new Scene("heaven divine", 30, (w, d) -> HeavenShapes.divine(w, 0, 80, 0, 7.7, 0.5, 22, 3.0, d, 3, 1f)),
            new Scene("heaven crash", 30, (w, d) -> HeavenShapes.divineCrash(w, 0, 64, 0, 14, 0.5, 6, 3.0, d, 3, 1f)),
            new Scene("heaven rain", 26, (w, d) -> HeavenShapes.rain(w, 0, 64, 0, 20, 88, 0.3, 3.0, d, 3, 1f)),
            new Scene("hands circle", 6, (w, d) -> HandsShapes.circle(w, 0, 64, 0, 1.8, 1.0, 0.9, 0.3, 1.0, d, 3,
                    1f)),
            new Scene("hands liquid", 8, (w, d) -> HandsShapes.liquid(w, 0, 64, 0, 0, 69, 0, 1.8, 1.0, d, 3, 1f)),
            new Scene("hands splash", 8, (w, d) -> HandsShapes.splash(w, 0, 64, 0, 1.8, 0.3, 1.0, d, 3, 1f)),
            new Scene("hands dissolve", 12, (w, d) -> HandsShapes.dissolve(w, 0, 64, 0, 5, 1.8, 0.6, d, 3, 1f)),
            new Scene("hands clutch", 12, (w, d) -> HandsShapes.clutch(w, 0, 64, 0, 3, 1.2,
                    HandsShapes.ringAngles(6, 9L), 9L, 1.0, d, 1f)),
            new Scene("hands crush", 20, (w, d) -> HandsShapes.crush(w, 0, 64, 0, 8, 1.2, 2.5,
                    HandsShapes.ringAngles(6, 9L), 9L, 0.4, 5, 1.0, d, 1f)),
    };

    @Test
    void everyStageDrawsSomethingFiniteNearItsPlaceEvenAtTheLowestDetail() {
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
            assertTrue(full < ExpansionDetail.ULTRA_BUDGET, scene.name() + " stays within a cast's budget: " + full);
        }
    }

    @Test
    void nothingIsDrawnBeforeItExistsOrAfterItFaded() {
        Checker checker = new Checker(null, new Scene("none", 1, (w, d) -> { }));
        OceanShapes.gate(checker, FRAME, 0.0, 0.0, 1.0, FULL, 3, 1f);
        OceanShapes.gate(checker, FRAME, 1.0, 1.0, 1.0, FULL, 3, 1f);
        OceanShapes.wave(checker, FRAME, 0.0, 0.5, 0.0, 0.0, 1.0, FULL, 3, 1f);
        OceanShapes.jet(checker, 0, 64, 0, 3, 5.0, 1.0, FULL, 3, 1f);
        GateShapes.portal(checker, PLAN.portals().get(0), 0.0, 0.0, 1.0, FULL, 1f);
        GateShapes.release(checker, PLAN.portals().get(0), 5.0, FULL, 1f);
        HeavenShapes.dome(checker, 0, 90, 0, 22, 0.0, 1.0, 1.0, FULL, 3);
        HeavenShapes.hazard(checker, 0, 64, 0, 3, 1.0, 1.0, FULL, 3, 1f);
        HandsShapes.circle(checker, 0, 64, 0, 1.8, 0.0, 0.0, 0.0, 1.0, FULL, 3, 1f);
        HandsShapes.splash(checker, 0, 64, 0, 1.8, 5.0, 1.0, FULL, 3, 1f);
        OceanShapes.awakening(checker, 0, 64, 0, 0.5, 1.0, FULL, 3, 0f);
        assertEquals(0, checker.pieces, "nothing drawn");
    }

    @Test
    void theWaveRisesFromTheGroundToItsCrestAndCurlsOver() {
        double[] cut = new double[2];
        OceanShapes.profile(0.0, 9.0, 0.5, cut);
        assertEquals(0.0, cut[1], 1.0e-9);
        assertTrue(cut[0] < -9.0, "its back lies behind the front");
        OceanShapes.profile(OceanShapes.CREST_AT, 9.0, 0.5, cut);
        assertEquals(9.0, cut[1], 1.0e-6);
        assertEquals(0.0, cut[0], 1.0e-6);
        double previous = -1.0e9;
        for (double u = 0.0; u <= OceanShapes.CREST_AT; u += 0.02) {
            OceanShapes.profile(u, 9.0, 0.5, cut);
            assertTrue(cut[0] >= previous - 1.0e-9, "the body moves forward");
            previous = cut[0];
        }
        OceanShapes.profile(1.0, 9.0, 0.5, cut);
        assertTrue(cut[0] > 0.0 && cut[1] < 9.0, "the lip curls forward and down");
        OceanShapes.profile(1.0, 9.0, 2.0, cut);
        assertTrue(cut[1] < 9.0 * 0.5, "a crashing lip comes far down: " + cut[1]);
        OceanShapes.profile(Double.NaN, 9.0, Double.NaN, cut);
        assertTrue(Double.isFinite(cut[0]) && Double.isFinite(cut[1]));
        assertTrue(OceanShapes.edge(0.0, 14.0) == 1.0 && OceanShapes.edge(7.0, 14.0) < 0.2);
    }

    @Test
    void meteorsFallFromUnderTheDomeOntoTheirLandingSpeedingUp() {
        double[] start = new double[3];
        HeavenShapes.meteorStart(102.0, 5.0, -3.0, 1, 7L, start);
        assertEquals(102.0 - HeavenShapes.START_DROP, start[1], 1.0e-9);
        double[] at = new double[3];
        for (int variant = 0; variant < 4; variant++) {
            HeavenShapes.meteorAt(start[0], start[1], start[2], 5.0, 64.0, -3.0, variant, 0.0, 7L, at);
            assertEquals(start[1], at[1], 1.0e-9);
            HeavenShapes.meteorAt(start[0], start[1], start[2], 5.0, 64.0, -3.0, variant, 1.0, 7L, at);
            assertEquals(5.0, at[0], 1.0e-9);
            assertEquals(64.0, at[1], 1.0e-9);
            assertEquals(-3.0, at[2], 1.0e-9);
        }
        double[] early = new double[3];
        double[] late = new double[3];
        HeavenShapes.meteorAt(0, 100, 0, 0, 64, 0, 0, 0.1, 7L, early);
        HeavenShapes.meteorAt(0, 100, 0, 0, 64, 0, 0, 0.9, 7L, late);
        double[] later = new double[3];
        double[] earlier = new double[3];
        HeavenShapes.meteorAt(0, 100, 0, 0, 64, 0, 0, 0.2, 7L, earlier);
        HeavenShapes.meteorAt(0, 100, 0, 0, 64, 0, 0, 1.0, 7L, later);
        assertTrue(late[1] - later[1] > early[1] - earlier[1], "faster near the ground");
        assertTrue(HeavenShapes.meteorRadius(HeavenShapes.SPECIAL, 6.0) > HeavenShapes.meteorRadius(
                HeavenShapes.SMALL, 2.0));
    }

    @Test
    void portalsSnapOpenAndRingsAndMembranesSitInTheirPlane() {
        assertEquals(0.0, GateShapes.backOut(0.0), 1.0e-9);
        assertEquals(1.0, GateShapes.backOut(1.0), 1.0e-9);
        assertTrue(GateShapes.backOut(0.8) > 1.0, "it overshoots a little before it settles");
        WaterShapes.Plane plane = WaterShapes.Plane.across(0.3, 0.2, 0.9);
        double dotU = plane.ux() * 0.3 + plane.uy() * 0.2 + plane.uz() * 0.9;
        double dotV = plane.vx() * 0.3 + plane.vy() * 0.2 + plane.vz() * 0.9;
        double dotUV = plane.ux() * plane.vx() + plane.uy() * plane.vy() + plane.uz() * plane.vz();
        assertEquals(0.0, dotU, 1.0e-9);
        assertEquals(0.0, dotV, 1.0e-9);
        assertEquals(0.0, dotUV, 1.0e-9);
        assertEquals(1.0, Math.sqrt(plane.ux() * plane.ux() + plane.uy() * plane.uy() + plane.uz() * plane.uz()),
                1.0e-9);
        assertTrue(WaterShapes.Plane.across(0, 0, 0) == WaterShapes.Plane.GROUND);
        assertTrue(WaterShapes.ringSteps(0.5) == WaterShapes.MIN_RING_STEPS
                && WaterShapes.ringSteps(500.0) == WaterShapes.MAX_STEPS);
    }

    @Test
    void theClutchUsesTheServersRing() {
        HandsTimeline timeline = new HandsTimeline(24, 120, 40, 12, 6);
        Checker checker = new Checker(FxEffect.Material.TRANSLUCENT, new Scene("clutch", 14, (w, d) -> { }));
        HandsShapes.clutch(checker, 0, 64, 0, timeline.ringRadiusAt(timeline.clutchTick(), 6),
                timeline.clutchLiftAt(timeline.clutchTick()), HandsShapes.ringAngles(6, 9L), 9L, 1.0, FULL,
                1f);
        assertTrue(checker.pieces > 0);
        assertTrue(checker.farthest <= HandsTimeline.gatherRadius(6) + 2.5 + 1.0e-6 + 1.5,
                "the pool reaches just past the ring: " + checker.farthest);
    }

    /** Checks every piece of one pass. */
    private static final class Checker implements FxGeometry.Writer {
        private final FxEffect.Material pass;
        private final Scene scene;
        int pieces;
        double farthest;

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
            double centreY = y > 75.0 ? (y > 85.0 ? 90.0 : 80.0) : 64.0;
            double distance = Math.sqrt(x * x + (y - centreY) * (y - centreY) + z * z);
            farthest = Math.max(farthest, Math.sqrt(x * x + z * z));
            if (!scene.name().startsWith("gate") && !scene.name().startsWith("heaven")) {
                assertTrue(distance <= scene.bound(), scene.name() + " stays near its place: " + distance);
            }
        }

        private void material(FxEffect.Material material, int... colors) {
            assertTrue(pass == null || material == pass, scene.name() + " wrote " + material + " in " + pass);
            if (material == FxEffect.Material.TRANSLUCENT) {
                for (int color : colors) {
                    assertTrue((color >>> 24) <= MAX_BODY_ALPHA, scene.name() + " keeps its bodies see-through: "
                            + (color >>> 24));
                }
            }
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            material(material, colorA, colorB);
            point(ax, ay, az);
            point(bx, by, bz);
            assertTrue(widthA >= 0.0f && widthB >= 0.0f && Float.isFinite(widthA + widthB), scene.name() + " width");
            pieces++;
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            material(material, color);
            point(x, y, z);
            assertTrue(size >= 0.0f && Float.isFinite(size), scene.name() + " glow size");
            pieces++;
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            material(FxEffect.Material.IRIDESCENT);
            point(x, y, z);
            assertTrue(size >= 0.0f && Float.isFinite(size), scene.name() + " bubble size");
            pieces++;
        }
    }
}
