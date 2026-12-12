package com.example.bubblegun.client.fx;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One playing of an {@link FxEffect}: where it is, how long it has run, and which emitters have fired. Each frame
 * {@link #update} spawns its particles into the pool; the renderer asks it where its distortions and flash are.
 *
 * <p>Played once, an effect runs until its bursts have fired and its streams, distortions and flash have ended
 * (a stream with no duration runs {@link #ONE_SHOT_STREAM} seconds; looping parts play once). Attached to a creature
 * as an aura, streams with no duration run and looping parts start over until it is {@link #stop stopped} or the
 * creature is gone; looping parts then finish their current round so nothing vanishes mid-pulse.
 */
public final class FxInstance {

    /** How long a stream with no duration runs when the effect is played once, seconds. */
    public static final float ONE_SHOT_STREAM = 1.0f;

    private static final float TURN = (float) (Math.PI * 2.0);

    private final FxEffect effect;
    private FxParams params;
    private final @Nullable Object source;
    private final boolean attached;
    private final boolean[] burstDone;
    private final float[] streamCarry;
    private final float[] state = new float[FxSources.SIZE];
    private final float[] offset = new float[3];
    private final float[] outward = new float[3];
    private final float[] direction = new float[3];
    private final float[] scratchU = new float[3];
    private final float[] scratchV = new float[3];
    private final float[] axis = new float[3];
    private float x;
    private float y;
    private float z;
    private float velocityX;
    private float velocityY;
    private float velocityZ;
    private float halfWidth = 0.3f;
    private float height = 1.8f;
    private float age;
    private float stopAge = -1.0f;

    /**
     * @param effect   what plays
     * @param x        where, world x (for an attached effect, until it first finds its source)
     * @param y        where, world y
     * @param z        where, world z
     * @param source   what it moves with, or null to stay put
     * @param attached whether it is an aura that runs until stopped, rather than played once
     * @param params   how this playing differs from the file
     */
    public FxInstance(FxEffect effect, float x, float y, float z, @Nullable Object source, boolean attached,
                      FxParams params) {
        this.effect = effect;
        this.x = x;
        this.y = y;
        this.z = z;
        this.source = source;
        this.attached = attached;
        this.params = params;
        this.burstDone = new boolean[effect.emitters().size()];
        this.streamCarry = new float[effect.emitters().size()];
    }

    /** What plays. */
    public FxEffect effect() {
        return effect;
    }

    /** How this playing differs from the file. */
    public FxParams params() {
        return params;
    }

    /**
     * Changes how this playing differs from the file, from now on (an aura growing stronger with more minions).
     * Particles already out keep what they were born with.
     */
    public void setParams(FxParams updated) {
        params = updated;
    }

    /** What it moves with, or null. */
    public @Nullable Object source() {
        return source;
    }

    /** Whether it is an aura that runs until stopped. */
    public boolean attached() {
        return attached;
    }

    /** Seconds since it started. */
    public float age() {
        return age;
    }

    /** Where it is, world x (the source's centre when attached to one). */
    public float x() {
        return x;
    }

    /** Where it is, world y. */
    public float y() {
        return y;
    }

    /** Where it is, world z. */
    public float z() {
        return z;
    }

    /** Whether it has been stopped (by {@link #stop} or by losing its source). */
    public boolean stopped() {
        return stopAge >= 0.0f;
    }

    /** Stops an aura: no new particles, looping parts finish their round. Does nothing if already stopped. */
    public void stop() {
        if (stopAge < 0.0f) {
            stopAge = age;
        }
    }

    /**
     * Moves time on by {@code seconds}, follows its source and spawns particles. A step that is not a number or not
     * above 0 does nothing; a long one is cut to {@link ParticleSimulation#MAX_STEP}.
     *
     * @param seconds   how long, seconds
     * @param pool      where particles go
     * @param random    randomness for the particles
     * @param sources   where its source is
     * @param emitScale how many of the designed particles to make (quality and distance: 1 all, 0 none); further
     *                  multiplied by the parameters' density
     */
    public void update(float seconds, ParticlePool pool, FxRandom random, FxSources sources, float emitScale) {
        if (!(seconds > 0.0f) || !Float.isFinite(seconds)) {
            return;
        }
        float dt = Math.min(seconds, ParticleSimulation.MAX_STEP);
        // Find the source first: if it is gone, the effect stopped before this step, not after it.
        locate(sources);
        float before = age;
        age += dt;
        float density = Float.isFinite(emitScale) ? Math.max(0.0f, emitScale) * params.density() : 0.0f;
        List<FxEffect.Emitter> emitters = effect.emitters();
        for (int index = 0; index < emitters.size(); index++) {
            FxEffect.Emitter emitter = emitters.get(index);
            if (age < emitter.delay()) {
                continue;
            }
            if (emitter.mode() == FxEffect.Mode.BURST) {
                if (!burstDone[index] && !stopped()) {
                    burstDone[index] = true;
                    int count = round(emitter.count().at(random.next()) * density, random);
                    count = Math.min(count, pool.capacity());
                    for (int particle = 0; particle < count; particle++) {
                        spawn(emitter, particle, count, pool, random);
                    }
                }
                continue;
            }
            float end = emitter.delay() + streamLength(emitter);
            float from = Math.max(before, emitter.delay());
            float until = Math.min(age, end);
            if (stopped()) {
                until = Math.min(until, stopAge);
            }
            if (until <= from) {
                continue;
            }
            streamCarry[index] += emitter.rate() * density * (until - from);
            int count = (int) Math.min(streamCarry[index], pool.capacity());
            // What is left is the part of a particle owed to the next frame; more than that only after hitting the
            // pool's size in one frame, and that backlog is dropped rather than flooding the frames after.
            streamCarry[index] = Math.min(streamCarry[index] - count, 1.0f);
            for (int particle = 0; particle < count; particle++) {
                spawn(emitter, particle, count, pool, random);
            }
        }
    }

    /**
     * Whether it has nothing left to do: every burst fired (or it was stopped first), every stream, distortion and
     * flash over. Particles it spawned live on in the pool by themselves.
     */
    public boolean finished() {
        for (int index = 0; index < burstDone.length; index++) {
            FxEffect.Emitter emitter = effect.emitters().get(index);
            if (emitter.mode() == FxEffect.Mode.BURST) {
                if (!burstDone[index] && !stopped()) {
                    return false;
                }
            } else if (!stopped() && age < emitter.delay() + streamLength(emitter)) {
                return false;
            }
        }
        for (FxEffect.Distortion distortion : effect.distortions()) {
            if (partProgress(distortion.duration(), distortion.loop()) >= 0.0f) {
                return false;
            }
        }
        FxEffect.Flash flash = effect.flash();
        return flash == null || partProgress(flash.duration(), flash.loop()) < 0.0f;
    }

    /**
     * How far through its current round distortion {@code index} is, 0..1, or -1 when it is not showing.
     *
     * @throws IndexOutOfBoundsException if the effect has no such distortion
     */
    public float distortionProgress(int index) {
        FxEffect.Distortion distortion = effect.distortions().get(index);
        return partProgress(distortion.duration(), distortion.loop());
    }

    /** How far through its current round the flash is, 0..1, or -1 when it is not showing (or there is none). */
    public float flashProgress() {
        FxEffect.Flash flash = effect.flash();
        return flash == null ? -1.0f : partProgress(flash.duration(), flash.loop());
    }

    /** Progress of a timed part: once, or round after round while attached and running. */
    private float partProgress(float duration, boolean loop) {
        if (!(duration > 0.0f)) {
            return -1.0f;
        }
        if (!(loop && attached)) {
            return age < duration ? age / duration : -1.0f;
        }
        if (stopped()) {
            float roundsDone = (float) Math.ceil(stopAge / duration);
            float end = Math.max(roundsDone, 1.0f) * duration;
            if (age >= end) {
                return -1.0f;
            }
        }
        return (age % duration) / duration;
    }

    private float streamLength(FxEffect.Emitter emitter) {
        if (emitter.duration() > 0.0f) {
            return emitter.duration();
        }
        return attached ? Float.POSITIVE_INFINITY : ONE_SHOT_STREAM;
    }

    /** Moves to the source's centre, or stops for good once the source is gone. */
    private void locate(FxSources sources) {
        if (source == null || stopped()) {
            return;
        }
        if (!sources.locate(source, state)) {
            stop();
            return;
        }
        halfWidth = Math.max(0.0f, state[FxSources.HALF_WIDTH]);
        height = Math.max(0.0f, state[FxSources.HEIGHT]);
        x = state[FxSources.X];
        y = state[FxSources.Y] + height * 0.5f;
        z = state[FxSources.Z];
        velocityX = state[FxSources.VELOCITY_X];
        velocityY = state[FxSources.VELOCITY_Y];
        velocityZ = state[FxSources.VELOCITY_Z];
    }

    private void copyAxis(FxEffect.Origin origin) {
        axis[0] = origin.axis(0);
        axis[1] = origin.axis(1);
        axis[2] = origin.axis(2);
    }

    /** Whole count for an expected count: 2.3 is 2 seventy percent of the time and 3 the rest. */
    private static int round(float expected, FxRandom random) {
        if (!(expected > 0.0f)) {
            return 0;
        }
        int whole = (int) expected;
        return whole + (random.next() < expected - whole ? 1 : 0);
    }

    private void spawn(FxEffect.Emitter emitter, int index, int count, ParticlePool pool, FxRandom random) {
        FxEffect.Particle particle = emitter.particle();
        FxEffect.Motion motion = particle.motion();
        float scale = params.scale();
        int slot = pool.add(particle, particle.lifetime().at(random.next()));
        origin(emitter.origin(), random);
        switch (motion.direction()) {
            case VECTOR -> {
                direction[0] = motion.vector(0);
                direction[1] = motion.vector(1);
                direction[2] = motion.vector(2);
            }
            case RANDOM -> FxShapes.randomUnit(random, direction);
            case OUTWARD -> System.arraycopy(outward, 0, direction, 0, 3);
            case AIM -> {
                if (params.hasDirection()) {
                    direction[0] = params.directionX();
                    direction[1] = params.directionY();
                    direction[2] = params.directionZ();
                } else {
                    System.arraycopy(outward, 0, direction, 0, 3);
                }
            }
        }
        if (motion.spread() > 0.0f) {
            System.arraycopy(direction, 0, axis, 0, 3);
            FxShapes.cone(axis, motion.spread(), random, scratchU, scratchV, direction);
        }
        float speed = motion.speed().at(random.next()) * scale;
        pool.velocityX[slot] = direction[0] * speed + velocityX * motion.inherit();
        pool.velocityY[slot] = direction[1] * speed + velocityY * motion.inherit();
        pool.velocityZ[slot] = direction[2] * speed + velocityZ * motion.inherit();
        pool.anchorX[slot] = x;
        pool.anchorY[slot] = y;
        pool.anchorZ[slot] = z;
        pool.x[slot] = offset[0] * scale;
        pool.y[slot] = offset[1] * scale;
        pool.z[slot] = offset[2] * scale;
        if (particle.follow() && source != null && !stopped()) {
            pool.source[slot] = source;
        }
        pool.scale[slot] = scale;
        pool.tint[slot] = params.tint();
        pool.directionX[slot] = params.directionX();
        pool.directionY[slot] = params.directionY();
        pool.directionZ[slot] = params.directionZ();
        pool.seed[slot] = random.next();
        pool.angle[slot] = random.next() * TURN;
        pool.spin[slot] = motion.spin().at(random.next());
        if (particle.orbitRadius() > 0.0f) {
            float evenly = count > 1 ? index / (float) count : random.next();
            pool.phase[slot] = (evenly + random.signed() * 0.05f) * TURN;
            float radius = particle.orbitRadius() * scale;
            pool.orbitX[slot] = (float) Math.cos(pool.phase[slot]) * radius;
            pool.orbitZ[slot] = (float) Math.sin(pool.phase[slot]) * radius;
        }
    }

    /** A birth point (relative, unscaled) into {@code offset} and the way out of the shape there into outward. */
    private void origin(FxEffect.Origin origin, FxRandom random) {
        float radius = origin.radius();
        switch (origin.shape()) {
            case POINT -> {
                offset[0] = 0.0f;
                offset[1] = 0.0f;
                offset[2] = 0.0f;
                FxShapes.randomUnit(random, outward);
            }
            case SPHERE -> {
                FxShapes.randomUnit(random, outward);
                float distance = origin.surface() ? radius : radius * (float) Math.cbrt(random.next());
                for (int index = 0; index < 3; index++) {
                    offset[index] = outward[index] * distance;
                }
            }
            case RING -> {
                copyAxis(origin);
                FxShapes.basis(axis, scratchU, scratchV);
                float around = random.next() * TURN;
                float cos = (float) Math.cos(around);
                float sin = (float) Math.sin(around);
                for (int index = 0; index < 3; index++) {
                    outward[index] = scratchU[index] * cos + scratchV[index] * sin;
                    offset[index] = outward[index] * radius;
                }
            }
            case CONE -> {
                copyAxis(origin);
                FxShapes.basis(axis, scratchU, scratchV);
                float around = random.next() * TURN;
                float distance = radius * (float) Math.sqrt(random.next());
                for (int index = 0; index < 3; index++) {
                    offset[index] = (scratchU[index] * (float) Math.cos(around)
                            + scratchV[index] * (float) Math.sin(around)) * distance;
                }
                FxShapes.cone(axis, origin.angle(), random, scratchU, scratchV, outward);
            }
            case ENTITY -> {
                if (source == null) {
                    FxShapes.randomUnit(random, outward);
                    for (int index = 0; index < 3; index++) {
                        offset[index] = outward[index] * Math.max(radius, 0.5f);
                    }
                } else {
                    FxShapes.boxSurface(halfWidth + radius, height + radius * 2.0f, random, offset, outward);
                }
            }
        }
    }
}
