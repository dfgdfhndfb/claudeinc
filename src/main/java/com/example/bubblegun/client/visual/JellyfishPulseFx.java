package com.example.bubblegun.client.visual;

import com.example.bubblegun.client.anim.motion.JellyfishMotion;
import com.example.bubblegun.client.summon.BubbleJellyfishModel;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.KamikazeJellyfishEntity;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.CreatureVisuals;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The jet of the jellyfish minions' swimming: each time the bell contracts, a few bubbles are pushed out below
 * it and a glow in its colour drifts off, in step with the model's stroke. The kamikaze puffs smoke and embers
 * instead.
 */
@Environment(EnvType.CLIENT)
public final class JellyfishPulseFx {

    /** Ticks into the stroke at which the bell has pushed its water out. */
    private static final float JET_AT = 5.0f;
    private static final int JET_BUBBLES = 3;
    private static final double JET_SPEED = 0.06;

    private static final Map<BubbleJellyfishEntity, Integer> LAST_STROKE = new WeakHashMap<>();

    private JellyfishPulseFx() {
    }

    /** Called when a jellyfish is drawn: sheds its jet once per stroke. */
    public static void onRender(BubbleJellyfishEntity jellyfish, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.isPaused() || jellyfish.isInvisible()) {
            return;
        }
        float time = jellyfish.age + tickDelta + jellyfish.getId() * BubbleJellyfishModel.PHASE_PER_ID;
        int stroke = MathHelper.floor((time - JET_AT) / JellyfishMotion.PULSE_TICKS);
        Integer last = LAST_STROKE.put(jellyfish, stroke);
        if (last == null || last == stroke) {
            return;
        }
        World world = jellyfish.getWorld();
        Random random = world.getRandom();
        CreatureVisuals.Look look = CreatureVisuals.own(jellyfish);
        boolean kamikaze = jellyfish instanceof KamikazeJellyfishEntity;
        double y = jellyfish.getY() + jellyfish.getHeight() * 0.25;
        for (int i = 0; i < VisualConfig.get().count(JET_BUBBLES); i++) {
            world.addParticle(kamikaze ? BubbleParticles.SMOKE_WISP.of(0x6A6470, 0.5f) : BubbleParticles.TINY_BUBBLE,
                    jellyfish.getParticleX(0.3), y, jellyfish.getParticleZ(0.3),
                    (random.nextFloat() - 0.5f) * 0.03, -JET_SPEED * (0.5 + random.nextFloat()),
                    (random.nextFloat() - 0.5f) * 0.03);
        }
        world.addParticle(BubbleParticles.GLOWING_BUBBLE.of(look.primary(), 0.8f), jellyfish.getParticleX(0.4),
                jellyfish.getY() + jellyfish.getHeight() * 0.6, jellyfish.getParticleZ(0.4), 0.0, 0.01, 0.0);
    }
}
