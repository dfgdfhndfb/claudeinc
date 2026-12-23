package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.Colors;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.LayerSpec;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The expansion's detail levels, piece budget, phase clock, layer table and colours. */
class ExpansionLogicTest {

    @Test
    void detailFallsWithDistanceAndStopsAtTheReach() {
        double reach = 160.0;
        assertEquals(1.0f, ExpansionDetail.distanceShare(0.0, reach), 1.0e-6f);
        assertEquals(1.0f, ExpansionDetail.distanceShare(reach * ExpansionDetail.FULL_DETAIL_SHARE, reach), 1.0e-6f);
        float previous = 1.0f;
        for (double distance = 60.0; distance < reach; distance += 10.0) {
            float share = ExpansionDetail.distanceShare(distance, reach);
            assertTrue(share <= previous && share >= ExpansionDetail.EDGE_SHARE - 1.0e-6f, "at " + distance);
            previous = share;
        }
        assertEquals(0.0f, ExpansionDetail.distanceShare(reach, reach), 0.0f);
        assertFalse(ExpansionDetail.visible(reach + 1.0, reach));
        assertFalse(ExpansionDetail.visible(Double.NaN, reach));
        assertFalse(ExpansionDetail.visible(10.0, 0.0));
    }

    @Test
    void intensityAndQualityThinTheDetailButKeepTheOutline() {
        ExpansionDetail full = ExpansionDetail.of(FxQuality.ULTRA, 1.0f, 5.0, 160.0);
        ExpansionDetail quarter = ExpansionDetail.of(FxQuality.ULTRA, 0.25f, 5.0, 160.0);
        ExpansionDetail low = ExpansionDetail.of(FxQuality.LOW, 0.25f, 150.0, 160.0);
        assertEquals(1.0f, full.share(), 1.0e-6f);
        assertTrue(quarter.share() < full.share() && quarter.alpha() < full.alpha());
        assertTrue(low.share() >= ExpansionDetail.MIN_SHARE);
        assertTrue(low.budget() >= ExpansionDetail.MIN_BUDGET && low.budget() < full.budget());
        assertTrue(low.count(40, 3) >= 3 && low.count(40, 3) < 40);
        assertEquals(0, low.count(0, 3));
        assertEquals(2, low.count(2, 5), "never more than designed");
        assertEquals(40, full.count(40));
        assertTrue(full.density() <= 1.0f && low.density() >= ExpansionDetail.MIN_SHARE);
        assertEquals(ExpansionDetail.MIN_INTENSITY, ExpansionDetail.of(FxQuality.HIGH, -3.0f, 0.0, 10.0).intensity(),
                1.0e-6f);
        assertEquals(1.0f, ExpansionDetail.of(FxQuality.HIGH, Float.NaN, 0.0, 10.0).intensity(), 1.0e-6f);
        assertTrue(low.has(FxQuality.LOW) && !low.has(FxQuality.MEDIUM) && full.has(FxQuality.ULTRA));
        assertTrue(full.alpha(2.0f) <= 1.0f && full.alpha(Float.NaN) == 0.0f);
    }

    @Test
    void theBudgetDropsWhatIsOverAndWhatCannotBeSeen() {
        Recorder recorder = new Recorder();
        BudgetWriter budget = new BudgetWriter().start(recorder, 3);
        budget.glow(0, 0, 0, 1.0f, 0x00FFFFFF, FxEffect.Material.EMISSIVE, 1.0f);
        budget.glow(Double.NaN, 0, 0, 1.0f, 0xFFFFFFFF, FxEffect.Material.EMISSIVE, 1.0f);
        budget.bubble(0, 0, 0, -1.0f, 0xFFFFFFFF, 0.0f);
        assertEquals(0, budget.written(), "invisible and broken pieces are not counted");
        for (int index = 0; index < 5; index++) {
            budget.segment(0, 0, 0, 1.0f, 0xFFFFFFFF, 1, 1, 1, 1.0f, 0xFFFFFFFF, FxEffect.Material.EMISSIVE, 1.0f);
        }
        assertEquals(3, recorder.pieces);
        assertEquals(2, budget.dropped());
        assertTrue(budget.spent() && !budget.accepts(FxEffect.Material.EMISSIVE));
        budget.start(recorder, 10);
        assertTrue(budget.accepts(FxEffect.Material.EMISSIVE) && budget.written() == 0);
    }

    @Test
    void thePhasesFollowEachOtherAndMoveWithTheStrike() {
        PhaseClock clock = new PhaseClock(10, 20, 40, 60, 100);
        assertEquals(PhaseClock.Phase.APPEAR, clock.at(0.0));
        assertEquals(PhaseClock.Phase.FORM, clock.at(10.0));
        assertEquals(PhaseClock.Phase.ACTIVE, clock.at(39.9));
        assertEquals(PhaseClock.Phase.IMPACT, clock.at(40.0));
        assertEquals(PhaseClock.Phase.FADE, clock.at(60.0));
        assertEquals(PhaseClock.Phase.APPEAR, clock.at(Double.NaN));
        assertEquals(0.5, clock.share(PhaseClock.Phase.FORM, 15.0), 1.0e-9);
        assertEquals(1.0, clock.presence(59.0), 1.0e-9);
        assertEquals(0.0, clock.presence(100.0), 1.0e-9);
        PhaseClock early = clock.withImpact(30);
        assertEquals(30, early.impact());
        assertEquals(50, early.fade());
        assertEquals(90, early.end());
        PhaseClock never = new PhaseClock(50, 10, 5, 0, 0);
        assertTrue(never.form() <= never.active() && never.active() <= never.impact() && never.impact() <= never.fade()
                && never.fade() < never.end(), "kept in order");
        assertTrue(clock.reached(PhaseClock.Phase.IMPACT, 41.0) && !clock.reached(PhaseClock.Phase.IMPACT, 39.0));
    }

    @Test
    void layersStaySeeThroughAndSensible() {
        LayerSpec opaque = new LayerSpec(Float.NaN, -1.0f, Float.POSITIVE_INFINITY, 5.0f, -2.0f, 0xFF123456, 0.0f,
                -4.0f);
        assertTrue(opaque.alpha() <= LayerSpec.MAX_ALPHA);
        assertTrue(opaque.seconds() > 0.0f && opaque.scale() > 0.0f && opaque.radius() > 0.0f);
        assertEquals(0.0f, opaque.speed(), 0.0f);
        assertEquals(0.0f, opaque.childRate(), 0.0f);
        assertEquals(0, opaque.children(10.0, ExpansionDetail.FULL));
        LayerSpec drops = new LayerSpec(1.0f, 1.0f, 0.0f, 0.5f, 1.0f, 0xFFFFFFFF, 1.0f, 2.0f);
        assertEquals(20, drops.children(10.0, ExpansionDetail.FULL));
        assertTrue(drops.children(10.0, ExpansionDetail.of(FxQuality.LOW, 0.25f, 100.0, 160.0)) >= 1);
        assertTrue((drops.color(ExpansionDetail.FULL, 1.0f) >>> 24) <= 0.5f * 255 + 1);
    }

    @Test
    void theSoapSheenWrapsAndWaterDarkensWithDepth() {
        assertEquals(Colors.soap(0.2), Colors.soap(1.2));
        assertEquals(Colors.soap(0.0), Colors.soap(Double.NaN));
        assertEquals(0xFF, Colors.soap(0.37) >>> 24);
        int deep = Colors.water(0.0f);
        int foam = Colors.water(1.0f);
        assertTrue(brightness(foam) > brightness(deep));
        assertTrue(brightness(Colors.abyss(0.0f)) < brightness(Colors.abyss(1.0f)));
        assertEquals(0, Colors.alpha(0xFFFFFFFF, Float.NaN) >>> 24);
    }

    private static int brightness(int argb) {
        return ((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF);
    }

    /** Counts every piece. */
    static final class Recorder implements FxGeometry.Writer {
        int pieces;

        @Override
        public boolean accepts(FxEffect.Material material) {
            return true;
        }

        @Override
        public void segment(double ax, double ay, double az, float widthA, int colorA, double bx, double by,
                            double bz, float widthB, int colorB, FxEffect.Material material, float glow) {
            pieces++;
        }

        @Override
        public void glow(double x, double y, double z, float size, int color, FxEffect.Material material,
                         float glow) {
            pieces++;
        }

        @Override
        public void bubble(double x, double y, double z, float size, int color, float seed) {
            pieces++;
        }
    }
}
