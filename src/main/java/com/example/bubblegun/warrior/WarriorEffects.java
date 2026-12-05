package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Status effects of the warrior's heavy weapons.
 *
 * <ul>
 *   <li>Stunned: the creature cannot move or jump, and stars circle its head.</li>
 *   <li>Sundered: its armour is cracked open, 3 points less per level.</li>
 * </ul>
 */
public final class WarriorEffects {

    /** Armour lost per level of Sundered. */
    public static final double SUNDER_ARMOR = 3.0;

    public static final RegistryEntry<StatusEffect> STUNNED = Registry.registerReference(Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, "stunned"), new StunnedEffect()
                    .addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED,
                            Identifier.of(BubbleGunMod.MOD_ID, "effect.stunned.speed"), -1.0,
                            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(EntityAttributes.GENERIC_JUMP_STRENGTH,
                            Identifier.of(BubbleGunMod.MOD_ID, "effect.stunned.jump"), -1.0,
                            EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final RegistryEntry<StatusEffect> SUNDERED = Registry.registerReference(Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, "sundered"), new SunderedEffect()
                    .addAttributeModifier(EntityAttributes.GENERIC_ARMOR,
                            Identifier.of(BubbleGunMod.MOD_ID, "effect.sundered.armor"), -SUNDER_ARMOR,
                            EntityAttributeModifier.Operation.ADD_VALUE));

    private WarriorEffects() {
    }

    /** Registers the effects (via class loading). Call once during mod initialization. */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered the warrior effects");
    }

    /** Stunned: stars circle the head. */
    private static final class StunnedEffect extends StatusEffect {

        private static final int COLOR = 0xFFE27A;

        StunnedEffect() {
            super(StatusEffectCategory.HARMFUL, COLOR);
        }

        @Override
        public boolean canApplyUpdateEffect(int duration, int amplifier) {
            return duration % 4 == 0;
        }

        @Override
        public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
            if (entity.getWorld() instanceof ServerWorld world) {
                double angle = entity.age * 0.6;
                double radius = entity.getWidth() * 0.6 + 0.2;
                world.spawnParticles(ParticleTypes.WAX_OFF, entity.getX() + Math.cos(angle) * radius,
                        entity.getY() + entity.getHeight() + 0.25, entity.getZ() + Math.sin(angle) * radius, 1,
                        0.0, 0.0, 0.0, 0.0);
            }
            return true;
        }
    }

    /** Sundered: now and then a chip flies off the cracked armour. */
    private static final class SunderedEffect extends StatusEffect {

        private static final int COLOR = 0xFF6A3D;

        SunderedEffect() {
            super(StatusEffectCategory.HARMFUL, COLOR);
        }

        @Override
        public boolean canApplyUpdateEffect(int duration, int amplifier) {
            return duration % 10 == 0;
        }

        @Override
        public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
            if (entity.getWorld() instanceof ServerWorld world) {
                world.spawnParticles(ParticleTypes.CRIT, entity.getX(), entity.getBodyY(0.6), entity.getZ(),
                        2 + amplifier, entity.getWidth() / 2, entity.getHeight() / 3, entity.getWidth() / 2, 0.05);
            }
            return true;
        }
    }
}
