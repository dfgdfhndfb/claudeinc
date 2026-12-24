package com.example.bubblegun.warrior;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DualFormMasteryTest {
    @Test
    void secondaryTrackIsCappedWithoutBeingErased() {
        assertEquals(15, DualFormMastery.secondaryCap(1));
        assertEquals(14, DualFormMastery.secondaryCap(2));
        assertEquals(13, DualFormMastery.secondaryCap(3));
        assertEquals(3, DualFormMastery.secondaryCap(13));
        assertEquals(2, DualFormMastery.secondaryCap(14));
        assertEquals(2, DualFormMastery.secondaryCap(15));
    }

    @Test
    void xpThresholdsIncreaseWithEachRank() {
        assertEquals(0, DualFormMastery.threshold(0));
        assertEquals(200, DualFormMastery.threshold(1));
        assertEquals(600, DualFormMastery.threshold(2));
        assertEquals(1200, DualFormMastery.threshold(3));
        assertEquals(12000, DualFormMastery.threshold(15));
    }

    @Test
    void rawLevelUsesCumulativeThresholds() {
        assertEquals(0, DualFormMastery.rawLevel(199));
        assertEquals(1, DualFormMastery.rawLevel(200));
        assertEquals(2, DualFormMastery.rawLevel(600));
        assertEquals(3, DualFormMastery.rawLevel(1200));
        assertEquals(15, DualFormMastery.rawLevel(12000));
    }
}
