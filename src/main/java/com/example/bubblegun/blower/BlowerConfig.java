package com.example.bubblegun.blower;

import com.example.bubblegun.BubbleGunMod;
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

/**
 * Tunable parameters of the bubble blower, read from {@code config/bubblegun-blower.json}. A missing file is
 * written with the defaults; a broken one is reported and the defaults are used. Out-of-range values are
 * clamped to sane limits.
 *
 * <p>The server's values decide the game (bubble sizes, lifetimes, soap use); the client uses its own copy only
 * to draw the bubble still on the blower, so a mismatch in multiplayer is purely cosmetic.
 */
public final class BlowerConfig {

    private static final String FILE_NAME = "bubblegun-blower.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static BlowerConfig current = new BlowerConfig();

    /** Seconds of blowing until the bubble stops growing. */
    private double growthSeconds = 10.0;
    /** Radius of the bubble the moment blowing starts, in blocks. */
    private double minRadius = 0.06;
    /** Radius of a fully blown bubble, in blocks (before the size amulet). */
    private double maxRadius = 1.75;
    /** Shorter taps than this blow nothing. */
    private double minHoldSeconds = 0.15;
    /** After this long the bubble lets go by itself. */
    private double maxHoldSeconds = 30.0;
    /** Soap (durability) used by every bubble. */
    private int soapPerBubble = 1;
    /** One more soap for every this many seconds of blowing. */
    private double secondsPerExtraSoap = 3.0;
    /** How long a tiny bubble floats before it pops. */
    private double baseLifetimeSeconds = 8.0;
    /** How much longer a fully blown bubble floats. */
    private double extraLifetimeSecondsAtMax = 10.0;
    /** Bumps into blocks a bubble survives at most. */
    private int bouncesBeforePop = 3;
    /** Wind speed in blocks per tick. */
    private double windSpeed = 0.012;
    /** How far a pop reaches out to pop neighbours, as a share of the bubble radius (plus half a block). */
    private double chainReactionReach = 1.5;
    /** Upper limit of particles one pop spawns. */
    private int maxPopParticles = 48;

    /** The values in force. */
    public static BlowerConfig get() {
        return current;
    }

    /** Loads the config file, writing the defaults if there is none. Call once at startup. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        BlowerConfig loaded = new BlowerConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                BlowerConfig parsed = GSON.fromJson(reader, BlowerConfig.class);
                if (parsed != null) {
                    loaded = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default bubble blower settings", file,
                        exception);
            }
        }
        loaded.clamp();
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

    private void clamp() {
        growthSeconds = clamp(growthSeconds, 0.5, 60.0);
        minRadius = clamp(minRadius, 0.02, 0.5);
        maxRadius = clamp(maxRadius, minRadius + 0.05, 4.0);
        minHoldSeconds = clamp(minHoldSeconds, 0.0, 2.0);
        maxHoldSeconds = clamp(maxHoldSeconds, Math.max(1.0, minHoldSeconds), 300.0);
        soapPerBubble = Math.max(0, soapPerBubble);
        secondsPerExtraSoap = clamp(secondsPerExtraSoap, 0.5, 600.0);
        baseLifetimeSeconds = clamp(baseLifetimeSeconds, 0.5, 120.0);
        extraLifetimeSecondsAtMax = clamp(extraLifetimeSecondsAtMax, 0.0, 300.0);
        bouncesBeforePop = Math.max(0, bouncesBeforePop);
        windSpeed = clamp(windSpeed, 0.0, 0.2);
        chainReactionReach = clamp(chainReactionReach, 0.0, 5.0);
        maxPopParticles = Math.max(0, Math.min(256, maxPopParticles));
    }

    private static double clamp(double value, double min, double max) {
        // NaN from a hand-edited file falls back to the minimum.
        return Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
    }

    public double growthSeconds() {
        return growthSeconds;
    }

    public double minRadius() {
        return minRadius;
    }

    public double maxRadius() {
        return maxRadius;
    }

    public int minHoldTicks() {
        return (int) Math.round(minHoldSeconds * 20.0);
    }

    public int maxHoldTicks() {
        return (int) Math.round(maxHoldSeconds * 20.0);
    }

    public int soapPerBubble() {
        return soapPerBubble;
    }

    public double secondsPerExtraSoap() {
        return secondsPerExtraSoap;
    }

    public double baseLifetimeSeconds() {
        return baseLifetimeSeconds;
    }

    public double extraLifetimeSecondsAtMax() {
        return extraLifetimeSecondsAtMax;
    }

    public int bouncesBeforePop() {
        return bouncesBeforePop;
    }

    public double windSpeed() {
        return windSpeed;
    }

    public double chainReactionReach() {
        return chainReactionReach;
    }

    public int maxPopParticles() {
        return maxPopParticles;
    }
}
