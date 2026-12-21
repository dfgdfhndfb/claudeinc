package com.example.bubblegun.ultimate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Reading the ultimates' config file, old versions included. */
class UltimateConfigTest {

    @Test
    void cooldownsAreAMinuteAndThreeQuarters() {
        UltimateConfig config = new UltimateConfig().sanitized();
        assertEquals(60, config.apocalypse.cooldownSeconds);
        assertEquals(45, config.singularity.cooldownSeconds);
        assertEquals(UltimateConfig.VERSION, config.version);
    }

    @Test
    void anOldFileWithTheOldDefaultsGetsTheShorterCooldowns() {
        UltimateConfig config = parse("""
                {"apocalypse": {"cooldownSeconds": 180, "damage": 70.0},
                 "singularity": {"cooldownSeconds": 120}}""");
        assertEquals(60, config.apocalypse.cooldownSeconds);
        assertEquals(45, config.singularity.cooldownSeconds);
        assertEquals(70.0f, config.apocalypse.damage, 0.0f, "other values are kept");
        assertEquals(UltimateConfig.VERSION, config.version);
    }

    @Test
    void aCooldownSetByHandIsKept() {
        UltimateConfig config = parse("""
                {"apocalypse": {"cooldownSeconds": 300}, "singularity": {"cooldownSeconds": 10}}""");
        assertEquals(300, config.apocalypse.cooldownSeconds);
        assertEquals(10, config.singularity.cooldownSeconds);
    }

    @Test
    void aCurrentFileIsTakenAsItIs() {
        UltimateConfig config = parse("""
                {"version": 2, "apocalypse": {"cooldownSeconds": 180}, "singularity": {"cooldownSeconds": 120}}""");
        assertEquals(180, config.apocalypse.cooldownSeconds, "set on purpose after the change");
        assertEquals(120, config.singularity.cooldownSeconds);
    }

    @Test
    void missingSectionsGetTheDefaults() {
        UltimateConfig config = parse("{\"maxActive\": 4}");
        assertEquals(4, config.maxActive);
        assertEquals(60, config.apocalypse.cooldownSeconds);
        assertEquals(45, config.singularity.cooldownSeconds);
    }

    private static UltimateConfig parse(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return UltimateConfig.parse(object).sanitized();
    }
}
