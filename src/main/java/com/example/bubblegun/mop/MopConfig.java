package com.example.bubblegun.mop;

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
 * Tunable parameters of the Bubble Mop Spear, read from {@code config/bubblegun-mop.json} (written with the
 * defaults if missing; a broken file is reported and the defaults are used; values are clamped).
 *
 * <p>The server's values decide combat; the client uses its copy only for animation timing and the HUD.
 * Times are in ticks unless named otherwise.
 */
public final class MopConfig {

    private static final String FILE_NAME = "bubblegun-mop.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static MopConfig current = new MopConfig();

    /** Holding the thrust shorter than this still thrusts, at the weakest power. */
    private int thrustMinChargeTicks = 4;
    /** Ticks of charging until a thrust is at full power (it stops growing there). */
    private int thrustFullChargeTicks = 30;
    /** Reach of an uncharged thrust, and the extra reach at full charge (before the wind amulet). */
    private double thrustReach = 4.5;
    private double thrustChargeReach = 1.5;
    /** Damage of a thrust as a share of the attack damage, uncharged and at full charge. */
    private double thrustDamage = 0.9;
    private double thrustFullDamage = 1.8;
    /** Movement speed while charging, as a share of normal. */
    private double chargeMoveSpeed = 0.75;
    /** Share of the attack damage the swing's arc deals to everyone else in front. */
    private double arcDamage = 0.4;
    private double arcRadius = 3.5;
    /** Ticks between two hits that still count as a combo, and hits until the combo finisher. */
    private int comboWindowTicks = 30;
    private int comboFinisherHit = 3;
    /** Random critical hit chance of swings and thrusts, and the extra damage of every critical hit. */
    private double critChance = 0.1;
    private double critBonusDamage = 0.5;
    /** Overhead slam: impact radius, damage share, and the wait before the next one. */
    private double slamRadius = 2.5;
    private double slamDamage = 1.2;
    private int slamCooldownTicks = 20;
    /** Bubble Sweep: length of the spin, radius, damage share of each pass and of the finishing blow. */
    private int sweepTicks = 16;
    private double sweepRadius = 3.2;
    private double sweepDamage = 0.5;
    private double sweepFinisherDamage = 1.2;
    private int sweepCooldownTicks = 160;
    /** Soap Strike: ticks to full charge, cooldown, damage share at no and full charge, burst radius. */
    private int strikeFullChargeTicks = 60;
    private int strikeCooldownTicks = 60;
    private double strikeDamage = 1.0;
    private double strikeFullDamage = 3.0;
    private double strikeRadius = 1.5;
    private double strikeFullRadius = 3.5;
    /** Below this share of durability the mop is worn: weaker and visibly damaged. */
    private double wornBelow = 0.15;
    private double wornEfficiency = 0.8;

    /** The values in force. */
    public static MopConfig get() {
        return current;
    }

    /** Loads the config file, writing the defaults if there is none. Call once at startup. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        MopConfig loaded = new MopConfig();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                MopConfig parsed = GSON.fromJson(reader, MopConfig.class);
                if (parsed != null) {
                    loaded = parsed;
                }
            } catch (IOException | JsonParseException exception) {
                BubbleGunMod.LOGGER.warn("Could not read {}, using the default mop settings", file, exception);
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
        thrustMinChargeTicks = clamp(thrustMinChargeTicks, 0, 40);
        thrustFullChargeTicks = clamp(thrustFullChargeTicks, thrustMinChargeTicks + 1, 200);
        thrustReach = clamp(thrustReach, 1.0, 10.0);
        thrustChargeReach = clamp(thrustChargeReach, 0.0, 10.0);
        thrustDamage = clamp(thrustDamage, 0.0, 10.0);
        thrustFullDamage = clamp(thrustFullDamage, thrustDamage, 20.0);
        chargeMoveSpeed = clamp(chargeMoveSpeed, 0.1, 1.0);
        arcDamage = clamp(arcDamage, 0.0, 2.0);
        arcRadius = clamp(arcRadius, 0.0, 8.0);
        comboWindowTicks = clamp(comboWindowTicks, 1, 200);
        comboFinisherHit = clamp(comboFinisherHit, 2, 10);
        critChance = clamp(critChance, 0.0, 1.0);
        critBonusDamage = clamp(critBonusDamage, 0.0, 5.0);
        slamRadius = clamp(slamRadius, 0.5, 8.0);
        slamDamage = clamp(slamDamage, 0.0, 10.0);
        slamCooldownTicks = clamp(slamCooldownTicks, 0, 1200);
        sweepTicks = clamp(sweepTicks, 4, 100);
        sweepRadius = clamp(sweepRadius, 0.5, 10.0);
        sweepDamage = clamp(sweepDamage, 0.0, 10.0);
        sweepFinisherDamage = clamp(sweepFinisherDamage, 0.0, 10.0);
        sweepCooldownTicks = clamp(sweepCooldownTicks, 0, 12000);
        strikeFullChargeTicks = clamp(strikeFullChargeTicks, 1, 400);
        strikeCooldownTicks = clamp(strikeCooldownTicks, 0, 12000);
        strikeDamage = clamp(strikeDamage, 0.0, 10.0);
        strikeFullDamage = clamp(strikeFullDamage, strikeDamage, 20.0);
        strikeRadius = clamp(strikeRadius, 0.5, 8.0);
        strikeFullRadius = clamp(strikeFullRadius, strikeRadius, 10.0);
        wornBelow = clamp(wornBelow, 0.0, 1.0);
        wornEfficiency = clamp(wornEfficiency, 0.1, 1.0);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
    }

    public int thrustMinChargeTicks() {
        return thrustMinChargeTicks;
    }

    public int thrustFullChargeTicks() {
        return thrustFullChargeTicks;
    }

    public double thrustReach() {
        return thrustReach;
    }

    public double thrustChargeReach() {
        return thrustChargeReach;
    }

    public double thrustDamage() {
        return thrustDamage;
    }

    public double thrustFullDamage() {
        return thrustFullDamage;
    }

    public double chargeMoveSpeed() {
        return chargeMoveSpeed;
    }

    public double arcDamage() {
        return arcDamage;
    }

    public double arcRadius() {
        return arcRadius;
    }

    public int comboWindowTicks() {
        return comboWindowTicks;
    }

    public int comboFinisherHit() {
        return comboFinisherHit;
    }

    public double critChance() {
        return critChance;
    }

    public double critBonusDamage() {
        return critBonusDamage;
    }

    public double slamRadius() {
        return slamRadius;
    }

    public double slamDamage() {
        return slamDamage;
    }

    public int slamCooldownTicks() {
        return slamCooldownTicks;
    }

    public int sweepTicks() {
        return sweepTicks;
    }

    public double sweepRadius() {
        return sweepRadius;
    }

    public double sweepDamage() {
        return sweepDamage;
    }

    public double sweepFinisherDamage() {
        return sweepFinisherDamage;
    }

    public int sweepCooldownTicks() {
        return sweepCooldownTicks;
    }

    public int strikeFullChargeTicks() {
        return strikeFullChargeTicks;
    }

    public int strikeCooldownTicks() {
        return strikeCooldownTicks;
    }

    public double strikeDamage() {
        return strikeDamage;
    }

    public double strikeFullDamage() {
        return strikeFullDamage;
    }

    public double strikeRadius() {
        return strikeRadius;
    }

    public double strikeFullRadius() {
        return strikeFullRadius;
    }

    public double wornBelow() {
        return wornBelow;
    }

    public double wornEfficiency() {
        return wornEfficiency;
    }
}
