package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Balance and world rules of the two ultimates, read from {@code config/bubblegun-ultimate.json} on the server
 * (written with the defaults if missing or incomplete; a broken file is reported and the defaults are used). Every
 * value is clamped to a sane range when it is loaded, so a typo cannot make a cascade run away.
 *
 * <p>World rules ({@link World}) decide whether the ultimates may change blocks at all: they never touch blocks with
 * block entities, unbreakable or very hard blocks, the {@code bubblegun:ultimate_immune} tag, liquids, protected
 * areas (spawn protection, the world border, and anything another mod guards through Fabric's block break event),
 * and by default nothing but natural terrain ({@code bubblegun:ultimate_terrain}); with {@code respectMobGriefing}
 * the {@code mobGriefing} game rule switches block changes off as well.
 */
public final class UltimateConfig {

    private static final String FILE_NAME = "bubblegun-ultimate.json";
    /** The file layout written now; files from older versions are brought up to it on load ({@link #migrate}). */
    static final int VERSION = 2;
    /** The cooldowns version 1 shipped with, seconds: a file still holding them gets the new, shorter ones. */
    private static final int OLD_APOCALYPSE_COOLDOWN = 180;
    private static final int OLD_SINGULARITY_COOLDOWN = 120;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static UltimateConfig current = new UltimateConfig().sanitized();

    /** The file layout this config was written in (files from before versioning have none: version 1). */
    public int version = VERSION;
    /** Whether players get the choice screen when they first join (they can always open it later). */
    public boolean promptOnJoin = true;
    /** Whether a player may switch to the other ultimate after choosing (cooldown is kept). */
    public boolean allowRechoose = true;
    /** The most ultimates running at once on the whole server. */
    public int maxActive = 8;
    /** How far from the cast point players are told about it, blocks. */
    public double viewDistance = 192.0;

    public World world = new World();
    public Apocalypse apocalypse = new Apocalypse();
    public Singularity singularity = new Singularity();

    /** What the ultimates may do to blocks. */
    public static final class World {
        /** Master switch for every block the ultimates break or transform (puddles are always left). */
        public boolean changeBlocks = true;
        /** Whether the mobGriefing game rule also switches block changes off. */
        public boolean respectMobGriefing = true;
        /** Whether built blocks (anything not in bubblegun:ultimate_terrain) may be changed too. */
        public boolean affectAllBlocks = false;
        /** The hardest block that may be changed (stone is 1.5, obsidian 50). */
        public float maxHardness = 6.0f;
        /** Blocks changed per tick at most, across all running ultimates (spreads big craters over a few ticks). */
        public int blockChangesPerTick = 700;
        /** Whether broken blocks drop items (off: the blast vaporises them). */
        public boolean dropBlocks = false;
    }

    /** Bubble Apocalypse. */
    public static final class Apocalypse {
        public float damage = 60.0f;
        public double blastRadius = 16.0;
        public double craterRadius = 10.0;
        public double craterDepth = 4.0;
        public double castRange = 72.0;
        public int cooldownSeconds = 60;
        public double prepareSeconds = 2.0;
        public double formSeconds = 2.0;
        public double fallSeconds = 2.5;
        public double meteorRadius = 12.0;
        public double meteorHeight = 58.0;
        public double knockback = 2.2;
        /** How many cascade levels follow the main blast: 1 (large bubbles), 2 (+ small) or 3 (+ final swarm). */
        public int cascadeLevels = 3;
        public int shatterCount = 14;
        public float shatterDamage = 16.0f;
        public double shatterRadius = 4.5;
        public double shatterCrater = 2.6;
        public int multiplyPerShatter = 4;
        public float multiplyDamage = 6.0f;
        public double multiplyRadius = 2.6;
        public double multiplyCrater = 1.2;
        public int bloomPerMultiply = 5;
        public float bloomDamage = 1.5f;
        /** The most flying cascade bubbles (large and small) one cast may make. */
        public int maxCascadeBubbles = 90;
        /** The most final-swarm bubbles one cast may make. */
        public int maxSwarm = 260;
        /** How many puddle cells the spill from the main blast wets. */
        public int spillCells = 320;
        public double spillRadius = 16.0;
        /** How long the area keeps its after-glow and rising bubbles once the cascade is over, seconds. */
        public double residueSeconds = 8.0;
        /** Multiplies the size of every puddle the ability leaves. */
        public double puddleScale = 1.0;
    }

    /** Abyssal Singularity. */
    public static final class Singularity {
        public float damage = 45.0f;
        public double blastRadius = 12.0;
        public double radius = 5.5;
        public double hover = 4.0;
        public double craterRadius = 6.0;
        public double castRange = 56.0;
        public int cooldownSeconds = 45;
        public double seedSeconds = 0.8;
        public double growSeconds = 1.2;
        public double pullSeconds = 2.5;
        public double collapseSeconds = 0.6;
        public double pullRadius = 18.0;
        public double pullStrength = 0.16;
        /** Damage per second while held in the singularity's core. */
        public float crushDamage = 3.0f;
        /** Whether other players are pulled (only those the caster could hurt: PvP rules apply). */
        public boolean pullPlayers = false;
        /** Whether dropped items and experience orbs are drawn in too. */
        public boolean pullItems = true;
        public double knockback = 2.6;
        public int secondaryCount = 10;
        public float secondaryDamage = 6.0f;
        public int spillCells = 220;
        public double spillRadius = 12.0;
        public double residueSeconds = 6.0;
        public double puddleScale = 1.0;
    }

    /** The values in force. */
    public static UltimateConfig get() {
        return current;
    }

    /** Loads the config file, writing it back with every key (and the defaults for missing ones). Call once. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        UltimateConfig loaded = new UltimateConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement json = JsonParser.parseReader(reader);
                if (json.isJsonObject()) {
                    loaded = parse(json.getAsJsonObject());
                }
            } catch (IOException | JsonParseException | IllegalStateException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default ultimate settings", file, exception);
            }
        }
        current = loaded.sanitized();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(current, writer);
            }
        } catch (IOException exception) {
            BubbleGunMod.LOGGER.warn("Could not write {}", file, exception);
        }
    }

    /** Reads a config file's contents, bringing an older file up to the current version. */
    static UltimateConfig parse(JsonObject json) {
        JsonElement versionField = json.get("version");
        int fileVersion = versionField != null && versionField.isJsonPrimitive() ? versionField.getAsInt() : 1;
        UltimateConfig parsed = GSON.fromJson(json, UltimateConfig.class);
        return parsed.migrate(fileVersion);
    }

    /**
     * Brings values written by an older version up to date. Version 2 shortened the cooldowns (3 and 2 minutes were
     * too long): a file that still holds the old defaults gets the new ones, while a value someone set by hand stays.
     */
    UltimateConfig migrate(int fileVersion) {
        if (fileVersion < 2) {
            if (apocalypse != null && apocalypse.cooldownSeconds == OLD_APOCALYPSE_COOLDOWN) {
                apocalypse.cooldownSeconds = new Apocalypse().cooldownSeconds;
            }
            if (singularity != null && singularity.cooldownSeconds == OLD_SINGULARITY_COOLDOWN) {
                singularity.cooldownSeconds = new Singularity().cooldownSeconds;
            }
        }
        version = VERSION;
        return this;
    }

    /** This config with missing sections filled in and every value clamped to a sane range. */
    UltimateConfig sanitized() {
        if (world == null) {
            world = new World();
        }
        if (apocalypse == null) {
            apocalypse = new Apocalypse();
        }
        if (singularity == null) {
            singularity = new Singularity();
        }
        maxActive = clamp(maxActive, 1, 64);
        viewDistance = clamp(viewDistance, 32.0, 512.0);
        world.maxHardness = (float) clamp(world.maxHardness, 0.0, 50.0);
        world.blockChangesPerTick = clamp(world.blockChangesPerTick, 16, 8000);

        Apocalypse a = apocalypse;
        a.damage = (float) clamp(a.damage, 0.0, 10000.0);
        a.blastRadius = clamp(a.blastRadius, 2.0, 48.0);
        a.craterRadius = clamp(a.craterRadius, 0.0, 24.0);
        a.craterDepth = clamp(a.craterDepth, 0.0, 12.0);
        a.castRange = clamp(a.castRange, 4.0, 160.0);
        a.cooldownSeconds = clamp(a.cooldownSeconds, 0, 86400);
        a.prepareSeconds = clamp(a.prepareSeconds, 0.25, 8.0);
        a.formSeconds = clamp(a.formSeconds, 0.25, 8.0);
        a.fallSeconds = clamp(a.fallSeconds, 0.5, 10.0);
        a.meteorRadius = clamp(a.meteorRadius, 2.0, 20.0);
        a.meteorHeight = clamp(a.meteorHeight, 16.0, 120.0);
        a.knockback = clamp(a.knockback, 0.0, 6.0);
        a.cascadeLevels = clamp(a.cascadeLevels, 0, 3);
        a.shatterCount = clamp(a.shatterCount, 0, 40);
        a.shatterDamage = (float) clamp(a.shatterDamage, 0.0, 10000.0);
        a.shatterRadius = clamp(a.shatterRadius, 0.5, 16.0);
        a.shatterCrater = clamp(a.shatterCrater, 0.0, 8.0);
        a.multiplyPerShatter = clamp(a.multiplyPerShatter, 0, 12);
        a.multiplyDamage = (float) clamp(a.multiplyDamage, 0.0, 10000.0);
        a.multiplyRadius = clamp(a.multiplyRadius, 0.5, 10.0);
        a.multiplyCrater = clamp(a.multiplyCrater, 0.0, 4.0);
        a.bloomPerMultiply = clamp(a.bloomPerMultiply, 0, 16);
        a.bloomDamage = (float) clamp(a.bloomDamage, 0.0, 10000.0);
        a.maxCascadeBubbles = clamp(a.maxCascadeBubbles, 0, 400);
        a.maxSwarm = clamp(a.maxSwarm, 0, 1200);
        a.spillCells = clamp(a.spillCells, 0, 2000);
        a.spillRadius = clamp(a.spillRadius, 0.0, 40.0);
        a.residueSeconds = clamp(a.residueSeconds, 0.0, 60.0);
        a.puddleScale = clamp(a.puddleScale, 0.0, 4.0);

        Singularity s = singularity;
        s.damage = (float) clamp(s.damage, 0.0, 10000.0);
        s.blastRadius = clamp(s.blastRadius, 2.0, 40.0);
        s.radius = clamp(s.radius, 1.0, 16.0);
        s.hover = clamp(s.hover, 1.0, 16.0);
        s.craterRadius = clamp(s.craterRadius, 0.0, 16.0);
        s.castRange = clamp(s.castRange, 4.0, 160.0);
        s.cooldownSeconds = clamp(s.cooldownSeconds, 0, 86400);
        s.seedSeconds = clamp(s.seedSeconds, 0.1, 5.0);
        s.growSeconds = clamp(s.growSeconds, 0.1, 6.0);
        s.pullSeconds = clamp(s.pullSeconds, 0.1, 12.0);
        s.collapseSeconds = clamp(s.collapseSeconds, 0.1, 4.0);
        s.pullRadius = clamp(s.pullRadius, 0.0, 48.0);
        s.pullStrength = clamp(s.pullStrength, 0.0, 1.0);
        s.crushDamage = (float) clamp(s.crushDamage, 0.0, 1000.0);
        s.knockback = clamp(s.knockback, 0.0, 6.0);
        s.secondaryCount = clamp(s.secondaryCount, 0, 40);
        s.secondaryDamage = (float) clamp(s.secondaryDamage, 0.0, 10000.0);
        s.spillCells = clamp(s.spillCells, 0, 2000);
        s.spillRadius = clamp(s.spillRadius, 0.0, 40.0);
        s.residueSeconds = clamp(s.residueSeconds, 0.0, 60.0);
        s.puddleScale = clamp(s.puddleScale, 0.0, 4.0);
        return this;
    }

    /** Seconds as whole ticks, at least 1. */
    public static int ticks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
