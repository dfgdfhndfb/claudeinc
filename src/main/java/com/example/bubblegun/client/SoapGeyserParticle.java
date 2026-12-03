package com.example.bubblegun.client;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.SoapZoneEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;

/**
 * The geyser of the soap grenade: an invisible emitter that, for two seconds, shoots a dense column
 * of soap bubbles of all sizes straight up, with droplets raining down around it. All along the column
 * more bubbles are flung out to every side; they sink slowly and land on everything around, covering
 * the ground for a few seconds before they pop, and more are sprinkled evenly over the whole soap zone
 * ({@link SoapZoneEntity}), so the area that hurts is the area covered in bubbles.
 *
 * <p>It runs on the client, so the server sends one particle instead of hundreds. Bubbles leave at
 * 0.45 to 1.1 blocks per tick and lose a tenth of their speed every tick, so the column reaches about
 * ten blocks, after which the bubbles slowly float and pop.
 */
@Environment(EnvType.CLIENT)
public class SoapGeyserParticle extends NoRenderParticle {

    private static final int LIFETIME_TICKS = 40;
    private static final int SMALL_BUBBLES_PER_TICK = 16;
    private static final int BIG_BUBBLES_PER_TICK = 3;
    private static final int DROPLETS_PER_TICK = 4;
    /** Bubbles start inside this radius around the geyser mouth. */
    private static final double MOUTH_RADIUS = 0.35;
    private static final double MIN_RISE_SPEED = 0.45;
    private static final double RISE_SPEED_JITTER = 0.65;
    /** Sideways speed spread: keeps the column narrow but alive. */
    private static final double SIDEWAYS_SPREAD = 0.06;
    /** The column weakens towards the end, so it dies down instead of stopping abruptly. */
    private static final float FADE_FROM = 0.6f;
    private static final double DROPLET_SPEED = 0.25;
    /** Bubbles flung out sideways from the column, which settle on everything around. */
    private static final int SPRAY_PER_TICK = 8;
    /** They leave the column between these heights above the geyser mouth… */
    private static final double SPRAY_MIN_HEIGHT = 1.5;
    private static final double SPRAY_HEIGHT_JITTER = 6.0;
    /** …at these sideways speeds (the far ones land about nine blocks away)… */
    private static final double SPRAY_MIN_SPEED = 0.15;
    private static final double SPRAY_SPEED_JITTER = 0.3;
    /** …and with a little lift. */
    private static final double SPRAY_MIN_LIFT = 0.02;
    private static final double SPRAY_LIFT_JITTER = 0.13;
    /** Bubbles sprinkled evenly over the whole soap zone, so its full area is covered. */
    private static final int COVER_PER_TICK = 6;
    private static final double COVER_MIN_HEIGHT = 2.0;
    private static final double COVER_HEIGHT_JITTER = 4.0;
    private static final double COVER_DRIFT = 0.03;

    protected SoapGeyserParticle(ClientWorld world, double x, double y, double z) {
        super(world, x, y, z);
        this.maxAge = LIFETIME_TICKS;
    }

    @Override
    public void tick() {
        super.tick();
        if (!isAlive()) {
            return;
        }
        float progress = (float) age / maxAge;
        float strength = progress < FADE_FROM ? 1.0f : 1.0f - (progress - FADE_FROM) / (1.0f - FADE_FROM);

        emit(ModParticles.SOAP_BUBBLE, Math.round(SMALL_BUBBLES_PER_TICK * strength), strength);
        emit(ModParticles.BIG_SOAP_BUBBLE, Math.round(BIG_BUBBLES_PER_TICK * strength), strength);
        spray(Math.round(SPRAY_PER_TICK * strength));
        cover(COVER_PER_TICK);
        for (int i = 0; i < DROPLETS_PER_TICK; i++) {
            world.addParticle(ParticleTypes.SPLASH,
                    x + random.nextGaussian() * MOUTH_RADIUS * 2, y + random.nextDouble(),
                    z + random.nextGaussian() * MOUTH_RADIUS * 2,
                    random.nextGaussian() * DROPLET_SPEED, DROPLET_SPEED, random.nextGaussian() * DROPLET_SPEED);
        }
    }

    private void spray(int count) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = SPRAY_MIN_SPEED + random.nextDouble() * SPRAY_SPEED_JITTER;
            world.addParticle(ModParticles.SETTLING_SOAP_BUBBLE,
                    x, y + SPRAY_MIN_HEIGHT + random.nextDouble() * SPRAY_HEIGHT_JITTER, z,
                    Math.cos(angle) * speed, SPRAY_MIN_LIFT + random.nextDouble() * SPRAY_LIFT_JITTER,
                    Math.sin(angle) * speed);
        }
    }

    /** Sprinkles bubbles evenly over the disc of the soap zone; they sink and settle on whatever is there. */
    private void cover(int count) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            // The square root spreads the bubbles evenly over the area instead of bunching them in the middle.
            double distance = Math.sqrt(random.nextDouble()) * SoapZoneEntity.RADIUS;
            world.addParticle(ModParticles.SETTLING_SOAP_BUBBLE,
                    x + Math.cos(angle) * distance, y + COVER_MIN_HEIGHT + random.nextDouble() * COVER_HEIGHT_JITTER,
                    z + Math.sin(angle) * distance,
                    random.nextGaussian() * COVER_DRIFT, 0.0, random.nextGaussian() * COVER_DRIFT);
        }
    }

    private void emit(SimpleParticleType type, int count, float strength) {
        for (int i = 0; i < count; i++) {
            double rise = (MIN_RISE_SPEED + random.nextDouble() * RISE_SPEED_JITTER) * strength;
            world.addParticle(type,
                    x + random.nextGaussian() * MOUTH_RADIUS, y, z + random.nextGaussian() * MOUTH_RADIUS,
                    random.nextGaussian() * SIDEWAYS_SPREAD, rise, random.nextGaussian() * SIDEWAYS_SPREAD);
        }
    }

    /** Creates the geyser emitter; registered on the client in {@link BubbleGunClient}. */
    @Environment(EnvType.CLIENT)
    public static class Factory implements ParticleFactory<SimpleParticleType> {

        @Override
        public Particle createParticle(SimpleParticleType parameters, ClientWorld world,
                                       double x, double y, double z,
                                       double velocityX, double velocityY, double velocityZ) {
            return new SoapGeyserParticle(world, x, y, z);
        }
    }
}
