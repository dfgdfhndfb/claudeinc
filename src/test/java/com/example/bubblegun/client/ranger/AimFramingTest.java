package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.GeoLayerConfig;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoModelParser;
import com.example.bubblegun.client.ranger.logic.ArmRig;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.client.ranger.logic.WeaponShape;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How an aimed weapon is framed: the sight line laid over everything in front of the eye, a stock passing under
 * the camera, a bow beside the line it shoots along with its drawing hand out of view, and every shipped weapon
 * ending up in front of the camera with its sights on the crosshair.
 */
class AimFramingTest {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final float EPSILON = 1.0e-4f;
    private static final Path GEO = Path.of("src/main/resources/assets/bubblegun/geo/ranger");

    /**
     * A test rifle: a receiver 3 pixels high from 10 ahead of the grip to 4 behind it, a stock 5 high from 4 to 10
     * behind, and a cheek rest 8 high from 9 to 12 behind; the muzzle 10 ahead, 2 up.
     */
    private static final String RIFLE = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":"
            + "{\"identifier\":\"geometry.test\",\"texture_width\":64,\"texture_height\":64},\"bones\":["
            + "{\"name\":\"root\",\"pivot\":[0,0,0],\"cubes\":["
            + "{\"origin\":[-1,0,-10],\"size\":[2,3,14],\"uv\":[0,0]},"
            + "{\"origin\":[-1,-2,4],\"size\":[2,7,6],\"uv\":[0,0]},"
            + "{\"origin\":[-1,5,9],\"size\":[2,3,3],\"uv\":[0,0]}]},"
            + "{\"name\":\"muzzle\",\"parent\":\"root\",\"pivot\":[0,2,-10]},"
            + "{\"name\":\"grip_l\",\"parent\":\"root\",\"pivot\":[0,1,-6]}]}]}";

    private static GeoModel parse(String json) {
        List<String> warnings = new ArrayList<>();
        GeoModel model = GeoModelParser.parse("test.geo.json", new StringReader(json), Map.of(), warnings::add);
        assertTrue(warnings.isEmpty(), warnings.toString());
        return model;
    }

    private static GeoModel shipped(String id) throws IOException {
        Path geo = GEO.resolve(id + ".geo.json");
        Path layers = GEO.resolve(id + ".layers.json");
        List<String> warnings = new ArrayList<>();
        GeoLayerConfig config = GeoLayerConfig.NONE;
        if (Files.exists(layers)) {
            try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
                config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warnings::add);
            }
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            GeoModel model = GeoModelParser.parse(geo.toString(), reader, config, warnings::add);
            assertTrue(warnings.isEmpty(), id + ": " + warnings);
            return model;
        }
    }

    private static Placement aimed(HoldStyle style, WeaponShape shape) {
        return WeaponPoseSolver.solve(new WeaponPoseSolver.Input(style, shape.sight(style), shape.center(), false,
                1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, RecoilSprings.Offset.NONE, -1.0f));
    }

    @Test
    void theShapeReadsAnchorsAndTheTopOutline() {
        WeaponShape shape = WeaponShape.of(parse(RIFLE));
        assertEquals(-10.0f * PIXEL, shape.muzzle().z(), EPSILON);
        assertEquals(2.0f * PIXEL, shape.muzzle().y(), EPSILON);
        assertNotNull(shape.gripLeft());
        assertNull(shape.scopeEye());
        assertEquals(3.0f * PIXEL, shape.topAhead(0.0f), EPSILON, "only the receiver is ahead of the grip");
        assertEquals(5.0f * PIXEL, shape.topAhead(6.0f * PIXEL), EPSILON, "then the stock");
        assertEquals(8.0f * PIXEL, shape.topAhead(1.0f), EPSILON, "then the cheek rest");
        assertEquals(0.0f, shape.topAhead(-1.0f), EPSILON, "nothing ahead of the muzzle");
        assertEquals(0.0f, WeaponShape.FALLBACK.topAhead(1.0f), EPSILON);
    }

    @Test
    void aimedTheEyeLooksOverEverythingInFrontOfItAndTheStockPassesUnder() {
        HoldStyle style = HoldStyle.RIFLE;
        WeaponShape shape = WeaponShape.of(parse(RIFLE));
        float reach = (style.eyeDistance() - WeaponShape.EYE_CLEARANCE) / style.scale();
        assertTrue(reach > 4.0f * PIXEL && reach < 9.0f * PIXEL, "the test model's stock is in reach: " + reach);
        assertEquals(5.0f * PIXEL, shape.sight(style).y(), EPSILON, "over the stock, not the cheek rest");
        Placement placement = aimed(style, shape);
        Vec3 stockTop = placement.apply(new Vec3(0.0f, 5.0f * PIXEL, 4.0f * PIXEL));
        assertEquals(-style.eyeHeight(), stockTop.y(), 1.0e-3f, "the stock's top is just under the crosshair");
        Vec3 butt = placement.apply(new Vec3(0.0f, 0.0f, 10.0f * PIXEL));
        assertTrue(butt.z() > -WeaponShape.EYE_CLEARANCE, "the butt reaches back past the eye: " + butt);
        assertTrue(placement.apply(shape.muzzle()).z() < -0.3f, "the muzzle is well ahead");
    }

    @Test
    void aBowIsAimedAlongItsArrowBesideTheCrosshairAndItsDrawingHandLeaves() {
        HoldStyle style = HoldStyle.BOW;
        assertTrue(style.sightAlongShot());
        WeaponShape shape = WeaponShape.of(parse(RIFLE));
        assertEquals(shape.muzzle().y(), shape.sight(style).y(), EPSILON);
        Vec3 arrow = aimed(style, shape).apply(shape.sight(style));
        assertEquals(style.aimSide(), arrow.x(), 1.0e-3f, "the arrow line is beside the crosshair");
        assertEquals(1.0f, style.offHand().amount(0.0f), EPSILON, "on the string at the hip");
        assertEquals(0.0f, style.offHand().amount(1.0f), EPSILON, "at the cheek when aimed");
        assertNull(ArmRig.place(false, arrow, new Vec3(0.0f, 0.0f, -0.3f), style.offHand().amount(1.0f)).off(),
                "no drawing hand in view when aimed");
    }

    @Test
    void offHandsFollowTheirMode() {
        assertEquals(1.0f, HoldStyle.OffHand.ALWAYS.amount(0.0f), EPSILON);
        assertEquals(0.25f, HoldStyle.OffHand.WHEN_AIMED.amount(0.25f), EPSILON);
        assertEquals(0.0f, HoldStyle.OffHand.WHEN_AIMED.amount(Float.NaN), EPSILON);
        assertEquals(1.0f, HoldStyle.OffHand.AT_THE_HIP.amount(-3.0f), EPSILON);
        assertEquals(HoldStyle.OffHand.ALWAYS, HoldStyle.RIFLE.offHand());
        assertEquals(HoldStyle.OffHand.WHEN_AIMED, HoldStyle.PISTOL.offHand());
    }

    @Test
    void theArmsHoldTheirGripsOnEitherSide() {
        Vec3 grip = new Vec3(0.1f, -0.2f, -0.4f);
        Vec3 fore = new Vec3(0.05f, -0.15f, -0.7f);
        for (boolean mirrored : new boolean[] {false, true}) {
            ArmRig.Arms arms = ArmRig.place(mirrored, grip, fore, 1.0f);
            assertEquals(!mirrored, arms.mainRight());
            assertTrue(arms.main().apply(ArmRig.hand(arms.mainRight())).subtract(grip).length() < 1.0e-3f,
                    "main hand on the grip");
            assertNotNull(arms.off());
            assertTrue(arms.off().apply(ArmRig.hand(!arms.mainRight())).subtract(fore).length() < 1.0e-3f,
                    "off hand on the fore-end");
        }
        assertNull(ArmRig.place(false, grip, null, 1.0f).off(), "one grip, one arm");
        assertNull(ArmRig.place(false, grip, fore, 0.0f).off(), "an off hand on its way is not drawn yet");
    }

    @Test
    void everyShippedWeaponAimsWithItsSightsOnTheCrosshairInFrontOfTheCamera() throws IOException {
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            HoldStyle style = HoldStyle.of(entry.category());
            WeaponShape shape = WeaponShape.of(shipped(entry.id()));
            Placement placement = aimed(style, shape);
            Vec3 sight = placement.apply(shape.sight(style));
            assertTrue(Math.abs(sight.x() - style.aimSide()) < 1.0e-3f
                    && Math.abs(sight.y() + style.eyeHeight()) < 1.0e-3f, entry.id() + " sight " + sight);
            Vec3 grip = placement.apply(Vec3.ZERO);
            Vec3 muzzle = placement.apply(shape.muzzle());
            assertTrue(grip.z() < -0.15f, entry.id() + " grip in front of the camera: " + grip);
            assertTrue(muzzle.z() < grip.z(), entry.id() + " muzzle ahead of the grip");
            assertTrue(muzzle.y() <= 0.02f, entry.id() + " muzzle not above the crosshair: " + muzzle);
            assertTrue(shape.sight(style).y() >= 0.0f && shape.sight(style).y() < 0.75f,
                    entry.id() + " sight height " + shape.sight(style).y());
        }
    }
}
