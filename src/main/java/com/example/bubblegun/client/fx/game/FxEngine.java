package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.FxAnchor;
import com.example.bubblegun.client.fx.FxCameraShake;
import com.example.bubblegun.client.fx.FxCollider;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxImpulses;
import com.example.bubblegun.client.fx.FxInstance;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxRandom;
import com.example.bubblegun.client.fx.FxSettings;
import com.example.bubblegun.client.fx.FxSources;
import com.example.bubblegun.client.fx.ParticlePool;
import com.example.bubblegun.client.fx.ParticleSimulation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The running effects: loaded effect files, the particle pool, every playing effect and aura, and the camera kicks.
 * Lives on the render thread; {@link #frame} moves it all forward once per frame before drawing.
 *
 * <p>Joining another world or dimension clears everything. Auras on creatures stop by themselves when the creature
 * is gone; the player's own demo aura moves to the new player entity after a respawn.
 */
@Environment(EnvType.CLIENT)
public final class FxEngine {

    /** The most effects playing at once; past this the oldest one-shot effect is dropped. */
    public static final int MAX_INSTANCES = 512;
    /** The shader clock wraps after this many seconds, so it never loses precision. */
    private static final float CLOCK_WRAP = 3600.0f;
    /** How far round a bone shapes like {@code entity} reach, blocks. */
    private static final float ANCHOR_RADIUS = 0.15f;

    private static final FxEngine INSTANCE = new FxEngine();

    private record AuraKey(Entity entity, Identifier effect, @Nullable String bone) {
    }

    private final FxRandom random = new FxRandom(System.nanoTime());
    private final List<FxInstance> instances = new ArrayList<>();
    private final Map<AuraKey, FxInstance> auras = new HashMap<>();
    private final FxCameraShake shake = new FxCameraShake();
    private final FxImpulses fovKicks = new FxImpulses(0.15f);
    private final FxImpulses aberration = new FxImpulses(0.1f);
    private final FxImpulses vignette = new FxImpulses(0.1f);
    private final Set<Identifier> missingWarned = new HashSet<>();
    private final BlockPos.Mutable cursor = new BlockPos.Mutable();
    private final double[] anchorPoint = new double[3];
    private Map<Identifier, FxEffect> effects = Map.of();
    private FxSettings settings = FxSettings.DEFAULT;
    private ParticlePool pool = new ParticlePool(FxSettings.DEFAULT.quality().maxParticles());
    private ParticleSimulation simulation = new ParticleSimulation(pool.capacity());
    private @Nullable ClientWorld world;
    private @Nullable Identifier playerAura;
    private long lastFrame;
    private float clock;
    private float tickDelta;
    private double cameraX;
    private double cameraY;
    private double cameraZ;

    private final FxSources sources = this::locate;
    private final FxCollider collider = this::solid;
    private final ParticleSimulation.Deaths deaths = this::died;

    private FxEngine() {
    }

    /** The engine. */
    public static FxEngine get() {
        return INSTANCE;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Configuration
    // ---------------------------------------------------------------------------------------------------------

    /** The loaded effects, by id. */
    public Map<Identifier, FxEffect> effects() {
        return effects;
    }

    /** Replaces the loaded effects (after a resource reload). Effects already playing finish as they were. */
    public void setEffects(Map<Identifier, FxEffect> loaded) {
        effects = Map.copyOf(loaded);
        missingWarned.clear();
    }

    /** The player's settings. */
    public FxSettings settings() {
        return settings;
    }

    /** Applies new settings; a new quality empties the particle pool, switched-off kicks stop at once. */
    public void setSettings(FxSettings updated) {
        if (updated.quality().maxParticles() != pool.capacity()) {
            pool = new ParticlePool(updated.quality().maxParticles());
            simulation = new ParticleSimulation(pool.capacity());
        }
        if (!updated.particles()) {
            pool.clear();
        }
        if (!updated.shake()) {
            shake.clear();
        }
        if (!updated.fov()) {
            fovKicks.clear();
        }
        if (!updated.screenPulses()) {
            aberration.clear();
            vignette.clear();
        }
        settings = updated;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Playing
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Plays an effect once at a position.
     *
     * @return the playing effect, or null if there is no world, no such effect, or it is too far away to see
     */
    public @Nullable FxInstance spawn(Identifier id, Vec3d position, FxParams params) {
        return spawn(id, position, params, 1.0f);
    }

    /**
     * Plays an effect once, seen from farther than usual: {@code reach} times the quality's range. For set pieces
     * the size of a landscape (a falling meteor, a singularity), which would otherwise vanish at a distance where
     * they still fill the sky.
     *
     * @return the playing effect, or null if there is no world, no such effect, or it is too far away to see
     */
    public @Nullable FxInstance spawn(Identifier id, Vec3d position, FxParams params, float reach) {
        syncWorld(MinecraftClient.getInstance());
        FxEffect effect = lookup(id);
        if (effect == null || world == null || !Double.isFinite(position.x + position.y + position.z)) {
            return null;
        }
        kick(effect, position, params);
        double distance = Math.sqrt(position.squaredDistanceTo(cameraX, cameraY, cameraZ));
        if (distance > settings.quality().range() * Math.max(1.0f, reach)) {
            return null;
        }
        FxInstance instance = new FxInstance(effect, (float) position.x, (float) position.y, (float) position.z, null,
                false, params);
        add(instance);
        return instance;
    }

    /**
     * Attaches an effect to a creature for as long as it lives or until {@link #detach}. Attaching the same effect
     * twice keeps the first.
     *
     * @return the playing effect, or null if there is no world or no such effect
     */
    public @Nullable FxInstance attach(Entity entity, Identifier id, FxParams params) {
        return attach(entity, id, params, null);
    }

    /**
     * Attaches an effect to a bone of a creature's model (its armour, say): it follows the bone as the model is
     * animated, and the creature's middle while the bone is not drawn. Attaching the same effect to the same bone
     * twice keeps the first.
     *
     * @param bone the bone's name, or null for the creature itself
     * @return the playing effect, or null if there is no world or no such effect
     */
    public @Nullable FxInstance attach(Entity entity, Identifier id, FxParams params, @Nullable String bone) {
        syncWorld(MinecraftClient.getInstance());
        FxEffect effect = lookup(id);
        if (effect == null || world == null || entity.isRemoved() || entity.getWorld() != world) {
            return null;
        }
        AuraKey key = new AuraKey(entity, id, bone);
        FxInstance existing = auras.get(key);
        if (existing != null && !existing.stopped()) {
            return existing;
        }
        Vec3d position = entity.getPos();
        FxInstance instance = new FxInstance(effect, (float) position.x,
                (float) (position.y + entity.getHeight() * 0.5), (float) position.z,
                bone == null ? entity : new FxAnchor(entity, bone), true, params);
        auras.put(key, instance);
        add(instance);
        return instance;
    }

    /** Stops an attached effect; its particles live out their lives. Does nothing if it is not attached. */
    public void detach(Entity entity, Identifier id) {
        detach(entity, id, null);
    }

    /** Stops an effect attached to a bone (null: to the creature itself). Does nothing if it is not attached. */
    public void detach(Entity entity, Identifier id, @Nullable String bone) {
        FxInstance instance = auras.remove(new AuraKey(entity, id, bone));
        if (instance != null) {
            instance.stop();
        }
    }

    /** Whether this effect is attached to this creature and running. */
    public boolean attached(Entity entity, Identifier id) {
        FxInstance instance = auras.get(new AuraKey(entity, id, null));
        return instance != null && !instance.stopped();
    }

    /** Gives the player an aura that follows them through respawns, or takes it away (null). */
    public void setPlayerAura(@Nullable Identifier id) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (playerAura != null && client.player != null) {
            detach(client.player, playerAura);
        }
        playerAura = id;
        if (id != null && client.player != null) {
            attach(client.player, id, FxParams.DEFAULT);
        }
    }

    /** The player's aura, or null. */
    public @Nullable Identifier playerAura() {
        return playerAura;
    }

    /**
     * Shakes the camera from a point.
     *
     * @param position where the shake comes from
     * @param strength how hard at the source (0..1)
     * @param radius   how far away it is felt, blocks
     * @param seconds  how long it lasts
     */
    public void shake(Vec3d position, float strength, float radius, float seconds) {
        if (settings.shake()) {
            shake.add(strength, seconds, distanceTo(position), radius);
        }
    }

    private void kick(FxEffect effect, Vec3d position, FxParams params) {
        float strength = params.strength();
        float distance = distanceTo(position);
        FxEffect.Shake shakeKick = effect.shake();
        if (shakeKick != null && settings.shake()) {
            shake.add(shakeKick.strength() * strength, shakeKick.duration(), distance, shakeKick.radius());
        }
        FxEffect.Fov fov = effect.fov();
        if (fov != null && settings.fov()) {
            fovKicks.add(fov.amount() * strength * FxImpulses.falloff(distance, fov.radius()), fov.duration());
        }
        FxEffect.Pulse pulse = effect.pulse();
        if (pulse != null && settings.screenPulses()) {
            float near = FxImpulses.falloff(distance, pulse.radius()) * strength;
            aberration.add(pulse.aberration() * near, pulse.duration());
            vignette.add(pulse.vignette() * near, pulse.duration());
        }
    }

    private float distanceTo(Vec3d position) {
        return (float) Math.sqrt(position.squaredDistanceTo(cameraX, cameraY, cameraZ));
    }

    private @Nullable FxEffect lookup(Identifier id) {
        FxEffect effect = effects.get(id);
        if (effect == null && missingWarned.add(id)) {
            BubbleGunMod.LOGGER.warn("Bubble Gun effects: no effect {} (is assets/{}/fx/{}.json missing or broken?)",
                    id, id.getNamespace(), id.getPath());
        }
        return effect;
    }

    private void add(FxInstance instance) {
        if (instances.size() >= MAX_INSTANCES) {
            for (int index = 0; index < instances.size(); index++) {
                if (!instances.get(index).attached()) {
                    instances.remove(index);
                    break;
                }
            }
            if (instances.size() >= MAX_INSTANCES) {
                return;
            }
        }
        instances.add(instance);
    }

    // ---------------------------------------------------------------------------------------------------------
    // The frame
    // ---------------------------------------------------------------------------------------------------------

    /**
     * Moves everything forward to now: effects emit, particles move, kicks fade. Call once per frame, before
     * drawing.
     *
     * @param client the game
     * @param camera where the camera is
     */
    public void frame(MinecraftClient client, Vec3d camera) {
        long now = System.nanoTime();
        float seconds = lastFrame == 0L ? 0.0f : (now - lastFrame) / 1.0e9f;
        lastFrame = now;
        syncWorld(client);
        if (world == null) {
            return;
        }
        cameraX = camera.x;
        cameraY = camera.y;
        cameraZ = camera.z;
        if (client.isPaused()) {
            return;
        }
        tickDelta = client.getRenderTickCounter().getTickDelta(true);
        clock = (clock + Math.min(seconds, ParticleSimulation.MAX_STEP)) % CLOCK_WRAP;
        if (playerAura != null && client.player != null && !attached(client.player, playerAura)) {
            attach(client.player, playerAura, FxParams.DEFAULT);
        }
        for (int index = instances.size() - 1; index >= 0; index--) {
            FxInstance instance = instances.get(index);
            float emit = settings.particles() ? settings.quality().emitScale(distanceTo(instance)) : 0.0f;
            instance.update(seconds, pool, random, sources, emit);
            if (instance.finished()) {
                instances.remove(index);
            }
        }
        auras.values().removeIf(instance -> instance.stopped() || instance.finished());
        simulation.step(pool, seconds, sources, collider, deaths);
        shake.step(seconds);
        fovKicks.step(seconds);
        aberration.step(seconds);
        vignette.step(seconds);
    }

    /** Notices a new world (joining, changing dimension, leaving) and drops everything from the old one. */
    private void syncWorld(MinecraftClient client) {
        if (client.world != world) {
            clear();
            world = client.world;
        }
    }

    private float distanceTo(FxInstance instance) {
        double dx = instance.x() - cameraX;
        double dy = instance.y() - cameraY;
        double dz = instance.z() - cameraZ;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Drops every effect, particle, aura and kick (a new world, or leaving one). Settings and files stay. */
    public void clear() {
        FxAnchors.clear();
        instances.clear();
        auras.clear();
        pool.clear();
        shake.clear();
        fovKicks.clear();
        aberration.clear();
        vignette.clear();
    }

    // ---------------------------------------------------------------------------------------------------------
    // What the renderer and camera read
    // ---------------------------------------------------------------------------------------------------------

    /** The live particles. */
    public ParticlePool pool() {
        return pool;
    }

    /** The playing effects (read only). */
    public List<FxInstance> instances() {
        return Collections.unmodifiableList(instances);
    }

    /** Seconds of running time, wrapping every hour (drives shader animation). */
    public float clock() {
        return clock;
    }

    /** The camera shake. */
    public FxCameraShake cameraShake() {
        return shake;
    }

    /** Degrees added to the field of view now. */
    public float fovOffset() {
        return settings.fov() ? fovKicks.value() : 0.0f;
    }

    /** How far colours split now, 0..1. */
    public float aberration() {
        return settings.screenPulses() ? Math.min(1.0f, Math.max(0.0f, aberration.value())) : 0.0f;
    }

    /** How dark the screen's edges are now, 0..1. */
    public float vignette() {
        return settings.screenPulses() ? Math.min(1.0f, Math.max(0.0f, vignette.value())) : 0.0f;
    }

    /** How many effects are playing. */
    public int instanceCount() {
        return instances.size();
    }

    // ---------------------------------------------------------------------------------------------------------
    // The world, as the simulation sees it
    // ---------------------------------------------------------------------------------------------------------

    private boolean locate(Object source, float[] state) {
        if (source instanceof FxAnchor anchor) {
            return locateAnchor(anchor, state);
        }
        if (!(source instanceof Entity entity) || entity.isRemoved() || entity.getWorld() != world) {
            return false;
        }
        state[FxSources.X] = (float) MathHelper.lerp(tickDelta, entity.prevX, entity.getX());
        state[FxSources.Y] = (float) MathHelper.lerp(tickDelta, entity.prevY, entity.getY());
        state[FxSources.Z] = (float) MathHelper.lerp(tickDelta, entity.prevZ, entity.getZ());
        Vec3d velocity = entity.getVelocity();
        state[FxSources.VELOCITY_X] = (float) velocity.x * 20.0f;
        state[FxSources.VELOCITY_Y] = (float) velocity.y * 20.0f;
        state[FxSources.VELOCITY_Z] = (float) velocity.z * 20.0f;
        state[FxSources.HALF_WIDTH] = entity.getWidth() * 0.5f;
        state[FxSources.HEIGHT] = entity.getHeight();
        return true;
    }

    /** A bone of a creature's model: where it was drawn, or the creature's middle while it is not drawn. */
    private boolean locateAnchor(FxAnchor anchor, float[] state) {
        if (!(anchor.owner() instanceof Entity entity) || entity.isRemoved() || entity.getWorld() != world) {
            return false;
        }
        if (FxAnchors.find(entity, anchor.bone(), anchorPoint)) {
            state[FxSources.X] = (float) anchorPoint[0];
            state[FxSources.Y] = (float) anchorPoint[1];
            state[FxSources.Z] = (float) anchorPoint[2];
        } else {
            state[FxSources.X] = (float) MathHelper.lerp(tickDelta, entity.prevX, entity.getX());
            state[FxSources.Y] = (float) (MathHelper.lerp(tickDelta, entity.prevY, entity.getY())
                    + entity.getHeight() * 0.5);
            state[FxSources.Z] = (float) MathHelper.lerp(tickDelta, entity.prevZ, entity.getZ());
        }
        Vec3d velocity = entity.getVelocity();
        state[FxSources.VELOCITY_X] = (float) velocity.x * 20.0f;
        state[FxSources.VELOCITY_Y] = (float) velocity.y * 20.0f;
        state[FxSources.VELOCITY_Z] = (float) velocity.z * 20.0f;
        // A point, not a body: shapes that follow the body's surface stay small round it.
        state[FxSources.HALF_WIDTH] = ANCHOR_RADIUS;
        state[FxSources.HEIGHT] = 0.0f;
        return true;
    }

    private boolean solid(int x, int y, int z) {
        ClientWorld current = world;
        if (current == null) {
            return false;
        }
        cursor.set(x, y, z);
        return current.getBlockState(cursor).isSolidBlock(current, cursor);
    }

    private void died(FxEffect.Particle particle, float x, float y, float z, float scale, int tint) {
        String next = particle.onDeath();
        if (next == null) {
            return;
        }
        Identifier id = Identifier.tryParse(next);
        if (id != null) {
            spawn(id, new Vec3d(x, y, z), FxParams.DEFAULT.withScale(scale).withTint(tint));
        }
    }
}
