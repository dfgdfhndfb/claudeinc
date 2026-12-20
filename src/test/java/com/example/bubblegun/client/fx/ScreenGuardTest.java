package com.example.bubblegun.client.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.client.fx.render.ScreenGuard;
import org.junit.jupiter.api.Test;

/** The guard that keeps flashes and blasts near the camera from washing out the view. */
class ScreenGuardTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void effectsFarFromTheCameraAreUntouched() {
        assertEquals(1.0f, ScreenGuard.near(ScreenGuard.NEAR_DISTANCE), EPSILON);
        assertEquals(1.0f, ScreenGuard.near(40.0f), EPSILON);
    }

    @Test
    void effectsShrinkTowardsTheCameraButNeverVanish() {
        assertEquals(0.5f, ScreenGuard.near(ScreenGuard.NEAR_DISTANCE * 0.5f), EPSILON);
        assertEquals(ScreenGuard.NEAR_KEEP, ScreenGuard.near(0.01f), EPSILON);
        assertEquals(ScreenGuard.NEAR_KEEP, ScreenGuard.near(0.0f), EPSILON);
        assertEquals(ScreenGuard.NEAR_KEEP, ScreenGuard.near(Float.NaN), EPSILON);
    }

    @Test
    void spritesWithinTheAllowedCoverKeepFullOpacity() {
        assertEquals(1.0f, ScreenGuard.cover(1.0f, 10.0f), EPSILON);
        assertEquals(1.0f, ScreenGuard.cover(ScreenGuard.MAX_COVER, 1.0f), EPSILON);
        assertEquals(1.0f, ScreenGuard.cover(0.0f, 0.0f), EPSILON);
    }

    @Test
    void oversizedSpritesKeepTheLightTheyAddRoughlyConstant() {
        // Twice the allowed cover: four times the area, a quarter of the opacity.
        assertEquals(0.25f, ScreenGuard.cover(ScreenGuard.MAX_COVER * 2.0f, 1.0f), EPSILON);
        float big = ScreenGuard.cover(3.0f, 2.0f);
        float bigger = ScreenGuard.cover(3.0f, 1.0f);
        assertTrue(bigger < big, "closer means dimmer");
    }

    @Test
    void aSpriteOnTheCameraKeepsOnlyAHint() {
        assertEquals(ScreenGuard.COVER_KEEP, ScreenGuard.cover(4.0f, 0.0f), EPSILON);
        assertEquals(ScreenGuard.COVER_KEEP, ScreenGuard.cover(4.0f, 0.05f), EPSILON);
    }
}
