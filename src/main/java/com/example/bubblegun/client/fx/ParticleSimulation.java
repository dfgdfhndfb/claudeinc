package com.example.bubblegun.client.fx;

/**
 * Moves every particle in a {@link ParticlePool} forward in time: following, circling, gravity, drag, turbulence,
 * bouncing off blocks, spinning, ribbon trails, ageing and dying. Allocates nothing per step.
 *
 * <p>A particle that follows something keeps following while {@link FxSources} can find it; once it cannot (the
 * creature died, the projectile hit something, the chunk unloaded) the particle stays where it was, stops circling
 * and fades out within {@link #ORPHAN_FADE} seconds.
 *
 * <p>Particles that die are reported to the {@link Deaths} listener after the whole step, so the listener may spawn
 * new particles (a bubble's splash) into the same pool.
 */
public final class ParticleSimulation {

    /** The longest step taken at once, seconds: a frame hitch must not throw particles through walls. */
    public static final float MAX_STEP = 0.25f;
    /** How long a particle that lost what it followed takes to fade out, seconds. */
    public static final float ORPHAN_FADE = 0.5f;
    /** How often a ribbon records a trail point, seconds. */
    public static final float TRAIL_INTERVAL = 1.0f / 40.0f;
    /** How much sideways speed a particle keeps each time it lands on a block. */
    public static final float GROUND_FRICTION = 0.6f;

    private static final float TURN = (float) (Math.PI * 2.0);

    /** Told about particles that died of old age, after the step that killed them. */
    @FunctionalInterface
    public interface Deaths {
        /**
         * @param particle what died
         * @param x        where, world x
         * @param y        where, world y
         * @param z        where, world z
         * @param scale    its size multiplier
         * @param tint     its tint, 0xAARRGGBB
         */
        void died(FxEffect.Particle particle, float x, float y, float z, float scale, int tint);
    }

    private final FxEffect.Particle[] deadParticle;
    private final float[] deadPosition;
    private final float[] deadScale;
    private final int[] deadTint;
    private final float[] state = new float[FxSources.SIZE];
    private float clock;

    /**
     * @param capacity the capacity of the pool it will run (bounds the deaths reported per step)
     */
    public ParticleSimulation(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be above 0, not " + capacity);
        }
        deadParticle = new FxEffect.Particle[capacity];
        deadPosition = new float[capacity * 3];
        deadScale = new float[capacity];
        deadTint = new int[capacity];
    }

    /** Seconds simulated so far (drives turbulence). */
    public float clock() {
        return clock;
    }

    /**
     * Advances every particle by {@code seconds}. A step that is not a number or not above 0 (a paused game, a
     * clock that went backwards) does nothing; a long one is cut to {@link #MAX_STEP}.
     *
     * @param pool     the particles
     * @param seconds  how long, seconds
     * @param sources  where followed things are
     * @param collider which blocks are solid
     * @param deaths   told about particles that died of old age (not about ones that faded after losing their source)
     * @throws IllegalArgumentException if the pool is larger than this simulation was made for
     */
    public void step(ParticlePool pool, float seconds, FxSources sources, FxCollider collider, Deaths deaths) {
        if (pool.capacity() > deadScale.length) {
            throw new IllegalArgumentException("pool of " + pool.capacity() + " is larger than " + deadScale.length);
        }
        if (!(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        float dt = Math.min(seconds, MAX_STEP);
        clock += dt;
        int dead = 0;
        for (int slot = pool.size() - 1; slot >= 0; slot--) {
            FxEffect.Particle particle = pool.definition[slot];
            pool.age[slot] += dt;
            follow(pool, slot, sources);
            move(pool, slot, particle, dt, collider);
            pool.angle[slot] += pool.spin[slot] * dt;
            if (particle.kind() == FxEffect.Kind.RIBBON) {
                pool.trailTimer[slot] += dt;
                if (pool.trailLength[slot] == 0 || pool.trailTimer[slot] >= TRAIL_INTERVAL) {
                    pool.trailTimer[slot] = 0.0f;
                    pool.pushTrail(slot, pool.worldX(slot), pool.worldY(slot), pool.worldZ(slot));
                }
            }
            boolean faded = false;
            if (pool.fade[slot] >= 0.0f) {
                pool.fade[slot] -= dt;
                faded = pool.fade[slot] <= 0.0f;
            }
            if (pool.age[slot] >= pool.life[slot]) {
                deadParticle[dead] = particle;
                deadPosition[dead * 3] = pool.worldX(slot);
                deadPosition[dead * 3 + 1] = pool.worldY(slot);
                deadPosition[dead * 3 + 2] = pool.worldZ(slot);
                deadScale[dead] = pool.scale[slot];
                deadTint[dead] = pool.tint[slot];
                dead++;
                pool.remove(slot);
            } else if (faded) {
                pool.remove(slot);
            }
        }
        for (int index = 0; index < dead; index++) {
            FxEffect.Particle particle = deadParticle[index];
            deadParticle[index] = null;
            deaths.died(particle, deadPosition[index * 3], deadPosition[index * 3 + 1], deadPosition[index * 3 + 2],
                    deadScale[index], deadTint[index]);
        }
    }

    /** Moves the anchor of a following particle to its source, or lets it go once the source is gone. */
    private void follow(ParticlePool pool, int slot, FxSources sources) {
        Object target = pool.source[slot];
        if (target == null) {
            return;
        }
        if (sources.locate(target, state)) {
            pool.anchorX[slot] = state[FxSources.X];
            pool.anchorY[slot] = state[FxSources.Y] + state[FxSources.HEIGHT] * 0.5f;
            pool.anchorZ[slot] = state[FxSources.Z];
            return;
        }
        // Gone: freeze it where it is, in world space, and let it fade.
        pool.x[slot] += pool.anchorX[slot] + pool.orbitX[slot];
        pool.y[slot] += pool.anchorY[slot];
        pool.z[slot] += pool.anchorZ[slot] + pool.orbitZ[slot];
        pool.anchorX[slot] = 0.0f;
        pool.anchorY[slot] = 0.0f;
        pool.anchorZ[slot] = 0.0f;
        pool.orbitX[slot] = 0.0f;
        pool.orbitZ[slot] = 0.0f;
        pool.source[slot] = null;
        pool.fade[slot] = Math.min(ORPHAN_FADE, Math.max(1.0e-3f, pool.life[slot] - pool.age[slot]));
    }

    private void move(ParticlePool pool, int slot, FxEffect.Particle particle, float dt, FxCollider collider) {
        FxEffect.Motion motion = particle.motion();
        float vx = pool.velocityX[slot];
        float vy = pool.velocityY[slot] - motion.gravity() * dt;
        float vz = pool.velocityZ[slot];
        if (motion.turbulence() > 0.0f) {
            float push = motion.turbulence() * dt;
            float sampleX = pool.worldX(slot) * 0.5f + pool.seed[slot] * 17.0f;
            float sampleY = pool.worldY(slot) * 0.5f;
            float sampleZ = pool.worldZ(slot) * 0.5f + clock * 0.6f;
            vx += push * FxNoise.sample(sampleX, sampleY, sampleZ, 1);
            vy += push * FxNoise.sample(sampleX, sampleY, sampleZ, 2);
            vz += push * FxNoise.sample(sampleX, sampleY, sampleZ, 3);
        }
        if (motion.drag() > 0.0f) {
            float keep = 1.0f / (1.0f + motion.drag() * dt);
            vx *= keep;
            vy *= keep;
            vz *= keep;
        }
        float factor = particle.speedOverLife().at(pool.progress(slot)) * dt;
        float dx = vx * factor;
        float dy = vy * factor;
        float dz = vz * factor;
        boolean orphan = pool.fade[slot] >= 0.0f;
        if (motion.collide() && pool.source[slot] == null) {
            float wx = pool.worldX(slot);
            float wy = pool.worldY(slot);
            float wz = pool.worldZ(slot);
            if (!collider.solid(block(wx), block(wy), block(wz))) {
                if (dx != 0.0f && collider.solid(block(wx + dx), block(wy), block(wz))) {
                    vx = -vx * motion.bounce();
                    dx = 0.0f;
                }
                if (dy != 0.0f && collider.solid(block(wx + dx), block(wy + dy), block(wz))) {
                    if (vy < 0.0f) {
                        vx *= GROUND_FRICTION;
                        vz *= GROUND_FRICTION;
                    }
                    vy = -vy * motion.bounce();
                    dy = 0.0f;
                }
                if (dz != 0.0f && collider.solid(block(wx + dx), block(wy + dy), block(wz + dz))) {
                    vz = -vz * motion.bounce();
                    dz = 0.0f;
                }
            }
        }
        pool.velocityX[slot] = vx;
        pool.velocityY[slot] = vy;
        pool.velocityZ[slot] = vz;
        pool.x[slot] += dx;
        pool.y[slot] += dy;
        pool.z[slot] += dz;
        if (particle.orbitRadius() > 0.0f && !orphan) {
            pool.phase[slot] = (pool.phase[slot] + particle.orbitSpeed() * dt) % TURN;
            float radius = particle.orbitRadius() * pool.scale[slot];
            pool.orbitX[slot] = (float) Math.cos(pool.phase[slot]) * radius;
            pool.orbitZ[slot] = (float) Math.sin(pool.phase[slot]) * radius;
        }
    }

    private static int block(float coordinate) {
        return (int) Math.floor(coordinate);
    }
}
