package com.example.bubblegun.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/**
 * Which creatures count as bosses for the mod's control effects (holds, slows, stuns are shorter or weaker on
 * them): the ender dragon, the wither, other mods' bosses in the conventional {@code c:bosses} tag, and anything
 * with a boss's health.
 */
public final class Bosses {

    /** Entity types of other mods' bosses (the conventional tag). */
    public static final TagKey<EntityType<?>> TAG = TagKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of("c", "bosses"));
    /** A creature with this much health or more counts as a boss. */
    public static final float BOSS_HEALTH = 150.0f;

    private Bosses() {
    }

    /** Whether a creature is a boss. */
    public static boolean isBoss(LivingEntity creature) {
        return creature instanceof EnderDragonEntity || creature instanceof WitherEntity
                || creature.getType().isIn(TAG) || creature.getMaxHealth() >= BOSS_HEALTH;
    }
}
