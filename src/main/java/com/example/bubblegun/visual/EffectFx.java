package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModSounds;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The mod's status effects (being soaked) taking hold and wearing off: soap splats onto the creature with a
 * fizz, and when it wears off the droplets are shaken away with a few pops. Effects of the game are left alone.
 * The same creature shows this at most once every two seconds, so walking through puddles does not chatter.
 */
public final class EffectFx {

    private static final long MIN_GAP_TICKS = 40L;
    private static final Map<LivingEntity, Long> LAST_SHOWN = new WeakHashMap<>();

    private EffectFx() {
    }

    /** An effect was put on {@code entity}. */
    public static void onApplied(LivingEntity entity, StatusEffectInstance effect) {
        if (!(entity.getWorld() instanceof ServerWorld world) || !isOwn(effect) || tooSoon(entity, world)) {
            return;
        }
        Vec3d center = entity.getPos().add(0.0, entity.getHeight() * 0.6, 0.0);
        double spread = Math.max(0.2, entity.getWidth() * 0.4);
        VisualFx.burst(world, center, BubbleParticles.SOAP_DROPLET, 6, spread, 0.12);
        VisualFx.burst(world, center, BubbleParticles.FOAM_FLAKE, 5, spread, 0.05);
        world.playSound(null, center.x, center.y, center.z, ModSounds.FX_EFFECT_ON, entity.getSoundCategory(), 0.5f,
                0.95f + world.getRandom().nextFloat() * 0.1f);
    }

    /** An effect came off {@code entity} (ran out or was cleared). */
    public static void onRemoved(LivingEntity entity, StatusEffectInstance effect) {
        if (!(entity.getWorld() instanceof ServerWorld world) || !isOwn(effect) || !entity.isAlive()
                || tooSoon(entity, world)) {
            return;
        }
        Vec3d center = entity.getPos().add(0.0, entity.getHeight() * 0.5, 0.0);
        VisualFx.ring(world, center, Math.max(0.3, entity.getWidth() * 0.6), BubbleParticles.SOAP_DROPLET, 8, 0.12);
        VisualFx.burst(world, center, BubbleParticles.BUBBLE_POP, 3, entity.getWidth() * 0.4, 0.0);
        world.playSound(null, center.x, center.y, center.z, ModSounds.FX_EFFECT_OFF, SoundCategory.NEUTRAL, 0.4f,
                1.0f + world.getRandom().nextFloat() * 0.1f);
    }

    private static boolean isOwn(StatusEffectInstance effect) {
        return effect.getEffectType().getKey()
                .map(key -> BubbleGunMod.MOD_ID.equals(key.getValue().getNamespace())).orElse(false);
    }

    private static boolean tooSoon(LivingEntity entity, ServerWorld world) {
        long now = world.getTime();
        Long last = LAST_SHOWN.get(entity);
        if (last != null && now - last < MIN_GAP_TICKS && now >= last) {
            return true;
        }
        LAST_SHOWN.put(entity, now);
        return false;
    }
}
