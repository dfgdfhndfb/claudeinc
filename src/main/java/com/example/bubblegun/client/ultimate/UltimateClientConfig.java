package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The player's own settings for the ultimates, {@code config/bubblegun-ultimate-client.json}: whether cutscenes
 * play, how strongly the camera reacts, how loud the abilities are and how much of the expansion's ultimates is
 * drawn. The effects' detail follows the mod's effects quality (Low to Ultra, {@code /bubblefx quality}); the
 * intensity ({@code /bubblefx ultimate intensity}) thins the expansion's effects further on top of it.
 */
@Environment(EnvType.CLIENT)
public final class UltimateClientConfig {

    private static final String FILE_NAME = "bubblegun-ultimate-client.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static UltimateClientConfig current = new UltimateClientConfig();

    /** Whether the Bubble Apocalypse cutscene plays for your own casts (off: you watch from your own eyes). */
    public boolean cutscenes = true;
    /** Whether you also watch other players' Bubble Apocalypse as a cutscene when you are near its target. */
    public boolean othersCutscenes = false;
    /** Camera shake, zoom and sway from the ultimates, 0 (off) to 1. */
    public float cameraEffects = 1.0f;
    /** Loudness of the ultimates' sounds, 0 (silent) to 1 (on top of the game's own volume settings). */
    public float volume = 0.85f;
    /** Whether the cutscene hides the hud and adds cinematic bars. */
    public boolean cinematicBars = true;
    /**
     * How much of the expansion's ultimates is drawn, {@value #MIN_INTENSITY} to 1: pieces, particles and the
     * brightness of their layers (every stage stays readable at the lowest).
     */
    public float effectIntensity = 1.0f;

    /** The lowest effect intensity. */
    public static final float MIN_INTENSITY = 0.25f;

    /** The values in force. */
    public static UltimateClientConfig get() {
        return current;
    }

    /** Camera effects strength, 0..1. */
    public float camera() {
        return Float.isFinite(cameraEffects) ? Math.max(0.0f, Math.min(1.0f, cameraEffects)) : 1.0f;
    }

    /** Sound volume, 0..1. */
    public float loudness() {
        return Float.isFinite(volume) ? Math.max(0.0f, Math.min(1.0f, volume)) : 0.85f;
    }

    /** The expansion's effect intensity, {@link #MIN_INTENSITY} to 1. */
    public float intensity() {
        return Float.isFinite(effectIntensity) ? Math.max(MIN_INTENSITY, Math.min(1.0f, effectIntensity)) : 1.0f;
    }

    /** Sets the expansion's effect intensity (clamped) and saves the settings. */
    public static void setIntensity(float intensity) {
        current.effectIntensity = Float.isFinite(intensity) ? Math.max(MIN_INTENSITY, Math.min(1.0f, intensity))
                : 1.0f;
        save();
    }

    /** Loads the file, writing the defaults back if it is missing. Call once at client start. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        UltimateClientConfig loaded = new UltimateClientConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                UltimateClientConfig parsed = GSON.fromJson(reader, UltimateClientConfig.class);
                if (parsed != null) {
                    loaded = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default ultimate settings", file, exception);
            }
        }
        current = loaded;
        save();
    }

    /** Writes the settings in force. */
    public static void save() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(current, writer);
            }
        } catch (IOException exception) {
            BubbleGunMod.LOGGER.warn("Could not write {}", file, exception);
        }
    }
}
