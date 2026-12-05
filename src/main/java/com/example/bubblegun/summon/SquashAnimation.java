package com.example.bubblegun.summon;

import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/**
 * Client-side squash and wobble of a soft body (the slimes): when it lands it flattens and spreads, then wobbles
 * back, splashing soap droplets and foam; while it crawls it leaves a few flakes of foam behind. Purely visual.
 */
public final class SquashAnimation {

    /** Landing faster than this (blocks per tick, downwards) squashes the body. */
    private static final double LANDING_SPEED = 0.12;
    private static final int SQUASH_TICKS = 12;
    /** Wobbles of the spring back, over the squash. */
    private static final float WOBBLES = 1.5f;
    private static final double CRAWL_SPEED_SQUARED = 4.0e-4;
    private static final float CRAWL_FLAKE_CHANCE = 0.25f;
    private static final int SPLASH_DROPLETS = 5;
    private static final int SPLASH_FLAKES = 3;

    private boolean wasOnGround = true;
    private double lastVerticalSpeed;
    private int ticks;
    private float strength;

    /**
     * Follows the body for one client tick: notices landings and sheds the crawling flakes.
     *
     * @param body the soft creature
     */
    public void tick(Entity body) {
        if (ticks > 0) {
            ticks--;
        }
        World world = body.getWorld();
        boolean onGround = body.isOnGround();
        if (onGround && !wasOnGround && lastVerticalSpeed < -LANDING_SPEED) {
            strength = (float) MathHelper.clamp(-lastVerticalSpeed * 2.5, 0.35, 1.0);
            ticks = SQUASH_TICKS;
            splash(world, body);
        }
        if (onGround && !body.isInvisible() && VisualConfig.get().trails()
                && body.getVelocity().horizontalLengthSquared() > CRAWL_SPEED_SQUARED
                && world.getRandom().nextFloat() < CRAWL_FLAKE_CHANCE) {
            world.addParticle(BubbleParticles.FOAM_FLAKE, body.getParticleX(0.5), body.getY() + 0.05,
                    body.getParticleZ(0.5), 0.0, 0.0, 0.0);
        }
        wasOnGround = onGround;
        // The client's own idea of the speed: the position change since last tick.
        lastVerticalSpeed = body.getY() - body.prevY;
    }

    /**
     * How squashed the body is right now: positive flattens it, negative stretches it (the wobble back), 0 at
     * rest.
     */
    public float squash(float tickDelta) {
        if (ticks <= 0) {
            return 0.0f;
        }
        float progress = MathHelper.clamp(1.0f - (ticks - tickDelta) / SQUASH_TICKS, 0.0f, 1.0f);
        return strength * (1.0f - progress) * MathHelper.cos(progress * WOBBLES * MathHelper.PI);
    }

    private static void splash(World world, Entity body) {
        Random random = world.getRandom();
        VisualConfig config = VisualConfig.get();
        for (int i = 0; i < config.count(SPLASH_DROPLETS); i++) {
            world.addParticle(BubbleParticles.SOAP_DROPLET, body.getParticleX(0.6), body.getY() + 0.1,
                    body.getParticleZ(0.6), (random.nextFloat() - 0.5f) * 0.2, 0.15 + random.nextFloat() * 0.1,
                    (random.nextFloat() - 0.5f) * 0.2);
        }
        for (int i = 0; i < config.count(SPLASH_FLAKES); i++) {
            world.addParticle(BubbleParticles.FOAM_FLAKE, body.getParticleX(0.7), body.getY() + 0.1,
                    body.getParticleZ(0.7), (random.nextFloat() - 0.5f) * 0.1, 0.05, (random.nextFloat() - 0.5f) * 0.1);
        }
    }
}
