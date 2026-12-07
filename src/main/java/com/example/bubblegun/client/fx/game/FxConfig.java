package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.FxSettings;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads and writes the effect settings, {@code config/bubblegun-fx.json}. */
@Environment(EnvType.CLIENT)
public final class FxConfig {

    private static final String FILE = "bubblegun-fx.json";

    private FxConfig() {
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    /**
     * Reads the settings, writing the defaults if there is no file yet. Never fails: problems are logged and the
     * defaults stand in.
     */
    public static FxSettings load() {
        Path path = path();
        if (!Files.exists(path)) {
            save(FxSettings.DEFAULT);
            return FxSettings.DEFAULT;
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return FxSettings.read(reader,
                    problem -> BubbleGunMod.LOGGER.warn("Bubble Gun effects: {}: {}", path, problem));
        } catch (IOException exception) {
            BubbleGunMod.LOGGER.warn("Bubble Gun effects: could not read {}; using defaults", path, exception);
            return FxSettings.DEFAULT;
        }
    }

    /** Writes the settings. A failure is logged; the settings still apply until the game closes. */
    public static void save(FxSettings settings) {
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, settings.toJson() + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            BubbleGunMod.LOGGER.warn("Bubble Gun effects: could not save {}", path, exception);
        }
    }
}
