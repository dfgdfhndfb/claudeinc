package com.example.bubblegun.summoner.whip;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;

/**
 * Soap venom, the Serpent Lash's bite: a burning foam that eats at the creature every second, more per level. Unlike
 * poison it spares no one (the undead burn too) and can kill.
 */
public class SoapVenomStatusEffect extends StatusEffect {

    private static final int COLOR = 0x3FD08A;
    private static final int INTERVAL_TICKS = 20;
    /** Damage per second at level I; each level adds as much again. */
    private static final float DAMAGE = 0.8f;

    public SoapVenomStatusEffect() {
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
            world.spawnParticles(ParticleTypes.ITEM_SLIME, entity.getX(), entity.getBodyY(0.5), entity.getZ(),
                    4 + 2 * amplifier, entity.getWidth() / 2, entity.getHeight() / 3, entity.getWidth() / 2, 0.05);
        }
        return true;
    }
}
