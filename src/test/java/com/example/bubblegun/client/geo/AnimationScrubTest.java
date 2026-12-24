package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

/** Layers shown at an explicit moment or at a moment following a parameter (a bow's draw, a charge). */
class AnimationScrubTest {

    private static final float EPSILON = 1.0e-4f;
    private static final float TICK = 0.05f;

    private final GeoModel model = GeoModelParserTest.parse(GeoModelParserTest.model(
            "{\"name\":\"root\"},{\"name\":\"string\",\"parent\":\"root\"}"));
    private final int string = model.boneIndex("string");
    private final AnimationParameters parameters = new AnimationParameters();

    /** The string pulled back from 0 to {@code end} pixels along z over {@code length} seconds. */
    private static GeoAnimation pull(LoopMode loop, float length, float end) {
        return new GeoAnimation("draw", length, loop, 1.0f, List.of(new BoneAnimation("string", null,
                new KeyframeTrack(List.of(
                        new Keyframe(0.0f, new float[3], new float[3], Interpolation.LINEAR),
                        new Keyframe(length, new float[] {0, 0, end}, new float[] {0, 0, end},
                                Interpolation.LINEAR))),
                null)));
    }

    private float pulled(AnimationController controller, float partial) {
        GeoPose pose = new GeoPose(model.boneCount());
        controller.pose(partial, parameters, pose);
        return pose.positionZ(string);
    }

    private void ticks(AnimationController controller, int count) {
        for (int index = 0; index < count; index++) {
            controller.tick(TICK, parameters);
        }
    }

    @Test
    void aLayerFollowsAParameterFrameByFrame() {
        AnimationController controller = new AnimationController(model);
        controller.layer("draw").play(pull(LoopMode.HOLD_ON_LAST_FRAME, 1.0f, 4.0f))
                .timeFrom(GeoParameter.DRAW, 1.0f);
        assertTrue(controller.layer("draw").scrubbed());
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.DRAW, 0.25f);
        assertEquals(1.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.DRAW, 0.75f);
        // The partial tick does not move a scrubbed layer: only the parameter does.
        assertEquals(3.0f, pulled(controller, TICK * 0.5f), EPSILON);
        parameters.set(GeoParameter.DRAW, 0.5f);
        assertEquals(2.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void theScaleStretchesTheParameterOverTheAnimation() {
        AnimationController controller = new AnimationController(model);
        controller.layer("charge").play(pull(LoopMode.HOLD_ON_LAST_FRAME, 2.0f, 8.0f))
                .timeFrom(GeoParameter.CHARGE, 2.0f);
        parameters.set(GeoParameter.CHARGE, 0.5f);
        assertEquals(4.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.CHARGE, 1.0f);
        assertEquals(8.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void aScrubbedMomentStaysWithinTheAnimation() {
        AnimationController controller = new AnimationController(model);
        controller.layer("draw").play(pull(LoopMode.ONCE, 1.0f, 4.0f)).timeFrom(GeoParameter.DRAW, 1.0f);
        parameters.set(GeoParameter.DRAW, 3.0f);
        assertEquals(4.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.DRAW, -2.0f);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.DRAW, Float.NaN);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        controller.layer("draw").time(Float.POSITIVE_INFINITY);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        controller.layer("draw").timeFrom(GeoParameter.DRAW, Float.NaN);
        parameters.set(GeoParameter.DRAW, 0.5f);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void aLoopingAnimationWrapsRoundButItsLastFrameCanBeShown() {
        AnimationController controller = new AnimationController(model);
        controller.layer("spin").play(pull(LoopMode.LOOP, 1.0f, 4.0f)).time(1.0f);
        assertEquals(4.0f, pulled(controller, 0.0f), EPSILON);
        controller.layer("spin").time(1.25f);
        assertEquals(1.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void aScrubbedOnceOnlyAnimationNeverEndsByItself() {
        AnimationController controller = new AnimationController(model);
        GeoAnimation draw = pull(LoopMode.ONCE, 1.0f, 4.0f);
        controller.layer("draw").play(draw).time(1.0f);
        ticks(controller, 60);
        assertNotNull(controller.layer("draw").animation());
        assertEquals(4.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void handedBackToTheTicksItPlaysOnFromWhereItStood() {
        AnimationController controller = new AnimationController(model);
        GeoAnimation draw = pull(LoopMode.ONCE, 1.0f, 4.0f);
        controller.layer("draw").play(draw).timeFrom(GeoParameter.DRAW, 1.0f);
        parameters.set(GeoParameter.DRAW, 0.5f);
        ticks(controller, 1);
        controller.layer("draw").playing();
        assertFalse(controller.layer("draw").scrubbed());
        assertEquals(2.0f, pulled(controller, 0.0f), EPSILON);
        ticks(controller, 5);
        assertEquals(3.0f, pulled(controller, 0.0f), EPSILON);
        ticks(controller, 10);
        assertNull(controller.layer("draw").animation());
    }

    @Test
    void restartingOrStoppingHandsTheLayerBackToTheTicks() {
        AnimationController controller = new AnimationController(model);
        GeoAnimation draw = pull(LoopMode.HOLD_ON_LAST_FRAME, 1.0f, 4.0f);
        controller.layer("draw").play(draw).time(0.75f);
        controller.layer("draw").restart();
        assertFalse(controller.layer("draw").scrubbed());
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        ticks(controller, 4);
        assertEquals(0.8f, pulled(controller, 0.0f), EPSILON);
        controller.layer("draw").time(0.5f).stop();
        assertFalse(controller.layer("draw").scrubbed());
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void aScrubbedLayerStillTakesItsWeight() {
        AnimationController controller = new AnimationController(model);
        controller.layer("draw").play(pull(LoopMode.HOLD_ON_LAST_FRAME, 1.0f, 4.0f)).time(1.0f)
                .weightFrom(GeoParameter.AIM, 1.0f, 0.0f);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.AIM, 0.5f);
        assertEquals(2.0f, pulled(controller, 0.0f), EPSILON);
    }

    @Test
    void anEmptyAnimationScrubsToItsOnlyFrame() {
        AnimationController controller = new AnimationController(model);
        controller.layer("still").play(new GeoAnimation("still", 0.0f, LoopMode.ONCE, 1.0f, List.of()))
                .time(3.0f);
        ticks(controller, 3);
        assertEquals(0.0f, pulled(controller, 0.0f), EPSILON);
        assertNotNull(controller.layer("still").animation());
    }
}
