package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A weapon's shots look and sound weightier with its rarity, and full charges stand out. */
class ShotLooksTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void projectilesGrowLivelierWithRarity() {
        ShotLooks.Motion previous = null;
        for (RangerRarity rarity : RangerRarity.values()) {
            ShotLooks.Motion motion = ShotLooks.motion(ShotLooks.rank(rarity), false, false);
            if (previous != null) {
                assertTrue(motion.scale() > previous.scale(), rarity + " is larger");
                assertTrue(motion.pulse() >= previous.pulse(), rarity + " pulses no less");
                assertTrue(motion.spinDegrees() >= previous.spinDegrees(), rarity + " spins no slower");
            }
            previous = motion;
        }
        ShotLooks.Motion common = ShotLooks.motion(0, false, false);
        assertEquals(0.0f, common.pulse(), "a Common shot is plain");
        assertEquals(0.0f, common.spinDegrees(), "a Common shot does not spin");
        assertFalse(common.bloom(), "a Common shot does not bloom");
        assertTrue(ShotLooks.motion(RangerRarity.RARE.ordinal(), false, false).bloom(), "Rare shots bloom");
        assertTrue(ShotLooks.motion(RangerRarity.EPIC.ordinal(), false, false).spinDegrees() > 0.0f,
                "Epic stand-ins spin");
    }

    @Test
    void ownModelsAnimateThemselvesAndKeepTheirColours() {
        ShotLooks.Motion own = ShotLooks.motion(RangerRarity.EPIC.ordinal(), false, true);
        assertEquals(0.0f, own.spinDegrees(), "the model's own animation turns it");
        assertEquals(0.0f, own.tintShare(), "its texture carries its colours");
        assertTrue(ShotLooks.motion(RangerRarity.MYTHIC.ordinal(), false, true).pulse() > 0.0f, "Mythic pulses");
        assertTrue(ShotLooks.motion(RangerRarity.COMMON.ordinal(), false, false).tintShare() > 0.0f,
                "stand-ins take the weapon's colour");
    }

    @Test
    void fullChargesAreClearlyBigger() {
        for (int rank = 0; rank <= ShotLooks.TOP_RANK; rank++) {
            float normal = ShotLooks.motion(rank, false, false).scale();
            float charged = ShotLooks.motion(rank, true, false).scale();
            assertEquals(normal * ShotLooks.CHARGED_SCALE, charged, EPSILON);
            assertTrue(ShotLooks.motion(rank, true, true).bloom(), "a full charge always blooms");
        }
        assertTrue(ShotLooks.emphasisesCharge(WeaponCategory.BOW, 0));
        assertTrue(ShotLooks.emphasisesCharge(WeaponCategory.CROSSBOW, 0));
        assertTrue(ShotLooks.emphasisesCharge(WeaponCategory.SNIPER, 0));
        assertFalse(ShotLooks.emphasisesCharge(WeaponCategory.RIFLE, RangerRarity.MYTHIC.ordinal()));
        assertTrue(ShotLooks.emphasisesCharge(WeaponCategory.PISTOL, ShotLooks.TOP_RANK), "every Supreme weapon");
        assertTrue(ShotLooks.flashesScreen(ShotLooks.TOP_RANK));
        assertFalse(ShotLooks.flashesScreen(ShotLooks.TOP_RANK - 1));
        assertTrue(ShotLooks.screenStrength(true) > ShotLooks.screenStrength(false));
    }

    @Test
    void pulseAndSpinStayInRange() {
        ShotLooks.Motion motion = ShotLooks.motion(ShotLooks.TOP_RANK, true, false);
        for (int step = 0; step < 200; step++) {
            float seconds = step * 0.013f;
            float size = motion.sizeAt(seconds);
            assertTrue(size >= motion.scale() * (1.0f - motion.pulse()) - EPSILON
                    && size <= motion.scale() * (1.0f + motion.pulse()) + EPSILON, "size at " + seconds);
            float spin = motion.spinAt(seconds);
            assertTrue(spin >= 0.0f && spin < 360.0f, "spin at " + seconds);
        }
        ShotLooks.Motion common = ShotLooks.motion(0, false, false);
        assertEquals(common.scale(), common.sizeAt(1.7f), EPSILON, "without a pulse the size holds");
    }

    @Test
    void rarerWeaponsSoundWeightierAndCritHarder() {
        for (int rank = 1; rank <= ShotLooks.TOP_RANK; rank++) {
            assertTrue(ShotLooks.volume(rank) > ShotLooks.volume(rank - 1), "louder at rank " + rank);
            assertTrue(ShotLooks.critScale(rank) > ShotLooks.critScale(rank - 1), "bigger crit at rank " + rank);
        }
        assertEquals(ShotLooks.volume(ShotLooks.TOP_RANK), ShotLooks.volume(ShotLooks.TOP_RANK + 3), EPSILON,
                "ranks past the top count as the top");
    }

    @Test
    void namesAndTints() {
        assertEquals("muzzle_soapshot", ShotLooks.muzzle("soapshot"));
        assertEquals("trail_soapshot", ShotLooks.trail("soapshot"));
        assertEquals("hit_soapshot", ShotLooks.hit("soapshot"));
        assertEquals("crit_supreme", ShotLooks.crit(RangerRarity.SUPREME));
        assertEquals("shot/soapshot", ShotLooks.model("soapshot"));
        assertEquals("animation.ranger.shot.soapshot.fly", ShotLooks.flyAnimation("soapshot"));
        assertEquals(0xFFFFFFFF, ShotLooks.tint(0x123456, 0.0f));
        assertEquals(0xFF123456, ShotLooks.tint(0x123456, 1.0f));
        assertEquals(0xFF123456, ShotLooks.tint(0xAB123456, 5.0f), "alpha ignored, share clamped");
    }
}
