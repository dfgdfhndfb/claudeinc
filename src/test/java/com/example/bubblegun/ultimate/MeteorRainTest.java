package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.MeteorRain;
import com.example.bubblegun.ultimate.core.MeteorRain.Meteor;
import com.example.bubblegun.ultimate.core.MeteorRain.Size;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Heaven's Drop's meteor waves: sizes, density, timing, aim and chain reactions. */
class MeteorRainTest {

    private static final Point CENTRE = new Point(100.0, 64.0, -50.0);
    private static final int WARNING = 32;
    private static final MeteorRain.Settings SETTINGS = new MeteorRain.Settings(10, 4, 1, 1, 2.0, 3.5, 6.0, 3.0,
            WARNING, 18.0, 256);

    private static List<Meteor> wave(int wave, List<Point> foes) {
        return MeteorRain.wave(42L, wave, 4, 100, 32, CENTRE, foes, SETTINGS);
    }

    private static Map<Size, Integer> sizes(List<Meteor> meteors, boolean followUps) {
        Map<Size, Integer> counts = new HashMap<>();
        for (Meteor meteor : meteors) {
            if (meteor.followUp() == followUps) {
                counts.merge(meteor.size(), 1, Integer::sum);
            }
        }
        return counts;
    }

    @Test
    void wavesSwellAndBringBiggerMeteorsLater() {
        assertEquals(8, MeteorRain.count(10, 0, 4));
        assertEquals(13, MeteorRain.count(10, 3, 4));
        assertEquals(10, MeteorRain.count(10, 0, 1));
        assertEquals(1, MeteorRain.count(1, 0, 4), "never rounds a wanted kind away");
        assertEquals(0, MeteorRain.count(0, 3, 4));
        assertEquals(1, MeteorRain.firstLargeWave(4));
        assertEquals(2, MeteorRain.firstSpecialWave(4));
        assertEquals(0, MeteorRain.firstLargeWave(1));
        assertEquals(0, MeteorRain.firstSpecialWave(1));
        assertEquals(1, MeteorRain.firstSpecialWave(2));

        Map<Size, Integer> first = sizes(wave(0, List.of()), false);
        assertEquals(8, first.getOrDefault(Size.SMALL, 0).intValue());
        assertEquals(3, first.getOrDefault(Size.MEDIUM, 0).intValue());
        assertFalse(first.containsKey(Size.LARGE));
        assertFalse(first.containsKey(Size.SPECIAL));
        Map<Size, Integer> last = sizes(wave(3, List.of()), false);
        assertEquals(1, last.getOrDefault(Size.LARGE, 0).intValue());
        assertEquals(1, last.getOrDefault(Size.SPECIAL, 0).intValue());
    }

    @Test
    void meteorsFallInTimeAndLargeOnesWarnLongEnough() {
        List<Meteor> meteors = wave(3, List.of());
        Map<Integer, Integer> perTick = new HashMap<>();
        int previous = Integer.MIN_VALUE;
        for (Meteor meteor : meteors) {
            assertTrue(meteor.spawnTick() >= 100, "never before the wave");
            assertTrue(meteor.impactTick() > meteor.spawnTick());
            assertTrue(meteor.impactTick() >= previous, "in the order they land");
            previous = meteor.impactTick();
            assertTrue(perTick.merge(meteor.impactTick(), 1, Integer::sum) <= MeteorRain.MAX_IMPACTS_PER_TICK);
            assertTrue(meteor.variant() >= 0 && meteor.variant() < MeteorRain.VARIANTS);
            if (!meteor.followUp()) {
                assertTrue(meteor.spawnTick() < 100 + 32, "appears within the wave");
                assertTrue(meteor.impactTick() - meteor.spawnTick() >= MeteorRain.fallTicks(meteor.size(), WARNING));
            }
            if (meteor.size() == Size.LARGE) {
                assertTrue(meteor.impactTick() - meteor.spawnTick() >= WARNING, "dodgeable");
                assertEquals(6.0, meteor.radius(), 1.0e-9);
            }
            double reach = Math.hypot(meteor.x() - CENTRE.x(), meteor.z() - CENTRE.z());
            assertTrue(reach <= 18.0 + MeteorRain.FOLLOW_UP_MAX_REACH + 1.0e-9, "in the area");
        }
        assertEquals(MeteorRain.LARGE_FALL_TICKS, MeteorRain.fallTicks(Size.LARGE, 10));
        assertEquals(80, MeteorRain.fallTicks(Size.LARGE, 80));
    }

    @Test
    void specialCoresSetOffAChainNearby() {
        List<Meteor> meteors = wave(2, List.of());
        Meteor special = null;
        for (Meteor meteor : meteors) {
            if (meteor.size() == Size.SPECIAL) {
                special = meteor;
            }
        }
        assertTrue(special != null, "a special core from the third wave");
        int followUps = 0;
        for (Meteor meteor : meteors) {
            if (meteor.followUp()) {
                followUps++;
                assertEquals(Size.SMALL, meteor.size());
                assertEquals(special.impactTick(), meteor.spawnTick(), "they spring from its impact");
                assertTrue(meteor.impactTick() > special.impactTick());
                double reach = Math.hypot(meteor.x() - special.x(), meteor.z() - special.z());
                assertTrue(reach >= MeteorRain.FOLLOW_UP_MIN_REACH - 1.0e-9
                        && reach <= MeteorRain.FOLLOW_UP_MAX_REACH + 1.0e-9);
                assertEquals(3.0 * MeteorRain.FOLLOW_UP_RADIUS_SHARE, meteor.radius(), 1.0e-9);
            }
        }
        assertTrue(followUps >= MeteorRain.MIN_FOLLOW_UPS && followUps <= MeteorRain.MIN_FOLLOW_UPS + 1);
    }

    @Test
    void partOfEachSizeIsAimedAtFoes() {
        List<Point> foes = List.of(new Point(105.0, 64.0, -50.0), new Point(95.0, 64.0, -45.0));
        List<Meteor> meteors = wave(3, foes);
        int aimed = 0;
        for (Meteor meteor : meteors) {
            if (meteor.atFoe() && !meteor.followUp()) {
                aimed++;
                double nearest = Double.MAX_VALUE;
                for (Point foe : foes) {
                    nearest = Math.min(nearest, Math.hypot(meteor.x() - foe.x(), meteor.z() - foe.z()));
                }
                assertTrue(nearest <= MeteorRain.FOE_JITTER + 1.0e-9);
            }
        }
        int total = sizes(meteors, false).values().stream().mapToInt(Integer::intValue).sum();
        assertTrue(aimed > 0 && aimed < total, "some at foes, the rest anywhere: " + aimed + " of " + total);
        assertEquals(0, wave(3, List.of()).stream().filter(Meteor::atFoe).count());
    }

    @Test
    void theSameWaveForTheSameNumbersAndNeverTooMany() {
        assertEquals(wave(1, List.of()), wave(1, List.of()));
        MeteorRain.Settings tight = new MeteorRain.Settings(40, 20, 6, 6, 2.0, 3.5, 6.0, 3.0, WARNING, 18.0, 30);
        assertEquals(30, MeteorRain.wave(1L, 3, 4, 0, 32, CENTRE, List.of(), tight).size());
        MeteorRain.Settings none = new MeteorRain.Settings(0, 0, 0, 0, 2.0, 3.5, 6.0, 3.0, WARNING, 18.0, 256);
        assertTrue(MeteorRain.wave(1L, 3, 4, 0, 32, CENTRE, List.of(), none).isEmpty());
    }
}
