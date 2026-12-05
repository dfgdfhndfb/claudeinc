package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Weapon Mastery: every warrior weapon has its own mastery, earned by fighting with it (a hit, more for perfect
 * and critical hits and parries, much more for a kill). Mastery is saved with the player and kept through death.
 *
 * <ol>
 *   <li>Adept: +5% damage with the weapon.</li>
 *   <li>Expert: its special ability recharges 20% faster.</li>
 *   <li>Master: an enhanced special ability and a golden trail.</li>
 * </ol>
 */
public final class WarriorMastery {

    /** Experience needed for each level, from level 1 up. */
    private static final int[] THRESHOLDS = {150, 500, 1200};
    public static final int MAX_LEVEL = THRESHOLDS.length;
    public static final float ADEPT_DAMAGE = 0.05f;
    public static final float EXPERT_COOLDOWN = 0.8f;

    /** Experience per weapon id. */
    public static final AttachmentType<Map<String, Integer>> EXPERIENCE = AttachmentRegistry
            .<Map<String, Integer>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Codec.INT))
            .copyOnDeath()
            .initializer(Map::of)
            .buildAndRegister(Identifier.of(BubbleGunMod.MOD_ID, "warrior_mastery"));

    private WarriorMastery() {
    }

    /** Registers the attachment (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered warrior mastery ({} levels)", MAX_LEVEL);
    }

    /** The player's experience with a weapon. */
    public static int experience(PlayerEntity player, String weapon) {
        return player.getAttachedOrCreate(EXPERIENCE).getOrDefault(weapon, 0);
    }

    /** Adds experience; returns the new level if it went up, else -1. */
    public static int add(PlayerEntity player, String weapon, int amount) {
        if (amount <= 0) {
            return -1;
        }
        Map<String, Integer> all = new HashMap<>(player.getAttachedOrCreate(EXPERIENCE));
        int before = all.getOrDefault(weapon, 0);
        int after = (int) Math.min(Integer.MAX_VALUE, (long) before + amount);
        all.put(weapon, after);
        player.setAttached(EXPERIENCE, Map.copyOf(all));
        int oldLevel = level(before);
        int newLevel = level(after);
        return newLevel > oldLevel ? newLevel : -1;
    }

    /** The mastery level 0..{@link #MAX_LEVEL} for an amount of experience. */
    public static int level(int experience) {
        int level = 0;
        while (level < THRESHOLDS.length && experience >= THRESHOLDS[level]) {
            level++;
        }
        return level;
    }

    /** Experience needed for the next level after {@code level}, or -1 at the top. */
    public static int nextThreshold(int level) {
        return level < THRESHOLDS.length ? THRESHOLDS[level] : -1;
    }
}
