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
 * Independent mastery for a transforming melee/ranged weapon.
 *
 * XP is retained in both tracks. The effective level of the secondary form is capped by the
 * primary form, rather than being erased or having its XP discarded. This lets a player change
 * specialization later without losing the work invested in the other form.
 */
public final class DualFormMastery {
    public static final int MAX_LEVEL = 15;
    private static final int MIN_SECONDARY_CAP = 2;

    public enum Form {
        MELEE, RANGED
    }

    public record Progress(int meleeLevel, int rangedLevel, int meleeCap, int rangedCap,
                           int meleeXp, int rangedXp) {
        public int effectiveMeleeLevel() {
            return Math.min(meleeLevel, meleeCap);
        }

        public int effectiveRangedLevel() {
            return Math.min(rangedLevel, rangedCap);
        }
    }

    public static final AttachmentType<Map<String, Integer>> EXPERIENCE = AttachmentRegistry
            .<Map<String, Integer>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Codec.INT))
            .copyOnDeath()
            .initializer(Map::of)
            .buildAndRegister(Identifier.of(BubbleGunMod.MOD_ID, "dual_form_mastery"));

    private DualFormMastery() {
    }

    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered dual-form weapon mastery ({} levels)", MAX_LEVEL);
    }

    /** Add XP only to the form actually used. Returns the effective level after the award. */
    public static int award(PlayerEntity player, String weaponId, Form form, int amount) {
        if (amount <= 0 || weaponId == null || weaponId.isBlank()) {
            return level(player, weaponId, form);
        }
        Map<String, Integer> data = new HashMap<>(player.getAttachedOrCreate(EXPERIENCE));
        String key = key(weaponId, form);
        int oldXp = Math.max(0, data.getOrDefault(key, 0));
        int newXp = (int) Math.min(Integer.MAX_VALUE, (long) oldXp + amount);
        data.put(key, newXp);
        player.setAttached(EXPERIENCE, Map.copyOf(data));
        return level(player, weaponId, form);
    }

    public static int level(PlayerEntity player, String weaponId, Form form) {
        return rawLevel(experience(player, weaponId, form));
    }

    public static int effectiveLevel(PlayerEntity player, String weaponId, Form form) {
        Progress p = progress(player, weaponId);
        return form == Form.MELEE ? p.effectiveMeleeLevel() : p.effectiveRangedLevel();
    }

    public static int experience(PlayerEntity player, String weaponId, Form form) {
        if (weaponId == null || weaponId.isBlank()) {
            return 0;
        }
        return Math.max(0, player.getAttachedOrCreate(EXPERIENCE).getOrDefault(key(weaponId, form), 0));
    }

    public static Progress progress(PlayerEntity player, String weaponId) {
        int meleeXp = experience(player, weaponId, Form.MELEE);
        int rangedXp = experience(player, weaponId, Form.RANGED);
        int melee = rawLevel(meleeXp);
        int ranged = rawLevel(rangedXp);
        // The more developed form becomes the primary one. The other form remains usable,
        // but its ceiling falls. At least level 2 is always retained as a functional fallback.
        int meleeCap = secondaryCap(ranged);
        int rangedCap = secondaryCap(melee);
        return new Progress(melee, ranged, meleeCap, rangedCap, meleeXp, rangedXp);
    }

    /** XP threshold for reaching the given level (1..15). Smoothly increasing, integer-only. */
    public static int threshold(int level) {
        if (level <= 0) return 0;
        if (level > MAX_LEVEL) return Integer.MAX_VALUE;
        // Triangular progression: 100, 300, 600, ...; the final ranks require meaningful continued use.
        return 100 * level * (level + 1) / 2;
    }

    public static int rawLevel(int xp) {
        int level = 0;
        while (level < MAX_LEVEL && xp >= threshold(level + 1)) {
            level++;
        }
        return level;
    }

    /**
     * A level-1 primary form leaves the other form uncapped. Each primary rank then removes
     * one rank from the secondary ceiling; the ceiling never falls below level 2.
     * For a five-rank display this yields 1→5, 2→4, 3→3, 4→2, 5→2.
     */
    public static int secondaryCap(int primaryLevel) {
        if (primaryLevel <= 1) return MAX_LEVEL;
        return Math.max(MIN_SECONDARY_CAP, MAX_LEVEL - primaryLevel + 1);
    }

    private static String key(String weaponId, Form form) {
        return weaponId + ":" + form.name().toLowerCase(java.util.Locale.ROOT);
    }
}
