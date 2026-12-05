package com.example.bubblegun.client.visual;

import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Particles shed by a weapon moving fast, on top of its glowing ribbon: sparks in the colours of a blade, motes
 * of force off blunt weapons, foam flakes and soap droplets off the mop, bubbles off the bubble weapons, a
 * rainbow off legendary ones. Callers check the trails setting; this only paces the particles (a few per second
 * of a swing, whatever the frame rate).
 */
@Environment(EnvType.CLIENT)
public final class TrailFx {

    /** What is moving, so each one is paced on its own. */
    public enum Source {
        WARRIOR_MAIN, WARRIOR_OFF, MOP, CHAKRAM, CHAIN_BLADE
    }

    private static final long EMIT_NANOS = 35_000_000L;
    private static final long STALE_NANOS = 2_000_000_000L;
    private static final int PRUNE_SIZE = 64;
    private static final float DRIFT = 0.015f;
    private static final float RAINBOW_SPEED = 0.6f;

    private static final Map<Long, Long> LAST_EMITTED = new HashMap<>();

    private TrailFx() {
    }

    /**
     * Sheds a particle at {@code x, y, z} (world space) if it is time for {@code source} number {@code id}.
     *
     * @param look the weapon's look; nothing is shed if it is {@code null}
     */
    public static void emit(Source source, long id, double x, double y, double z,
                            @Nullable WeaponVisuals.Look look) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (look == null || client.world == null || client.isPaused()) {
            return;
        }
        long now = System.nanoTime();
        long key = id * Source.values().length + source.ordinal();
        Long last = LAST_EMITTED.get(key);
        if (last != null && now - last < EMIT_NANOS) {
            return;
        }
        LAST_EMITTED.put(key, now);
        if (LAST_EMITTED.size() > PRUNE_SIZE) {
            LAST_EMITTED.values().removeIf(time -> now - time > STALE_NANOS);
        }
        Random random = client.world.getRandom();
        client.world.addParticle(particle(look, random, now), x, y, z, drift(random), drift(random), drift(random));
    }

    /** The particle a weapon of {@code look} sheds. */
    private static ParticleEffect particle(WeaponVisuals.Look look, Random random, long now) {
        boolean second = random.nextFloat() < 0.35f;
        int color = second ? look.secondary() : look.accent();
        if (look.legendary()) {
            return BubbleParticles.MAGIC_SPARK.of(VisualPalette.rainbow(now / 1.0e9f * RAINBOW_SPEED
                    + random.nextFloat() * 0.2f), 0.7f);
        }
        return switch (look.family()) {
            case BLADE -> BubbleParticles.MAGIC_SPARK.of(color, 0.6f);
            case BLUNT -> second ? BubbleParticles.DUST_MOTE : BubbleParticles.ENERGY_MOTE.of(look.accent());
            case MAGIC -> BubbleParticles.ENERGY_MOTE.of(color);
            case BUBBLE -> second ? BubbleParticles.GLOWING_BUBBLE.of(look.accent(), 0.7f)
                    : BubbleParticles.TINY_BUBBLE;
            case FOAM -> second ? BubbleParticles.SOAP_DROPLET : BubbleParticles.FOAM_FLAKE;
        };
    }

    private static double drift(Random random) {
        return (random.nextFloat() - 0.5f) * 2.0f * DRIFT;
    }
}
