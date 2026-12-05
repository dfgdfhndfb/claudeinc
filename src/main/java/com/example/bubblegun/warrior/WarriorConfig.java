package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.visual.VisualConfig;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Settings of the warrior weapons, read from {@code config/bubblegun-warrior.json} (written with the defaults if
 * missing; a broken file is reported and the defaults are used).
 *
 * <ul>
 *   <li>{@code effects}: how lavish the weapons' particle effects are: {@code normal}, {@code high} or
 *       {@code max}. The effects stay readable at every level; higher ones only add particles.</li>
 *   <li>{@code cameraShake}: how strongly heavy blows shake the camera, 0 (off) to 2.</li>
 * </ul>
 */
public final class WarriorConfig {

    /** Particle effect levels. */
    public enum Effects {
        NORMAL(1.0f), HIGH(1.6f), MAX(2.4f);

        private final float multiplier;

        Effects(float multiplier) {
            this.multiplier = multiplier;
        }

        /** How many times the normal number of particles to spawn. */
        public float multiplier() {
            return multiplier;
        }
    }

    private static final String FILE_NAME = "bubblegun-warrior.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final float MAX_CAMERA_SHAKE = 2.0f;

    private static WarriorConfig current = new WarriorConfig();

    private String effects = "normal";
    private float cameraShake = 1.0f;

    /** The values in force. */
    public static WarriorConfig get() {
        return current;
    }

    /** The particle effect level (an unknown name falls back to normal). */
    public Effects effects() {
        try {
            return Effects.valueOf(effects.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Effects.NORMAL;
        }
    }

    /**
     * A particle count scaled by the effect level and by the mod's visual intensity ({@link VisualConfig}), at
     * least 1 for a positive base.
     */
    public int particles(int base) {
        return base <= 0 ? 0 : VisualConfig.get().count(Math.max(1, Math.round(base * effects().multiplier())));
    }

    /** Camera shake strength multiplier, 0..2. */
    public float cameraShake() {
        return Math.max(0.0f, Math.min(MAX_CAMERA_SHAKE, cameraShake));
    }

    /** Loads the config file, writing the defaults if there is none. Call once at startup. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        WarriorConfig loaded = new WarriorConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                WarriorConfig parsed = GSON.fromJson(reader, WarriorConfig.class);
                if (parsed != null) {
                    loaded = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default warrior settings", file, exception);
            }
        }
        if (loaded.effects == null) {
            loaded.effects = "normal";
        }
        current = loaded;
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(loaded, writer);
            }
        } catch (IOException exception) {
            BubbleGunMod.LOGGER.warn("Could not write {}", file, exception);
        }
    }
}
