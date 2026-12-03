package com.example.bubblegun.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;

/**
 * A soap bubble that flies off in the direction it was given, slows down with air drag,
 * drifts slightly upwards, fades out and pops at the end of its life.
 */
@Environment(EnvType.CLIENT)
public class SoapBubbleParticle extends SpriteBillboardParticle {

    private static final int MIN_LIFETIME_TICKS = 18;
    private static final int LIFETIME_JITTER_TICKS = 14;
    private static final int FADE_TICKS = 6;
    private static final float MIN_SCALE = 0.06f;
    private static final float SCALE_JITTER = 0.06f;
    /** Bubbles are see-through so that they do not block the view. */
    private static final float MAX_ALPHA = 0.6f;
    /** Share of the velocity kept every tick. */
    private static final float DRAG = 0.9f;
    /** Negative gravity: the bubble slowly rises. */
    private static final float BUOYANCY = -0.05f;

    /** Settling bubbles live long enough to drift down, land and rest a while before they pop. */
    private static final int SETTLE_MIN_LIFETIME_TICKS = 80;
    private static final int SETTLE_LIFETIME_JITTER_TICKS = 80;
    /** Settling bubbles keep more of their speed, so they sail out from the geyser. */
    private static final float SETTLE_DRAG = 0.95f;
    /** Light gravity: with the drag above they sink at about one block per second. */
    private static final float SETTLE_GRAVITY = 0.06f;

    private boolean popped;

    protected SoapBubbleParticle(ClientWorld world, double x, double y, double z,
                                 double velocityX, double velocityY, double velocityZ,
                                 SpriteProvider spriteProvider) {
        super(world, x, y, z);
        // The constructor with a velocity would normalize and randomize it, so it is set here.
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        this.velocityZ = velocityZ;
        this.velocityMultiplier = DRAG;
        this.gravityStrength = BUOYANCY;
        this.maxAge = MIN_LIFETIME_TICKS + this.random.nextInt(LIFETIME_JITTER_TICKS);
        this.scale = MIN_SCALE + this.random.nextFloat() * SCALE_JITTER;
        this.setAlpha(MAX_ALPHA);
        this.setSprite(spriteProvider);
    }

    /** Turns this bubble into a settling one: it sinks slowly, lands on whatever is below and rests there. */
    private SoapBubbleParticle settle() {
        this.maxAge = SETTLE_MIN_LIFETIME_TICKS + this.random.nextInt(SETTLE_LIFETIME_JITTER_TICKS);
        this.velocityMultiplier = SETTLE_DRAG;
        this.gravityStrength = SETTLE_GRAVITY;
        return this;
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        if (!popped && age + 1 >= maxAge) {
            popped = true;
            world.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0.0, 0.0, 0.0);
        }

        super.tick();

        if (isAlive()) {
            int remaining = maxAge - age;
            if (remaining < FADE_TICKS) {
                setAlpha(MAX_ALPHA * Math.max(0.0f, (float) remaining / FADE_TICKS));
            }
        }
    }

    /** Creates {@link SoapBubbleParticle}s; registered on the client in {@link BubbleGunClient}. */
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
            return new SoapBubbleParticle(world, x, y, z, velocityX, velocityY, velocityZ, spriteProvider);
        }
    }

    /** Creates settling soap bubbles of random size that sink, land around and cover everything nearby. */
    @Environment(EnvType.CLIENT)
    public static class SettlingFactory implements ParticleFactory<SimpleParticleType> {

        private static final float MIN_GROWTH = 1.0f;
        private static final float GROWTH_JITTER = 1.8f;

        private final SpriteProvider spriteProvider;

        public SettlingFactory(SpriteProvider spriteProvider) {
            this.spriteProvider = spriteProvider;
        }

        @Override
        public Particle createParticle(SimpleParticleType parameters, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            float growth = MIN_GROWTH + world.getRandom().nextFloat() * GROWTH_JITTER;
            return new SoapBubbleParticle(world, x, y, z, velocityX, velocityY, velocityZ, spriteProvider)
                    .settle()
                    .scale(growth);
        }
    }

    /** Creates big soap bubbles: the normal particle grown by a random factor. */
    @Environment(EnvType.CLIENT)
    public static class BigFactory implements ParticleFactory<SimpleParticleType> {

        private static final float MIN_GROWTH = 2.0f;
        private static final float GROWTH_JITTER = 2.0f;

        private final SpriteProvider spriteProvider;

        public BigFactory(SpriteProvider spriteProvider) {
            this.spriteProvider = spriteProvider;
        }

        @Override
        public Particle createParticle(SimpleParticleType parameters, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            float growth = MIN_GROWTH + world.getRandom().nextFloat() * GROWTH_JITTER;
            return new SoapBubbleParticle(world, x, y, z, velocityX, velocityY, velocityZ, spriteProvider)
                    .scale(growth);
        }
    }
}
