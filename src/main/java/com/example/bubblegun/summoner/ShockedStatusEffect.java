package com.example.bubblegun.summoner;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;

/**
 * Shocked by an electric bubble: a small zap of damage every second while it lasts (more per level), with a
 * crackle of sparks.
 */
public class ShockedStatusEffect extends StatusEffect {

    private static final int COLOR = 0x9BE7FF;
    private static final int INTERVAL_TICKS = 20;
    private static final float DAMAGE = 0.75f;

    public ShockedStatusEffect() {
        super(StatusEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return duration % INTERVAL_TICKS == 0;
    }

    @Override
    public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
        if (entity.getWorld() instanceof ServerWorld world) {
            entity.damage(world.getDamageSources().magic(), DAMAGE * (amplifier + 1));
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getBodyY(0.6), entity.getZ(),
                    6, entity.getWidth() / 2, entity.getHeight() / 3, entity.getWidth() / 2, 0.1);
        }
        return true;
    }
}
