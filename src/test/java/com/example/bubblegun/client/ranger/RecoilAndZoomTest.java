package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Smoothed;
import com.example.bubblegun.client.ranger.logic.ZoomMath;
import com.example.bubblegun.ranger.core.RangerSpecs;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Recoil springs per kind of weapon, the aim's smoothing and the lens zoom. */
class RecoilAndZoomTest {

    private static final float EPSILON = 1.0e-4f;

    /** The highest muzzle lift and the ticks until it settles after one kick. */
    private static float[] kickOnce(RecoilSprings.Feel feel) {
        RecoilSprings springs = new RecoilSprings(feel);
        springs.kick(1.0f, 0.0f);
        float peak = 0.0f;
        float lowest = 0.0f;
        int settled = -1;
        for (int tick = 0; tick < 200; tick++) {
            springs.step();
            float pitch = springs.weapon(1.0f).pitch();
            peak = Math.max(peak, pitch);
            lowest = Math.min(lowest, pitch);
            if (settled < 0 && tick > 2 && springs.resting()) {
                settled = tick;
            }
        }
        return new float[] {peak, settled, lowest};
    }

    @Test
    void aKickPeaksAtItsAmplitudeAndSettles() {
        for (WeaponCategory category : WeaponCategory.values()) {
            RecoilSprings.Feel feel = RecoilSprings.Feel.of(category);
            float[] result = kickOnce(feel);
            assertEquals(feel.pitch(), result[0], feel.pitch() * 0.01f, category + " peak");
            assertTrue(result[1] > 0, category + " settles");
        }
    }

    @Test
    void eachKindHasItsOwnCharacter() {
        float[] bow = kickOnce(RecoilSprings.Feel.of(WeaponCategory.BOW));
        float[] pistol = kickOnce(RecoilSprings.Feel.of(WeaponCategory.PISTOL));
        float[] sniper = kickOnce(RecoilSprings.Feel.of(WeaponCategory.SNIPER));
        assertTrue(bow[2] < -RecoilSprings.Feel.of(WeaponCategory.BOW).pitch() * 0.1f, "a bow swings past rest");
        assertTrue(sniper[1] > pistol[1], "a sniper rifle takes longer to come back than a pistol");
        assertTrue(RecoilSprings.Feel.of(WeaponCategory.SNIPER).pitch()
                > RecoilSprings.Feel.of(WeaponCategory.RIFLE).pitch(), "and kicks harder");
        assertTrue(RecoilSprings.Feel.of(WeaponCategory.BOW).back() < 0.0f, "a bow is thrown forward");
    }

    @Test
    void rapidKicksStackButStayWithinTheirLimit() {
        RecoilSprings springs = new RecoilSprings(RecoilSprings.Feel.of(WeaponCategory.RIFLE));
        float highest = 0.0f;
        float camera = 0.0f;
        for (int tick = 0; tick < 60; tick++) {
            springs.kick(3.0f, 1.0f);
            springs.step();
            highest = Math.max(highest, springs.weapon(1.0f).pitch());
            camera = Math.max(camera, springs.cameraPitch(1.0f));
        }
        float limit = RecoilSprings.Feel.of(WeaponCategory.RIFLE).pitch() * RecoilSprings.STACK_LIMIT;
        assertTrue(highest <= limit + EPSILON, "held");
        assertTrue(camera <= RecoilSprings.MAX_CAMERA_DEGREES + EPSILON, "the camera stays within its limit");
        RecoilSprings heavy = new RecoilSprings(RecoilSprings.Feel.of(WeaponCategory.SNIPER).scaled(5.0f));
        heavy.kick(1.0f, 0.0f);
        heavy.step();
        assertTrue(heavy.cameraPitch(1.0f) <= RecoilSprings.MAX_CAMERA_DEGREES + EPSILON, "even a huge kick");
    }

    @Test
    void badKicksDoNothingAndAnotherFeelStartsAtRest() {
        RecoilSprings springs = new RecoilSprings(RecoilSprings.Feel.of(WeaponCategory.PISTOL));
        springs.kick(Float.NaN, 0.0f);
        springs.kick(-1.0f, 0.0f);
        springs.step();
        assertTrue(springs.resting());
        springs.kick(1.0f, Float.NaN);
        springs.step();
        assertFalse(springs.resting());
        assertEquals(0.0f, springs.weapon(1.0f).yaw(), EPSILON);
        springs.configure(RecoilSprings.Feel.of(WeaponCategory.PISTOL));
        assertFalse(springs.resting(), "the same feel keeps swinging");
        springs.configure(RecoilSprings.Feel.of(WeaponCategory.SNIPER));
        assertTrue(springs.resting(), "another feel starts at rest");
        springs.kick(1.0f, 1.0f);
        springs.step();
        springs.reset();
        assertTrue(springs.resting());
    }

    @Test
    void smoothedAmountsMoveAtTheirPaceAndEase() {
        Smoothed aim = new Smoothed();
        aim.step(1.0f, 4);
        assertEquals(0.25f, aim.current(), EPSILON);
        assertEquals(0.125f, aim.linear(0.5f), EPSILON);
        for (int tick = 0; tick < 10; tick++) {
            aim.step(1.0f, 4);
        }
        assertEquals(1.0f, aim.eased(0.3f), EPSILON);
        aim.step(Float.NaN, 0);
        assertEquals(0.0f, aim.current(), EPSILON);
        aim.set(0.5f);
        assertEquals(0.5f, aim.eased(0.0f), EPSILON);
        assertEquals(0.5f, aim.linear(Float.NaN), EPSILON);
    }

    @Test
    void zoomWorksLikeALens() {
        double zoomed = ZoomMath.zoomed(70.0, 2.0f, 1.0f);
        assertEquals(Math.tan(Math.toRadians(35.0)) / 2.0, Math.tan(Math.toRadians(zoomed / 2.0)), 1.0e-9);
        assertEquals(70.0, ZoomMath.zoomed(70.0, 4.0f, 0.0f), 1.0e-9);
        assertEquals(70.0, ZoomMath.zoomed(70.0, 0.5f, 1.0f), 1.0e-9);
        assertTrue(ZoomMath.zoomed(70.0, 4.0f, 0.25f) < 70.0 && ZoomMath.zoomed(70.0, 4.0f, 0.25f) > zoomed,
                "a quarter of 4x (1.75x) is between none and 2x");
        assertEquals(70.0, ZoomMath.zoomed(70.0, Float.NaN, 1.0f), 1.0e-9);
        assertTrue(ZoomMath.zoomed(170.0, 1000.0f, 1.0f) >= ZoomMath.MIN_FOV);
        assertEquals(0.25f, ZoomMath.sensitivity(4.0f, 1.0f), EPSILON);
        assertEquals(1.0f, ZoomMath.sensitivity(4.0f, 0.0f), EPSILON);
    }

    @Test
    void everyWeaponsRecoilKicksAndSettles() {
        for (RangerWeaponSpec spec : RangerSpecs.ALL) {
            RecoilSprings.Feel feel = RecoilSprings.Feel.of(spec.recoil(), spec.category());
            float[] result = kickOnce(feel);
            assertTrue(Float.isFinite(result[0]) && result[0] > 0.0f, spec.id() + " kicks");
            assertTrue(result[1] > 0, spec.id() + " settles");
            assertTrue(feel.cameraPitch() <= RecoilSprings.MAX_CAMERA_DEGREES, spec.id() + " camera within limits");
        }
    }
}
