package com.example.bubblegun.client.geo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

/** Playing, cross-fading and layering animations. */
class AnimationControllerTest {

    private static final float EPSILON = 1.0e-4f;
    private static final float TICK = 0.05f;

    private final GeoModel model = GeoModelParserTest.parse(GeoModelParserTest.model(
            "{\"name\":\"root\"},{\"name\":\"bubble\",\"parent\":\"root\"}"));
    private final int bubble = model.boneIndex("bubble");
    private final AnimationParameters parameters = new AnimationParameters();

    /** An animation holding the bubble turned {@code value} radians about x, of the given loop and length. */
    private static GeoAnimation turn(String name, float value, LoopMode loop, float length) {
        Keyframe key = new Keyframe(0.0f, new float[] {value, 0, 0}, new float[] {value, 0, 0},
                Interpolation.LINEAR);
        return new GeoAnimation(name, length, loop, 1.0f, List.of(new BoneAnimation("bubble",
                new KeyframeTrack(List.of(key)), null, null)));
    }

    /** An animation turning the bubble from 0 to 1 radian over a second. */
    private static GeoAnimation ramp(LoopMode loop) {
        return new GeoAnimation("ramp", 1.0f, loop, 1.0f, List.of(new BoneAnimation("bubble", new KeyframeTrack(
                List.of(new Keyframe(0.0f, new float[3], new float[3], Interpolation.LINEAR),
                        new Keyframe(1.0f, new float[] {1, 0, 0}, new float[] {1, 0, 0}, Interpolation.LINEAR))),
                null, null)));
    }

    private float pose(AnimationController controller, float partial) {
        GeoPose pose = new GeoPose(model.boneCount());
        controller.pose(partial, parameters, pose);
        return pose.rotationX(bubble);
    }

    private void ticks(AnimationController controller, int count) {
        for (int index = 0; index < count; index++) {
            controller.tick(TICK, parameters);
        }
    }

    @Test
    void anUninitialisedControllerGivesTheRestPose() {
        AnimationController controller = new AnimationController(model);
        assertNull(controller.current());
        assertEquals(0.0f, pose(controller, 0.0f), EPSILON);
        controller.stop(1.0f);
        ticks(controller, 3);
        assertEquals(0.0f, pose(controller, 0.0f), EPSILON);
    }

    @Test
    void crossFadesFromOneAnimationToTheNext() {
        AnimationController controller = new AnimationController(model);
        controller.play(turn("a", 1.0f, LoopMode.LOOP, 1.0f), 0.0f);
        assertEquals(1.0f, pose(controller, 0.0f), EPSILON);
        controller.play(turn("b", 3.0f, LoopMode.LOOP, 1.0f), 0.5f);
        assertEquals(1.0f, pose(controller, 0.0f), EPSILON);
        ticks(controller, 5);
        // Half way through the fade: smoothstep(0.5) = 0.5.
        assertEquals(2.0f, pose(controller, 0.0f), EPSILON);
        ticks(controller, 5);
        assertEquals(3.0f, pose(controller, 0.0f), EPSILON);
        ticks(controller, 20);
        assertEquals(3.0f, pose(controller, 0.0f), EPSILON);
    }

    @Test
    void replayingTheSameAnimationDoesNotRestartIt() {
        AnimationController controller = new AnimationController(model);
        GeoAnimation ramp = ramp(LoopMode.HOLD_ON_LAST_FRAME);
        controller.play(ramp, 0.0f);
        ticks(controller, 10);
        controller.play(ramp, 0.3f);
        assertSame(ramp, controller.current());
        assertEquals(0.5f, pose(controller, 0.0f), EPSILON);
    }

    @Test
    void loopsHoldsAndEnds() {
        AnimationController looping = new AnimationController(model);
        looping.play(ramp(LoopMode.LOOP), 0.0f);
        ticks(looping, 25);
        assertEquals(0.25f, pose(looping, 0.0f), EPSILON);
        AnimationController holding = new AnimationController(model);
        holding.play(ramp(LoopMode.HOLD_ON_LAST_FRAME), 0.0f);
        ticks(holding, 40);
        assertEquals(1.0f, pose(holding, 0.0f), EPSILON);
        AnimationController once = new AnimationController(model);
        once.play(ramp(LoopMode.ONCE), 0.0f);
        ticks(once, 20);
        assertNull(once.current());
        ticks(once, 10);
        assertEquals(0.0f, pose(once, 0.0f), EPSILON);
    }

    @Test
    void partialTicksMoveSmoothlyAndPausedTimeStandsStill() {
        AnimationController controller = new AnimationController(model);
        controller.play(ramp(LoopMode.HOLD_ON_LAST_FRAME), 0.0f);
        ticks(controller, 4);
        assertEquals(0.2f, pose(controller, 0.0f), EPSILON);
        assertEquals(0.225f, pose(controller, TICK * 0.5f), EPSILON);
        controller.tick(0.0f, parameters);
        controller.tick(Float.NaN, parameters);
        controller.tick(-1.0f, parameters);
        assertEquals(0.2f, pose(controller, 0.0f), EPSILON);
        assertEquals(0.2f, pose(controller, Float.NaN), EPSILON);
    }

    @Test
    void additiveLayersAddOnTopWithAWeightFromAParameter() {
        AnimationController controller = new AnimationController(model);
        controller.play(turn("idle", 1.0f, LoopMode.LOOP, 1.0f), 0.0f);
        controller.layer("recoil").play(turn("recoil", 0.5f, LoopMode.LOOP, 1.0f)).weightFrom(
                GeoParameter.MOVE_SPEED, 0.25f, 0.0f);
        assertEquals(1.0f, pose(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.MOVE_SPEED, 2.0f);
        assertEquals(1.25f, pose(controller, 0.0f), EPSILON);
        parameters.set(GeoParameter.MOVE_SPEED, 100.0f);
        assertEquals(1.5f, pose(controller, 0.0f), EPSILON);
        controller.layer("recoil").stop();
        assertEquals(1.0f, pose(controller, 0.0f), EPSILON);
    }

    @Test
    void skipsBonesTheModelLacks() {
        AnimationController controller = new AnimationController(model);
        GeoAnimation stray = new GeoAnimation("stray", 1.0f, LoopMode.LOOP, 1.0f, List.of(new BoneAnimation(
                "tail", new KeyframeTrack(List.of(new Keyframe(0.0f, new float[] {1, 1, 1}, new float[] {1, 1, 1},
                Interpolation.LINEAR))), null, null)));
        controller.play(stray, 0.0f);
        assertEquals(0.0f, pose(controller, 0.0f), EPSILON);
        assertEquals(List.of("tail"), AnimationController.missingBones(model, stray));
        assertThrows(IllegalArgumentException.class, () -> controller.pose(0.0f, parameters, new GeoPose(5)));
    }

    @Test
    void anEmptyAnimationPlaysAsTheRestPose() {
        AnimationController controller = new AnimationController(model);
        controller.play(new GeoAnimation("empty", 0.0f, LoopMode.LOOP, 1.0f, List.of()), 0.2f);
        ticks(controller, 10);
        assertEquals(0.0f, pose(controller, 0.0f), EPSILON);
        assertTrue(new GeoPose(0).size() == 0);
    }
}
