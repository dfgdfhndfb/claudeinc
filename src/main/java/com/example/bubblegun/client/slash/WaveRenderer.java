package com.example.bubblegun.client.slash;

import com.example.bubblegun.visual.CombatWavePayload;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Draws waves of force ({@link CombatWaves}): shock rings rolling over the ground with cracks of energy and a ripple
 * of air, bursts of rings, sweeps all round, cuts of light and small rings of force, and the whips' abilities
 * ({@link WhipWaves}). Each is a few smooth textured shapes ({@link EffectMesh}) that grow and fade over a fixed
 * number of ticks, at any frame rate. Waves come from the server ({@link CombatWavePayload}) or from this client's
 * own impact effects ({@link #add}).
 */
@Environment(EnvType.CLIENT)
public final class WaveRenderer {

    /** One wave being drawn. */
    private record Wave(CombatWaves.Kind kind, Vec3d at, Vec3d axis, float radius, int color, int secondary,
                        float strength, double start, float life) {
    }

    /** More waves than this at once and the oldest go (a safety net; normal fights stay far below). */
    private static final int MAX_WAVES = 96;
    private static final int RING_SEGMENTS = 40;
    private static final float GROUND_LIFT = 0.04f;

    private static final List<Wave> WAVES = new ArrayList<>();

    private WaveRenderer() {
    }

    /** Listens for waves and draws them. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CombatWavePayload.ID, (payload, context) ->
                add(payload.kind(), payload.at(), payload.axis(), payload.radius(), payload.color(),
                        payload.secondary(), payload.strength()));
        WorldRenderEvents.AFTER_ENTITIES.register(WaveRenderer::render);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> WAVES.clear());
    }

    /** Starts a wave now (see {@link CombatWavePayload} for the meaning of the values). */
    public static void add(CombatWaves.Kind kind, Vec3d at, Vec3d axis, float radius, int color, int secondary,
                           float strength) {
        VisualConfig config = VisualConfig.get();
        if (!config.combatEffects() || !(radius > 0.0f) || !Double.isFinite(at.x + at.y + at.z)) {
            return;
        }
        float scale = switch (config.intensity()) {
            case LOW -> 0.75f;
            case STANDARD -> 1.0f;
            case MAX -> 1.15f;
        };
        // The abilities' waves are timed to their strikes: they keep their length at every effects level.
        float life = switch (kind) {
            case GROUND -> 16.0f * scale;
            case BURST -> 11.0f * scale;
            case SWEEP -> 10.0f * scale;
            case CUT -> 9.0f * scale;
            case PULSE -> 6.0f * scale;
            case FLASH -> 5.0f * scale;
            case COIL -> WhipWaves.COIL_LIFE;
            case BLOOM -> WhipWaves.BLOOM_LIFE;
            case ARC -> WhipWaves.ARC_LIFE;
            case CHAIN -> WhipWaves.CHAIN_LIFE;
            case DRAGON -> WhipWaves.DRAGON_LIFE;
            case TENTACLE -> WhipWaves.TENTACLE_LIFE;
            case SEAL -> WhipWaves.SEAL_LIFE;
            case CLOCK -> WhipWaves.CLOCK_LIFE;
            case CROWN -> WhipWaves.CROWN_LIFE;
            case THREAD -> WhipWaves.THREAD_LIFE;
            case STAFF -> WhipWaves.STAFF_LIFE;
        };
        if (WAVES.size() >= MAX_WAVES) {
            WAVES.remove(0);
        }
        WAVES.add(new Wave(kind, at, axis, radius, color, secondary, strength * scale, SlashClock.now(), life));
    }

    private static void render(WorldRenderContext context) {
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (WAVES.isEmpty() || matrices == null || consumers == null) {
            return;
        }
        double now = SlashClock.now();
        Camera camera = context.camera();
        Vec3d cameraPos = camera.getPos();
        MatrixStack.Entry entry = matrices.peek();
        boolean detailed = VisualConfig.get().intensity() != VisualConfig.Intensity.LOW;
        Iterator<Wave> iterator = WAVES.iterator();
        while (iterator.hasNext()) {
            Wave wave = iterator.next();
            float t = (float) ((now - wave.start()) / wave.life());
            if (t >= 1.0f || t < 0.0f) {
                iterator.remove();
                continue;
            }
            Vector3f at = new Vector3f((float) (wave.at().x - cameraPos.x), (float) (wave.at().y - cameraPos.y),
                    (float) (wave.at().z - cameraPos.z));
            switch (wave.kind()) {
                case GROUND -> ground(consumers, entry, wave, at, t, detailed);
                case BURST -> burst(consumers, entry, wave, at, t, camera);
                case SWEEP -> sweep(consumers, entry, wave, at, t, detailed);
                case CUT -> cut(consumers, entry, wave, at, t);
                case PULSE -> pulse(consumers, entry, wave, at, t);
                case FLASH -> flash(consumers, entry, wave, at, t, camera);
                case COIL -> WhipWaves.coil(consumers, entry, at, (float) wave.axis().y, wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, camera);
                case BLOOM -> WhipWaves.bloom(consumers, entry, at, wave.radius(), wave.color(), wave.secondary(),
                        wave.strength(), t, now, camera);
                case ARC -> WhipWaves.arc(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.strength(), t, camera);
                case CHAIN -> WhipWaves.chain(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, camera);
                case DRAGON -> WhipWaves.dragon(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, now, camera);
                case TENTACLE -> WhipWaves.tentacle(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, now, camera);
                case SEAL -> WhipWaves.seal(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t);
                case CLOCK -> WhipWaves.clock(consumers, entry, at, wave.radius(), wave.color(), wave.secondary(),
                        wave.strength(), t);
                case CROWN -> WhipWaves.crown(consumers, entry, at, wave.radius(), wave.color(), wave.secondary(),
                        wave.strength(), t, now, camera);
                case THREAD -> WhipWaves.thread(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, camera);
                case STAFF -> WhipWaves.staff(consumers, entry, at, axis(wave), wave.radius(), wave.color(),
                        wave.secondary(), wave.strength(), t, camera);
            }
        }
    }

    /** A shock ring rolling over the ground, a second one behind it, cracks of energy and a ripple of air. */
    private static void ground(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                               float t, boolean detailed) {
        Vector3f center = new Vector3f(at).add(0.0f, GROUND_LIFT, 0.0f);
        Vector3f axisA = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisB = new Vector3f(0.0f, 0.0f, 1.0f);
        float strength = wave.strength();
        ring(consumers, entry, center, axisA, axisB, wave.radius() * easeOut(t), 0.4f, wave.color(),
                strength * fade(t, 1.4f));
        float late = MathHelper.clamp((t - 0.15f) / 0.85f, 0.0f, 1.0f);
        if (late > 0.0f) {
            ring(consumers, entry, new Vector3f(center).add(0.0f, 0.01f, 0.0f), axisA, axisB,
                    wave.radius() * 0.7f * easeOut(late), 0.3f, wave.secondary(), strength * 0.7f * fade(late, 1.6f));
        }
        float cracks = wave.radius() * 0.75f * MathHelper.clamp(t * 5.0f, 0.0f, 1.0f);
        EffectMesh.square(SlashLayers.glow(consumers, SlashTextures.CRACKS), entry,
                new Vector3f(center).add(0.0f, 0.005f, 0.0f), axisA, axisB, cracks, wave.color(),
                strength * fade(t, 2.0f), true);
        if (detailed) {
            float air = wave.radius() * 1.15f * easeOut(t);
            EffectMesh.ring(SlashLayers.soft(consumers, SlashTextures.AIR), entry,
                    new Vector3f(center).add(0.0f, 0.15f, 0.0f), axisA, axisB, Math.max(0.0f, air * 0.55f), air,
                    RING_SEGMENTS, 0.0f, 0xEEF6FF, 0.5f * strength * fade(t, 1.2f), false);
        }
    }

    /** Rings in three planes bursting out, and a starburst of light facing the camera. */
    private static void burst(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                              float t, Camera camera) {
        float radius = wave.radius() * easeOut(t);
        float strength = wave.strength() * fade(t, 1.5f);
        Vector3f x = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f y = new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f z = new Vector3f(0.0f, 0.0f, 1.0f);
        ring(consumers, entry, at, x, z, radius, 0.35f, wave.color(), strength);
        ring(consumers, entry, at, x, y, radius * 0.85f, 0.3f, wave.secondary(), strength * 0.7f);
        ring(consumers, entry, at, y, z, radius * 0.85f, 0.3f, wave.secondary(), strength * 0.7f);
        star(consumers, entry, at, camera, wave.radius() * 0.6f * (1.0f - t * 0.5f), wave.color(),
                wave.strength() * fade(t, 3.0f));
    }

    /** A starburst of light facing the camera, turning a little as it fades. */
    private static void flash(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                              float t, Camera camera) {
        star(consumers, entry, at, camera, wave.radius() * (0.8f + 0.4f * t), wave.color(),
                wave.strength() * fade(t, 2.0f));
        star(consumers, entry, at, camera, wave.radius() * 0.5f, 0xFFFFFF, wave.strength() * fade(t, 3.0f));
    }

    private static void star(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Camera camera,
                             float half, int color, float strength) {
        Vector3f right = camera.getRotation().transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = camera.getRotation().transform(new Vector3f(0.0f, 1.0f, 0.0f));
        EffectMesh.square(SlashLayers.glow(consumers, SlashTextures.STAR), entry, at, right, up, half,
                color, strength, true);
    }

    /** A ring of light spreading out all round at chest height, a thinner one in the second colour inside. */
    private static void sweep(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                              float t, boolean detailed) {
        Vector3f axisA = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisB = new Vector3f(0.0f, 0.0f, 1.0f);
        float radius = wave.radius() * (0.55f + 0.45f * easeOut(t));
        ring(consumers, entry, at, axisA, axisB, radius, 0.3f, wave.color(), wave.strength() * fade(t, 1.3f));
        if (detailed) {
            ring(consumers, entry, new Vector3f(at).add(0.0f, -0.12f, 0.0f), axisA, axisB, radius * 0.8f, 0.2f,
                    wave.secondary(), wave.strength() * 0.6f * fade(t, 1.8f));
        }
    }

    /** A cut of light: a glowing strip along the cut and a white-hot core that fades first. */
    private static void cut(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                            float t) {
        Vector3f span = new Vector3f((float) wave.axis().x, (float) wave.axis().y, (float) wave.axis().z);
        int points = 10;
        Vector3f[] line = new Vector3f[points];
        float[] strengths = new float[points];
        float[] cores = new float[points];
        for (int index = 0; index < points; index++) {
            float share = index / (float) (points - 1);
            line[index] = new Vector3f(span).mul(share).add(at);
            strengths[index] = wave.strength() * fade(t, 1.5f);
            cores[index] = wave.strength() * fade(Math.min(1.0f, t * 2.0f), 2.0f);
        }
        Vector3f eye = new Vector3f();
        VertexConsumer glow = SlashLayers.glow(consumers, SlashTextures.CUT);
        EffectMesh.strip(glow, entry, line, strengths, eye, wave.radius() * (1.0f + t), wave.color(), true);
        EffectMesh.strip(glow, entry, line, cores, eye, wave.radius() * 0.35f, 0xFFFFFF, true);
    }

    /** A small ring of force facing the way of a blow. */
    private static void pulse(VertexConsumerProvider consumers, MatrixStack.Entry entry, Wave wave, Vector3f at,
                              float t) {
        Vector3f normal = new Vector3f((float) wave.axis().x, (float) wave.axis().y, (float) wave.axis().z);
        if (normal.lengthSquared() < 1.0e-8f) {
            normal.set(0.0f, 1.0f, 0.0f);
        }
        normal.normalize();
        Vector3f helper = Math.abs(normal.y) < 0.9f ? new Vector3f(0.0f, 1.0f, 0.0f) : new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisA = new Vector3f(normal).cross(helper).normalize();
        Vector3f axisB = new Vector3f(normal).cross(axisA).normalize();
        ring(consumers, entry, at, axisA, axisB, wave.radius() * easeOut(t), 0.45f, wave.color(),
                wave.strength() * fade(t, 1.5f));
    }

    /** A shock ring {@code band} of its radius wide, its bright front at {@code radius}. */
    private static void ring(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f center,
                             Vector3f axisA, Vector3f axisB, float radius, float band, int color, float strength) {
        if (radius <= 0.01f || strength <= 0.004f) {
            return;
        }
        float outer = radius * 1.08f;
        EffectMesh.ring(SlashLayers.glow(consumers, SlashTextures.RING), entry, center, axisA, axisB,
                Math.max(0.0f, radius * (1.0f - band)), outer, RING_SEGMENTS, 0.0f, color, strength, true);
    }

    private static Vector3f axis(Wave wave) {
        return new Vector3f((float) wave.axis().x, (float) wave.axis().y, (float) wave.axis().z);
    }

    private static float easeOut(float t) {
        float u = 1.0f - MathHelper.clamp(t, 0.0f, 1.0f);
        return 1.0f - u * u * u;
    }

    private static float fade(float t, float power) {
        return (float) Math.pow(1.0f - MathHelper.clamp(t, 0.0f, 1.0f), power);
    }
}
