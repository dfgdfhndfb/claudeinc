package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Status effects of the ranger class. Poison and shock reuse the summoner's {@code soap_venom} and {@code shocked};
 * the ranger adds its mark:
 *
 * <ul>
 *   <li>Ranger Mark: a soap mark that makes the creature take {@value #MARK_BONUS_PER_LEVEL} more ranger damage per
 *       level (shares, so 0.05 = 5 %).</li>
 * </ul>
 */
public final class RangerEffects {

    /** Extra ranger damage a marked creature takes per level of the mark. */
    public static final float MARK_BONUS_PER_LEVEL = 0.05f;

    public static final RegistryEntry<StatusEffect> MARK = Registry.registerReference(Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, "ranger_mark"), new MarkEffect());

    private RangerEffects() {
    }

    /** Extra ranger damage {@code target} takes from its mark, as a share (0 when unmarked). */
    public static float markBonus(LivingEntity target) {
        StatusEffectInstance mark = target.getStatusEffect(MARK);
        return mark == null ? 0.0f : MARK_BONUS_PER_LEVEL * (mark.getAmplifier() + 1);
    }

    /** Registers the effects (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered ranger status effects");
    }

    /** The mark: a few glints of soap on the creature now and then. */
    private static final class MarkEffect extends StatusEffect {

        private static final int COLOR = 0x7FE6FF;
        private static final int GLINT_INTERVAL_TICKS = 10;

        MarkEffect() {
            super(StatusEffectCategory.HARMFUL, COLOR);
        }

        @Override
        public boolean canApplyUpdateEffect(int duration, int amplifier) {
            return duration % GLINT_INTERVAL_TICKS == 0;
        }

        @Override
        public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
            int count = VisualConfig.get().count(1 + amplifier);
            if (count > 0 && entity.getWorld() instanceof ServerWorld world) {
                world.spawnParticles(ParticleTypes.GLOW, entity.getX(), entity.getBodyY(0.8), entity.getZ(),
                        count, entity.getWidth() / 3, entity.getHeight() / 4, entity.getWidth() / 3, 0.0);
            }
            return true;
        }
    }
}
