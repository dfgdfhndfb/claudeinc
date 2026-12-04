package com.example.bubblegun.effect;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.network.SoakedSync;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;

/**
 * The creature is covered with soapy water: it moves slower and runs out of air
 * like under water, and once the air is gone it takes drowning damage.
 */
public class SoakedStatusEffect extends StatusEffect {

    private static final int COLOR = 0x4FB8F2;
    /** Movement speed change (-35 %). */
    private static final double SLOWDOWN = -0.35;
    /** On land the game gives air back every tick; this is the amount it adds. */
    private static final int LAND_AIR_RECOVERY = 4;
    /**
     * Net air loss per tick on top of the recovery above: a full air bar (300) lasts 7.5 seconds, longer than
     * one soaking, so only repeated soaking makes a creature choke.
     */
    private static final int NET_AIR_LOSS = 2;
    private static final int DROWN_INTERVAL_TICKS = 20;
    private static final float DROWN_DAMAGE = 1.0f;

    public SoakedStatusEffect() {
        super(StatusEffectCategory.HARMFUL, COLOR);
        addAttributeModifier(
                EntityAttributes.GENERIC_MOVEMENT_SPEED,
                Identifier.of(BubbleGunMod.MOD_ID, "effect.soaked"),
                SLOWDOWN,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return true;
    }

    @Override
    public void onApplied(LivingEntity entity, int amplifier) {
        super.onApplied(entity, amplifier);
        // Show the soap film to everybody around right away instead of at the next periodic update.
        SoakedSync.broadcast(entity);
    }

    @Override
    public boolean applyUpdateEffect(LivingEntity entity, int amplifier) {
        if (entity.age % SoakedSync.BROADCAST_INTERVAL_TICKS == 0) {
            SoakedSync.broadcast(entity);
        }
        // Water breathers and creatures that really are under water are handled by vanilla.
        if (entity.canBreatheInWater() || entity.isSubmergedIn(FluidTags.WATER)) {
            return true;
        }

        int air = entity.getAir() - (LAND_AIR_RECOVERY + NET_AIR_LOSS);
        if (air > 0) {
            entity.setAir(air);
            return true;
        }

        entity.setAir(0);
        if (entity.age % DROWN_INTERVAL_TICKS == 0) {
            entity.damage(entity.getDamageSources().drown(), DROWN_DAMAGE);
        }
        return true;
    }
}
