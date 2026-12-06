package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.random.Random;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * How lavish the mod's visuals are, read from {@code config/bubblegun-visuals.json} (written with the defaults if
 * missing; a broken file is reported and the defaults are used). Everything here is cosmetic: no setting changes
 * damage, hitboxes or physics.
 *
 * <ul>
 *   <li>{@code intensity}: {@code low} (fewest particles, simpler extras), {@code standard} or {@code max}
 *       (densest particles and extra trails and decorations).</li>
 *   <li>{@code particles}, {@code glow}, {@code auras}, {@code trails}, {@code uiAnimations},
 *       {@code equipmentEffects}, {@code ambient}, {@code uiSounds}: switch each kind of effect off on its
 *       own.</li>
 *   <li>{@code weaponTrails}: the warrior weapons' swing trails, arcs, rippling air and afterimages (the
 *       intensity sets how long and lavish they are); {@code combatEffects}: the waves, rings and cracks of their
 *       blows landing.</li>
 *   <li>{@code effectsVolume}: loudness of every sound of the mod, 0 (silent) to 2, on top of the game's own
 *       volume sliders.</li>
 *   <li>{@code debugGeoBones}: draws the bones of Blockbench models (their axes and pivots), for model
 *       authors.</li>
 * </ul>
 */
public final class VisualConfig {

    /** The overall level of the visuals. */
    public enum Intensity {
        LOW(0.4f, 0.45f), STANDARD(1.0f, 1.0f), MAX(1.6f, 1.0f);

        private final float countScale;
        private final float clientChance;

        Intensity(float countScale, float clientChance) {
            this.countScale = countScale;
            this.clientChance = clientChance;
        }

        /** How many times the standard number of particles an effect sends. */
        public float countScale() {
            return countScale;
        }

        /** The share of the mod's particles that clients actually show. */
        public float clientChance() {
            return clientChance;
        }
    }

    private static final String FILE_NAME = "bubblegun-visuals.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final float MAX_VOLUME = 2.0f;

    private static VisualConfig current = new VisualConfig();

    private String intensity = "standard";
    private boolean particles = true;
    private boolean glow = true;
    private boolean auras = true;
    private boolean trails = true;
    private boolean uiAnimations = true;
    private boolean equipmentEffects = true;
    private boolean ambient = true;
    private boolean uiSounds = true;
    private boolean weaponTrails = true;
    private boolean combatEffects = true;
    private float effectsVolume = 1.0f;
    private boolean debugGeoBones = false;

    /** The values in force. */
    public static VisualConfig get() {
        return current;
    }

    /** The overall level (an unknown name falls back to standard). */
    public Intensity intensity() {
        try {
            return Intensity.valueOf(intensity.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return Intensity.STANDARD;
        }
    }

    /** Whether the most detailed extras are wanted (the {@code max} level). */
    public boolean detailed() {
        return intensity() == Intensity.MAX;
    }

    /** A particle count scaled by the level, at least 1 for a positive base. */
    public int count(int base) {
        return base <= 0 ? 0 : Math.max(1, Math.round(base * intensity().countScale()));
    }

    /** Whether a client should show one more of the mod's particles (fewer at the low level, none if off). */
    public boolean showParticle(Random random) {
        return particles && random.nextFloat() < intensity().clientChance();
    }

    public boolean particles() {
        return particles;
    }

    /** Whether glowing parts are drawn full-bright (otherwise lit like the rest). */
    public boolean glow() {
        return glow;
    }

    /** Whether set bonuses, rare items and elite creatures show their auras. */
    public boolean auras() {
        return auras;
    }

    /** Whether weapons and projectiles leave trails. */
    public boolean trails() {
        return trails;
    }

    /** Whether menus and the HUD animate (opening, hovering, toasts). */
    public boolean uiAnimations() {
        return uiAnimations;
    }

    /** Whether armour and accessories show their decorative effects. */
    public boolean equipmentEffects() {
        return equipmentEffects;
    }

    /** Whether the world around shows the mod's ambient touches (bubbles off water, creatures' motes). */
    public boolean ambient() {
        return ambient;
    }

    /** Whether the mod's windows and HUD make their little sounds (clicks, the ready chime). */
    public boolean uiSounds() {
        return uiSounds;
    }

    /** Whether warrior weapons leave swing trails, arcs, rippling air and afterimages. */
    public boolean weaponTrails() {
        return weaponTrails;
    }

    /** Whether warrior weapons' blows show their waves, rings and cracks. */
    public boolean combatEffects() {
        return combatEffects;
    }

    /**
     * Whether models of the Bedrock model system are drawn with their bones' axes and pivots (red x, green y, blue
     * z), for checking a model from Blockbench in the game.
     */
    public boolean debugGeoBones() {
        return debugGeoBones;
    }

    /** Loudness multiplier of the mod's sounds, 0..2. */
    public float effectsVolume() {
        return Math.max(0.0f, Math.min(MAX_VOLUME, effectsVolume));
    }

    /** Loads the config file, writing the defaults (and any missing setting) back. Call once at startup. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        VisualConfig loaded = new VisualConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                VisualConfig parsed = GSON.fromJson(reader, VisualConfig.class);
                if (parsed != null) {
                    loaded = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default visual settings", file, exception);
            }
        }
        if (loaded.intensity == null) {
            loaded.intensity = "standard";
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
