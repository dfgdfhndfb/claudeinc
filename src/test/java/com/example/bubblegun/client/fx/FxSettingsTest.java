package com.example.bubblegun.client.fx;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/** Settings files and quality presets: round trips, broken values, distance thinning. */
class FxSettingsTest {

    private static final float EPSILON = 1.0e-5f;

    @Test
    void settingsSurviveARoundTrip() {
        FxSettings settings = new FxSettings(FxQuality.LOW, false, true, true, false, true, false);
        List<String> problems = new ArrayList<>();
        assertEquals(settings, FxSettings.read(new StringReader(settings.toJson()), problems::add));
        assertTrue(problems.isEmpty());
    }

    @Test
    void brokenValuesKeepTheirDefaultsAndAreReported() {
        List<String> problems = new ArrayList<>();
        FxSettings settings = FxSettings.read(new StringReader(
                "{\"quality\": \"insane\", \"bloom\": \"no\", \"shake\": false, \"unknown\": 1}"), problems::add);
        assertEquals(FxQuality.HIGH, settings.quality());
        assertTrue(settings.bloom());
        assertFalse(settings.shake());
        assertEquals(2, problems.size());
    }

    @Test
    void aFileThatIsNotJsonGivesTheDefaults() {
        List<String> problems = new ArrayList<>();
        assertEquals(FxSettings.DEFAULT, FxSettings.read(new StringReader("{{{"), problems::add));
        assertEquals(FxSettings.DEFAULT, FxSettings.read(new StringReader("[]"), problems::add));
        assertEquals(2, problems.size());
    }

    @Test
    void distortionNeedsBothTheSwitchAndTheQuality() {
        assertTrue(FxSettings.DEFAULT.distortionActive());
        assertFalse(FxSettings.DEFAULT.withQuality(FxQuality.LOW).distortionActive());
    }

    @Test
    void particlesThinOutWithDistance() {
        FxQuality quality = FxQuality.HIGH;
        assertEquals(1.0f, quality.emitScale(0.0f), EPSILON);
        assertEquals(1.0f, quality.emitScale(quality.range() * 0.5f), EPSILON);
        assertEquals(0.25f, quality.emitScale(quality.range()), EPSILON);
        assertEquals(0.0f, quality.emitScale(quality.range() + 1.0f), EPSILON);
        assertEquals(0.0f, quality.emitScale(Float.NaN), EPSILON);
        assertEquals(0.4f, FxQuality.LOW.emitScale(1.0f), EPSILON);
    }

    @Test
    void presetsGrowInOrder() {
        FxQuality[] presets = FxQuality.values();
        for (int index = 1; index < presets.length; index++) {
            assertTrue(presets[index].maxParticles() > presets[index - 1].maxParticles());
            assertTrue(presets[index].range() >= presets[index - 1].range());
        }
    }
}
