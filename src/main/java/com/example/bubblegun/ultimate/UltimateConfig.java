package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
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
    public Ocean ocean = new Ocean();
    public Gate gate = new Gate();
    public Heaven heaven = new Heaven();
    public Hands hands = new Hands();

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
        /** Whether the ultimates leave soap puddles. */
        public boolean puddles = true;
        /** Whether the expansion's ultimates leave pools of soap solution (they dry up after {@link #poolSeconds}). */
        public boolean solutionPools = true;
        /** How long a pool of soap solution an ultimate left lasts before it dries up, seconds. */
        public double poolSeconds = 25.0;
    }

    /** OCEAN GOD — WRATH OF THE ENDLESS TIDE. */
    public static final class Ocean {
        public double castRange = 48.0;
        public int cooldownSeconds = 70;
        /** The wave's width, blocks. */
        public double width = 14.0;
        /** How far the wave rolls if nothing stops it, blocks (it starts this far short of the target, by 60 %). */
        public double length = 36.0;
        /** The wave's height at its crest, blocks. */
        public double height = 9.0;
        public double awakenSeconds = 1.6;
        public double gateSeconds = 1.8;
        /** The wave's speed, blocks per second. */
        public double speed = 12.0;
        public double collapseSeconds = 1.0;
        /** The wave's first blow on each foe it sweeps. */
        public float waveDamage = 30.0f;
        /** The crash at the end. */
        public float collapseDamage = 36.0f;
        public double collapseRadius = 9.0;
        /** Secondary jets of water bursting out round the crash. */
        public int jets = 5;
        public float jetDamage = 10.0f;
        public double jetRadius = 3.0;
        /** Bubble pressure: damage per second to foes standing in the wave's foam wake. */
        public float pressureDamage = 2.0f;
        public double pressureSeconds = 4.0;
        /** The wave's push (along its heading, less for heavy bodies), blocks per tick. */
        public double knockback = 1.6;
        /** Slowness on swept foes: level (0 = I) and seconds. */
        public int slowLevel = 1;
        public double slowSeconds = 4.0;
        /** Whether the wave and the crash may change blocks (soak the ground, wash plants away), by the world rules. */
        public boolean changeBlocks = true;
        public double residueSeconds = 5.0;
    }

    /** GATE OF A THOUSAND BUBBLES — THE CELESTIAL BARRAGE. */
    public static final class Gate {
        public double castRange = 64.0;
        public int cooldownSeconds = 75;
        /** Damage of the shots, by archetype. */
        public float lanceDamage = 7.0f;
        public float orbDamage = 12.0f;
        public float abyssDamage = 8.0f;
        public float foamDamage = 9.0f;
        public float homingDamage = 5.0f;
        public float clusterDamage = 6.0f;
        /** The final volley's shots hit this many times harder. */
        public double judgmentMultiplier = 1.6;
        /** Large portals, then small ones. */
        public int largePortals = 4;
        public int smallPortals = 10;
        /** The most shots the whole cast looses. */
        public int maxShots = 320;
        /** The most of its shots in flight at once. */
        public int maxActiveShots = 90;
        /** How far shots seek foes and how far they fly, blocks. */
        public double seekRange = 40.0;
        /** Seconds per pattern (single, barrage, spiral, rain), then the charge and the judgment. */
        public double patternSeconds = 3.0;
        public double chargeSeconds = 1.5;
        /** The area shots are aimed into round the target when no foe is there, blocks. */
        public double areaRadius = 8.0;
    }

    /** HEAVEN'S DROP — THE FALL OF A THOUSAND HEAVENS. */
    public static final class Heaven {
        public double castRange = 64.0;
        public int cooldownSeconds = 80;
        /** The area meteors fall on, blocks. */
        public double areaRadius = 18.0;
        /** The dome's height over the area and its radius, blocks. */
        public double domeHeight = 38.0;
        public double domeRadius = 22.0;
        public double domeSeconds = 2.5;
        public double alignSeconds = 2.0;
        /** Waves of meteors and the time between them. */
        public int waves = 4;
        public double waveSeconds = 1.6;
        /** Meteors per wave, by size. Large ones come from the second wave, special ones from the third. */
        public int smallPerWave = 10;
        public int mediumPerWave = 4;
        public int largePerWave = 1;
        public int specialPerWave = 1;
        public float smallDamage = 6.0f;
        public double smallRadius = 2.0;
        public float mediumDamage = 12.0f;
        public double mediumRadius = 3.5;
        public float largeDamage = 24.0f;
        public double largeRadius = 6.0;
        public float specialDamage = 10.0f;
        public double specialRadius = 3.0;
        /** A large meteor's shadow shows this long before it lands, so it can be dodged, seconds. */
        public double largeWarningSeconds = 1.6;
        /** Hazard zones special meteors leave: damage per second and how long, seconds. */
        public float hazardDamage = 2.0f;
        public double hazardSeconds = 5.0;
        public double hazardRadius = 3.0;
        /** The divine meteor. */
        public double divineFormSeconds = 2.5;
        public double divineFallSeconds = 1.5;
        public float divineDamage = 50.0f;
        public double divineRadius = 14.0;
        public double knockback = 2.0;
        public double craterRadius = 5.0;
        public double residueSeconds = 6.0;
    }

    /** HANDS OF THE ABYSS — THE GRASP OF THE DEEP. */
    public static final class Hands {
        public double castRange = 40.0;
        public int cooldownSeconds = 70;
        /** The area hands rise in, blocks. */
        public double areaRadius = 12.0;
        /** The most foes grabbed at once (each by one or two hands); a cage of hands rings the area as well. */
        public int maxTargets = 6;
        public int cageHands = 6;
        public double markSeconds = 1.2;
        public double graspSeconds = 6.0;
        public double clutchSeconds = 2.0;
        /** Damage of the hands' blows: a squeeze, a slam into the ground, a throw, two foes knocked together. */
        public float squeezeDamage = 3.0f;
        public float slamDamage = 14.0f;
        public float throwDamage = 10.0f;
        public float clashDamage = 12.0f;
        /** The final clutch. */
        public float clutchDamage = 32.0f;
        public double clutchRadius = 8.0;
        /** The longest a player or a boss can be held, seconds; a foe let go cannot be grabbed again for a while. */
        public double playerHoldSeconds = 1.5;
        public double bossHoldSeconds = 0.75;
        public double regrabSeconds = 3.0;
        /** Whether players can be grabbed at all (when the caster may hurt them). */
        public boolean grabPlayers = true;
        /** A hand's health: hurting it enough breaks it and lets go. */
        public float handHealth = 40.0f;
        public double residueSeconds = 5.0;
    }

    /** How far, how wide and how often one ultimate can be cast. */
    public record Limits(double castRange, double blastRadius, int cooldownSeconds) {
    }

    /** The range, blast radius (for the aiming marker) and cooldown of one ultimate. */
    public Limits limits(UltimateKind kind) {
        return switch (kind) {
            case BUBBLE_APOCALYPSE -> new Limits(apocalypse.castRange, apocalypse.blastRadius,
                    apocalypse.cooldownSeconds);
            case ABYSSAL_SINGULARITY -> new Limits(singularity.castRange, singularity.blastRadius,
                    singularity.cooldownSeconds);
            case OCEAN_GOD -> new Limits(ocean.castRange, ocean.width * 0.5, ocean.cooldownSeconds);
            case THOUSAND_GATE -> new Limits(gate.castRange, gate.areaRadius, gate.cooldownSeconds);
            case HEAVENS_DROP -> new Limits(heaven.castRange, heaven.areaRadius, heaven.cooldownSeconds);
            case ABYSS_HANDS -> new Limits(hands.castRange, hands.areaRadius, hands.cooldownSeconds);
        };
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
        if (ocean == null) {
            ocean = new Ocean();
        }
        if (gate == null) {
            gate = new Gate();
        }
        if (heaven == null) {
            heaven = new Heaven();
        }
        if (hands == null) {
            hands = new Hands();
        }
        maxActive = clamp(maxActive, 1, 64);
        viewDistance = clamp(viewDistance, 32.0, 512.0);
        world.maxHardness = (float) clamp(world.maxHardness, 0.0, 50.0);
        world.blockChangesPerTick = clamp(world.blockChangesPerTick, 16, 8000);
        world.poolSeconds = clamp(world.poolSeconds, 1.0, 600.0);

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

        Ocean o = ocean;
        o.castRange = clamp(o.castRange, 4.0, 160.0);
        o.cooldownSeconds = clamp(o.cooldownSeconds, 0, 86400);
        o.width = clamp(o.width, 4.0, 40.0);
        o.length = clamp(o.length, 8.0, 96.0);
        o.height = clamp(o.height, 3.0, 24.0);
        o.awakenSeconds = clamp(o.awakenSeconds, 0.25, 6.0);
        o.gateSeconds = clamp(o.gateSeconds, 0.25, 6.0);
        o.speed = clamp(o.speed, 2.0, 40.0);
        o.collapseSeconds = clamp(o.collapseSeconds, 0.25, 4.0);
        o.waveDamage = (float) clamp(o.waveDamage, 0.0, 10000.0);
        o.collapseDamage = (float) clamp(o.collapseDamage, 0.0, 10000.0);
        o.collapseRadius = clamp(o.collapseRadius, 1.0, 32.0);
        o.jets = clamp(o.jets, 0, 16);
        o.jetDamage = (float) clamp(o.jetDamage, 0.0, 10000.0);
        o.jetRadius = clamp(o.jetRadius, 0.5, 10.0);
        o.pressureDamage = (float) clamp(o.pressureDamage, 0.0, 1000.0);
        o.pressureSeconds = clamp(o.pressureSeconds, 0.0, 30.0);
        o.knockback = clamp(o.knockback, 0.0, 6.0);
        o.slowLevel = clamp(o.slowLevel, 0, 4);
        o.slowSeconds = clamp(o.slowSeconds, 0.0, 30.0);
        o.residueSeconds = clamp(o.residueSeconds, 0.0, 60.0);

        Gate g = gate;
        g.castRange = clamp(g.castRange, 4.0, 160.0);
        g.cooldownSeconds = clamp(g.cooldownSeconds, 0, 86400);
        g.lanceDamage = (float) clamp(g.lanceDamage, 0.0, 10000.0);
        g.orbDamage = (float) clamp(g.orbDamage, 0.0, 10000.0);
        g.abyssDamage = (float) clamp(g.abyssDamage, 0.0, 10000.0);
        g.foamDamage = (float) clamp(g.foamDamage, 0.0, 10000.0);
        g.homingDamage = (float) clamp(g.homingDamage, 0.0, 10000.0);
        g.clusterDamage = (float) clamp(g.clusterDamage, 0.0, 10000.0);
        g.judgmentMultiplier = clamp(g.judgmentMultiplier, 0.0, 10.0);
        g.largePortals = clamp(g.largePortals, 1, 12);
        g.smallPortals = clamp(g.smallPortals, 0, 32);
        g.maxShots = clamp(g.maxShots, 1, 2000);
        g.maxActiveShots = clamp(g.maxActiveShots, 1, 400);
        g.seekRange = clamp(g.seekRange, 4.0, 128.0);
        g.patternSeconds = clamp(g.patternSeconds, 0.5, 15.0);
        g.chargeSeconds = clamp(g.chargeSeconds, 0.25, 6.0);
        g.areaRadius = clamp(g.areaRadius, 1.0, 32.0);

        Heaven h = heaven;
        h.castRange = clamp(h.castRange, 4.0, 160.0);
        h.cooldownSeconds = clamp(h.cooldownSeconds, 0, 86400);
        h.areaRadius = clamp(h.areaRadius, 4.0, 48.0);
        h.domeHeight = clamp(h.domeHeight, 12.0, 96.0);
        h.domeRadius = clamp(h.domeRadius, 4.0, 64.0);
        h.domeSeconds = clamp(h.domeSeconds, 0.25, 8.0);
        h.alignSeconds = clamp(h.alignSeconds, 0.25, 8.0);
        h.waves = clamp(h.waves, 1, 10);
        h.waveSeconds = clamp(h.waveSeconds, 0.5, 8.0);
        h.smallPerWave = clamp(h.smallPerWave, 0, 40);
        h.mediumPerWave = clamp(h.mediumPerWave, 0, 20);
        h.largePerWave = clamp(h.largePerWave, 0, 6);
        h.specialPerWave = clamp(h.specialPerWave, 0, 6);
        h.smallDamage = (float) clamp(h.smallDamage, 0.0, 10000.0);
        h.smallRadius = clamp(h.smallRadius, 0.5, 8.0);
        h.mediumDamage = (float) clamp(h.mediumDamage, 0.0, 10000.0);
        h.mediumRadius = clamp(h.mediumRadius, 0.5, 12.0);
        h.largeDamage = (float) clamp(h.largeDamage, 0.0, 10000.0);
        h.largeRadius = clamp(h.largeRadius, 1.0, 16.0);
        h.specialDamage = (float) clamp(h.specialDamage, 0.0, 10000.0);
        h.specialRadius = clamp(h.specialRadius, 0.5, 10.0);
        h.largeWarningSeconds = clamp(h.largeWarningSeconds, 0.5, 5.0);
        h.hazardDamage = (float) clamp(h.hazardDamage, 0.0, 1000.0);
        h.hazardSeconds = clamp(h.hazardSeconds, 0.0, 30.0);
        h.hazardRadius = clamp(h.hazardRadius, 0.5, 10.0);
        h.divineFormSeconds = clamp(h.divineFormSeconds, 0.5, 8.0);
        h.divineFallSeconds = clamp(h.divineFallSeconds, 0.5, 6.0);
        h.divineDamage = (float) clamp(h.divineDamage, 0.0, 10000.0);
        h.divineRadius = clamp(h.divineRadius, 2.0, 40.0);
        h.knockback = clamp(h.knockback, 0.0, 6.0);
        h.craterRadius = clamp(h.craterRadius, 0.0, 16.0);
        h.residueSeconds = clamp(h.residueSeconds, 0.0, 60.0);

        Hands n = hands;
        n.castRange = clamp(n.castRange, 4.0, 160.0);
        n.cooldownSeconds = clamp(n.cooldownSeconds, 0, 86400);
        n.areaRadius = clamp(n.areaRadius, 2.0, 32.0);
        n.maxTargets = clamp(n.maxTargets, 1, 16);
        n.cageHands = clamp(n.cageHands, 0, 12);
        n.markSeconds = clamp(n.markSeconds, 0.25, 5.0);
        n.graspSeconds = clamp(n.graspSeconds, 1.0, 20.0);
        n.clutchSeconds = clamp(n.clutchSeconds, 0.5, 6.0);
        n.squeezeDamage = (float) clamp(n.squeezeDamage, 0.0, 1000.0);
        n.slamDamage = (float) clamp(n.slamDamage, 0.0, 10000.0);
        n.throwDamage = (float) clamp(n.throwDamage, 0.0, 10000.0);
        n.clashDamage = (float) clamp(n.clashDamage, 0.0, 10000.0);
        n.clutchDamage = (float) clamp(n.clutchDamage, 0.0, 10000.0);
        n.clutchRadius = clamp(n.clutchRadius, 1.0, 24.0);
        n.playerHoldSeconds = clamp(n.playerHoldSeconds, 0.0, 10.0);
        n.bossHoldSeconds = clamp(n.bossHoldSeconds, 0.0, 10.0);
        n.regrabSeconds = clamp(n.regrabSeconds, 0.0, 30.0);
        n.handHealth = (float) clamp(n.handHealth, 1.0, 10000.0);
        n.residueSeconds = clamp(n.residueSeconds, 0.0, 60.0);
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
