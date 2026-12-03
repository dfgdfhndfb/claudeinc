package com.example.bubblegun.client;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.SoapZoneEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.util.math.MathHelper;

/**
 * A puff of soap fog: a big, soft, pastel cloud that drifts slowly, fades in and fades out.
 * {@link Emitter} fills the soap zone of a grenade with them for as long as the zone lasts.
 */
@Environment(EnvType.CLIENT)
public class SoapFogParticle extends SpriteBillboardParticle {

    private static final int MIN_LIFETIME_TICKS = 40;
    private static final int LIFETIME_JITTER_TICKS = 30;
    private static final int FADE_IN_TICKS = 10;
    private static final int FADE_OUT_TICKS = 20;
    /** Fog stays see-through, so the fight inside is still visible. */
    private static final float MAX_ALPHA = 0.32f;
    /** Size of the puff, as the particle scale: roughly two to four blocks across. */
    private static final float MIN_SCALE = 1.0f;
    private static final float SCALE_JITTER = 1.0f;
    private static final double DRIFT = 0.012;
    private static final double RISE = 0.004;
    /** Pastel tints of the toy palette: mint, sky blue and pink, as red, green, blue fractions. */
    private static final float[][] TINTS = {
        {0.80f, 1.00f, 0.95f},
        {0.80f, 0.92f, 1.00f},
        {1.00f, 0.86f, 0.95f},
    };

    protected SoapFogParticle(ClientWorld world, double x, double y, double z, SpriteProvider spriteProvider) {
        super(world, x, y, z);
        this.velocityX = random.nextGaussian() * DRIFT;
        this.velocityY = RISE;
        this.velocityZ = random.nextGaussian() * DRIFT;
        this.velocityMultiplier = 1.0f;
        this.gravityStrength = 0.0f;
        this.collidesWithWorld = false;
        this.maxAge = MIN_LIFETIME_TICKS + random.nextInt(LIFETIME_JITTER_TICKS);
        this.scale = MIN_SCALE + random.nextFloat() * SCALE_JITTER;
        float[] tint = TINTS[random.nextInt(TINTS.length)];
        setColor(tint[0], tint[1], tint[2]);
        setAlpha(0.0f);
        setSprite(spriteProvider);
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        if (!isAlive()) {
            return;
        }
        float fadeIn = Math.min(1.0f, (float) age / FADE_IN_TICKS);
        float fadeOut = Math.min(1.0f, (float) (maxAge - age) / FADE_OUT_TICKS);
        setAlpha(MAX_ALPHA * MathHelper.clamp(Math.min(fadeIn, fadeOut), 0.0f, 1.0f));
    }

    /** Creates fog puffs; registered on the client in {@link BubbleGunClient}. */
    @Environment(EnvType.CLIENT)
    public static class Factory implements ParticleFactory<SimpleParticleType> {

        private final SpriteProvider spriteProvider;

        public Factory(SpriteProvider spriteProvider) {
            this.spriteProvider = spriteProvider;
        }

        @Override
        public Particle createParticle(SimpleParticleType parameters, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            return new SoapFogParticle(world, x, y, z, spriteProvider);
        }
    }

    /**
     * An invisible emitter that keeps the soap zone filled with fog puffs while the zone lasts.
     * Puffs appear evenly over the zone, low over the ground; the last ones fade out after the zone ends.
     */
    @Environment(EnvType.CLIENT)
    public static class Emitter extends NoRenderParticle {

        private static final int PUFFS_PER_TICK = 2;
        private static final double MIN_HEIGHT = 0.3;
        private static final double HEIGHT_JITTER = 2.2;

        protected Emitter(ClientWorld world, double x, double y, double z) {
            super(world, x, y, z);
            this.maxAge = SoapZoneEntity.LIFETIME_TICKS;
        }

        @Override
        public void tick() {
            super.tick();
            if (!isAlive()) {
                return;
            }
            for (int i = 0; i < PUFFS_PER_TICK; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                // The square root spreads the puffs evenly over the area instead of bunching them in the middle.
                double distance = Math.sqrt(random.nextDouble()) * SoapZoneEntity.RADIUS;
                world.addParticle(ModParticles.SOAP_FOG,
                        x + Math.cos(angle) * distance, y + MIN_HEIGHT + random.nextDouble() * HEIGHT_JITTER,
                        z + Math.sin(angle) * distance, 0.0, 0.0, 0.0);
            }
        }

        /** Creates the fog emitter; registered on the client in {@link BubbleGunClient}. */
        @Environment(EnvType.CLIENT)
        public static class Factory implements ParticleFactory<SimpleParticleType> {

            @Override
            public Particle createParticle(SimpleParticleType parameters, ClientWorld world,
                                           double x, double y, double z,
                                           double velocityX, double velocityY, double velocityZ) {
                return new Emitter(world, x, y, z);
            }
        }
    }
}
