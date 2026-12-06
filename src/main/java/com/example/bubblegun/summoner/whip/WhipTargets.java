package com.example.bubblegun.summoner.whip;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;
import org.jetbrains.annotations.Nullable;

/**
 * How the whips treat bosses and other great creatures: their crowd control (slowing, binding, stopping time) is
 * shorter and weaker on them, so a whip can hinder a boss but never lock it in place.
 */
public final class WhipTargets {

    /** Creatures with at least this much health count as bosses even outside the {@code c:bosses} tag. */
    public static final float BOSS_HEALTH = 150.0f;
    /** The strongest level of a hindering effect a boss takes (slowness II). */
    public static final int BOSS_MAX_AMPLIFIER = 1;
    /** The share of a hindering effect's duration a boss takes. */
    public static final float BOSS_DURATION_SHARE = 0.5f;

    private WhipTargets() {
    }

    /** Whether the creature is a boss: tagged {@code c:bosses} (the Ender Dragon, the Wither) or this strong. */
    public static boolean isBoss(LivingEntity target) {
        return target.getType().isIn(ConventionalEntityTypeTags.BOSSES) || target.getMaxHealth() >= BOSS_HEALTH;
    }

    /**
     * Hinders the creature with the effect: as given on ordinary creatures, shorter and at most level
     * {@value #BOSS_MAX_AMPLIFIER} + 1 on bosses.
     *
     * @param ticks     how long, in ticks; must be positive.
     * @param amplifier the effect's level minus one; must not be negative.
     * @param source    who hinders it (for the effect's attribution), or null.
     * @throws IllegalArgumentException if ticks or amplifier is out of range.
     */
    public static void hinder(LivingEntity target, RegistryEntry<StatusEffect> effect, int ticks, int amplifier,
                              @Nullable Entity source) {
        if (ticks <= 0 || amplifier < 0) {
            throw new IllegalArgumentException("a hindering effect needs positive ticks and a level, got " + ticks
                    + " ticks at " + amplifier);
        }
        if (isBoss(target)) {
            ticks = Math.max(1, Math.round(ticks * BOSS_DURATION_SHARE));
            amplifier = Math.min(amplifier, BOSS_MAX_AMPLIFIER);
        }
        target.addStatusEffect(new StatusEffectInstance(effect, ticks, amplifier), source);
    }
}
