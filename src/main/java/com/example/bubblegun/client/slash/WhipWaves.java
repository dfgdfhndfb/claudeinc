package com.example.bubblegun.client.slash;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * The waves of the summoner's whips' abilities, drawn for {@link WaveRenderer}: coils of light round a creature,
 * a flower of lightning, rainbow arcs crashing down, chains tearing out of the ground and a spectral dragon. Like
 * the other waves each is a few textured shapes ({@link EffectMesh}) changing over a fixed number of ticks; these
 * last exactly as long as the abilities they belong to expect (their strikes are timed to them).
 *
 * <p>Every method takes the wave's place relative to the camera ({@code at}) and how far through its life it is
 * ({@code t}, 0..1). Each draws its shapes layer by layer: a buffer fetched again for another layer may already
 * have been drawn, so no layer is written to after the next one is fetched.
 */
@Environment(EnvType.CLIENT)
final class WhipWaves {

    /** How long each wave lasts, ticks. */
    static final float COIL_LIFE = 22.0f;
    static final float BLOOM_LIFE = 16.0f;
    static final float ARC_LIFE = 18.0f;
    static final float CHAIN_LIFE = 22.0f;
    static final float DRAGON_LIFE = 34.0f;
    static final float TENTACLE_LIFE = 24.0f;
    static final float SEAL_LIFE = 40.0f;
    /** As long as the Chrono Lash's Time Collapse (ChronoLash.ZONE_TICKS). */
    static final float CLOCK_LIFE = 160.0f;
    /** The Sovereign's crown comes down and bursts ten ticks after it appears. */
    static final float CROWN_LIFE = 14.0f;
    /** A marionette's thread: shot out in a few ticks, quivering taut, gone in about half a second. */
    static final float THREAD_LIFE = 12.0f;
    /** A conductor's stave: unrolling, its notes running along it, bursting at the end. */
    static final float STAFF_LIFE = 16.0f;

    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final int[] RAINBOW = {0xFF4A5A, 0xFF9A3A, 0xFFE45A, 0x5AE878, 0x5AA8FF, 0xB070FF};

    private static final int COIL_POINTS = 40;
    private static final float COIL_TURNS = 3.0f;
    private static final int BLOOM_TENDRILS = 8;
    private static final int BLOOM_POINTS = 11;
    private static final int ARC_POINTS = 24;
    /** How high the arcs fall from, blocks, and the share of their life spent falling. */
    private static final float ARC_DROP = 7.0f;
    private static final float ARC_FALL = 0.3f;
    private static final float CHAIN_RISE = 0.3f;
    /** The dragon reaches its target this far through its life (the ability's strike comes then). */
    private static final float DRAGON_STRIKE = 14.0f / DRAGON_LIFE;
    private static final int DRAGON_POINTS = 26;
    /** How much of its path the dragon's body covers. */
    private static final float DRAGON_BODY = 0.3f;
    private static final int WING_BONES = 4;
    private static final int TENTACLE_POINTS = 18;
    private static final int SEAL_SEGMENTS = 48;
    private static final int SEAL_STAR_POINTS = 6;
    private static final int SEAL_RUNES = 12;
    private static final int CLOCK_HOURS = 12;
    private static final int CROWN_SPIKES = 8;
    private static final int THREAD_POINTS = 16;
    private static final int STAFF_LINES = 5;
    private static final int STAFF_POINTS = 12;
    private static final int STAFF_NOTES = 4;

    private WhipWaves() {
    }

    /**
     * Coils of light winding up round a creature and tightening: two helices of the main colour with a bright
     * core of the second, a serpent's head of light leading each, squeezing at the ability's later blows.
     */
    static void coil(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, float height,
                     float radius, int color, int secondary, float strength, float t, Camera camera) {
        float grow = easeOut(Math.min(1.0f, t / 0.25f));
        // The ability squeezes at 6 and 12 ticks after the coils close.
        float squeeze = pulse(t * COIL_LIFE, 6.0f) + pulse(t * COIL_LIFE, 12.0f);
        float tight = radius * (1.25f - 0.35f * easeOut(t)) * (1.0f - 0.15f * squeeze);
        float fade = strength * (t > 0.75f ? 1.0f - (t - 0.75f) / 0.25f : 1.0f);
        Vector3f[][] helices = new Vector3f[2][COIL_POINTS];
        float spin = t * 3.0f;
        for (int helix = 0; helix < 2; helix++) {
            for (int index = 0; index < COIL_POINTS; index++) {
                float share = index / (float) (COIL_POINTS - 1) * grow;
                float angle = (float) (Math.PI * 2.0 * COIL_TURNS * share + spin + helix * Math.PI);
                helices[helix][index] = new Vector3f(MathHelper.cos(angle) * tight, share * height * 1.05f,
                        MathHelper.sin(angle) * tight).add(at);
            }
        }
        float[] glow = ramp(COIL_POINTS, fade * 0.7f, fade);
        float[] widths = constant(COIL_POINTS, 0.3f);
        Vector3f eye = new Vector3f();
        VertexConsumer outer = SlashLayers.glow(consumers, SlashTextures.GLOW);
        for (Vector3f[] helix : helices) {
            tapered(outer, entry, helix, glow, widths, eye, color);
        }
        float[] core = ramp(COIL_POINTS, fade * 0.8f, fade);
        float[] thin = constant(COIL_POINTS, 0.09f + 0.04f * squeeze);
        VertexConsumer inner = SlashLayers.glow(consumers, SlashTextures.CORE);
        for (Vector3f[] helix : helices) {
            tapered(inner, entry, helix, core, thin, eye, secondary);
        }
        VertexConsumer star = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (Vector3f[] helix : helices) {
            billboard(star, entry, helix[COIL_POINTS - 1], camera, 0.3f + 0.1f * squeeze, secondary, fade);
        }
    }

    /**
     * A flower of lightning: tendrils curling out from the middle to {@code radius}, jagged and flickering, with a
     * flash at the heart and a ring rolling out under it.
     */
    static void bloom(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, float radius,
                      int color, int secondary, float strength, float t, double now, Camera camera) {
        float reach = radius * easeOut(Math.min(1.0f, t / 0.35f));
        float fade = strength * (1.0f - t * t);
        // The lightning jumps to a new shape every half tick.
        int frame = (int) Math.floor(now * 2.0);
        Vector3f[][] tendrils = new Vector3f[BLOOM_TENDRILS][BLOOM_POINTS];
        for (int tendril = 0; tendril < BLOOM_TENDRILS; tendril++) {
            float base = (float) (tendril * Math.PI * 2.0 / BLOOM_TENDRILS);
            for (int index = 0; index < BLOOM_POINTS; index++) {
                float share = index / (float) (BLOOM_POINTS - 1);
                float angle = base + 0.6f * MathHelper.sin(share * 3.0f) * share;
                float jitter = index == 0 ? 0.0f : (noise(tendril, index, frame) - 0.5f) * 0.35f;
                float lift = MathHelper.sin(share * 4.0f + tendril) * 0.35f * share;
                float distance = reach * share;
                tendrils[tendril][index] = new Vector3f(MathHelper.cos(angle + jitter * 0.5f) * distance,
                        lift + jitter, MathHelper.sin(angle + jitter * 0.5f) * distance).add(at);
            }
        }
        float flicker = 0.75f + 0.25f * noise(frame, 7, 3);
        float[] strengths = ramp(BLOOM_POINTS, fade * flicker, fade * flicker * 0.4f);
        Vector3f eye = new Vector3f();
        VertexConsumer glow = SlashLayers.glow(consumers, SlashTextures.GLOW);
        float[] wide = ramp(BLOOM_POINTS, 0.45f, 0.15f);
        for (int tendril = 0; tendril < BLOOM_TENDRILS; tendril++) {
            tapered(glow, entry, tendrils[tendril], strengths, wide, eye, tendril % 2 == 0 ? color : secondary);
        }
        VertexConsumer core = SlashLayers.glow(consumers, SlashTextures.CORE);
        float[] thin = ramp(BLOOM_POINTS, 0.14f, 0.04f);
        for (Vector3f[] tendril : tendrils) {
            tapered(core, entry, tendril, strengths, thin, eye, 0xFFFFFF);
        }
        EffectMesh.ring(SlashLayers.glow(consumers, SlashTextures.RING), entry, new Vector3f(at).add(0.0f, -0.5f, 0.0f),
                new Vector3f(1.0f, 0.0f, 0.0f), new Vector3f(0.0f, 0.0f, 1.0f), Math.max(0.0f, reach * 0.8f),
                reach * 1.05f, 40, 0.0f, secondary, fade * 0.6f, true);
        billboard(SlashLayers.glow(consumers, SlashTextures.STAR), entry, at, camera,
                0.6f + radius * 0.2f * (1.0f - t), color, fade * flicker);
    }

    /**
     * A rainbow arc crashing down: six bands of the rainbow's colours in a half circle standing over the spot,
     * falling from high up onto it, then fading where it struck, with a flash at its feet.
     */
    static void arc(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f across,
                    float halfSpan, int color, float strength, float t, Camera camera) {
        Vector3f side = new Vector3f(across);
        if (side.lengthSquared() < 1.0e-8f) {
            side.set(1.0f, 0.0f, 0.0f);
        }
        side.normalize();
        float fall = Math.min(1.0f, t / ARC_FALL);
        float drop = ARC_DROP * (1.0f - fall * fall);
        float fade = strength * (t <= ARC_FALL ? 0.5f + 0.5f * fall : 1.0f - (t - ARC_FALL) / (1.0f - ARC_FALL));
        Vector3f center = new Vector3f(at).add(0.0f, drop, 0.0f);
        Vector3f eye = new Vector3f();
        VertexConsumer bands = SlashLayers.glow(consumers, SlashTextures.CORE);
        float[] strengths = constant(ARC_POINTS, fade);
        float[] widths = constant(ARC_POINTS, 0.2f);
        for (int band = 0; band < RAINBOW.length; band++) {
            float radius = halfSpan - band * 0.16f;
            Vector3f[] points = new Vector3f[ARC_POINTS];
            for (int index = 0; index < ARC_POINTS; index++) {
                float angle = (float) (Math.PI * index / (ARC_POINTS - 1));
                points[index] = new Vector3f(side).mul(MathHelper.cos(angle) * radius)
                        .add(0.0f, MathHelper.sin(angle) * radius * 0.9f, 0.0f).add(center);
            }
            tapered(bands, entry, points, strengths, widths, eye, RAINBOW[band]);
        }
        if (t >= ARC_FALL) {
            float after = (t - ARC_FALL) / (1.0f - ARC_FALL);
            VertexConsumer star = SlashLayers.glow(consumers, SlashTextures.STAR);
            float size = (0.5f + 0.6f * after) * (1.0f - after);
            for (int end = -1; end <= 1; end += 2) {
                billboard(star, entry, new Vector3f(side).mul(halfSpan * end).add(at), camera, size, color,
                        strength * (1.0f - after));
            }
            billboard(star, entry, new Vector3f(at).add(0.0f, 0.4f, 0.0f), camera, size * 1.6f, 0xFFFFFF,
                    strength * (1.0f - after));
        }
    }

    /**
     * A chain tearing out of the ground at {@code at} into {@code at + span}: links of light turned a quarter round
     * one from the next, energy running along them, the ground cracked where it rose.
     */
    static void chain(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f span,
                      float link, int color, int secondary, float strength, float t, Camera camera) {
        float length = span.length();
        if (length < 1.0e-3f || link <= 0.0f) {
            return;
        }
        Vector3f direction = new Vector3f(span).div(length);
        Vector3f across = new Vector3f(direction).cross(UP);
        if (across.lengthSquared() < 1.0e-6f) {
            across.set(1.0f, 0.0f, 0.0f);
        }
        across.normalize();
        Vector3f other = new Vector3f(direction).cross(across).normalize();
        float rise = easeOut(Math.min(1.0f, t / CHAIN_RISE));
        float fade = strength * (t > 0.7f ? 1.0f - (t - 0.7f) / 0.3f : 1.0f);
        float reached = length * rise;
        int links = Math.max(1, (int) Math.ceil(reached / link));
        VertexConsumer ring = SlashLayers.glow(consumers, SlashTextures.RING);
        for (int index = 0; index < links; index++) {
            float along = Math.min(reached, (index + 0.5f) * link);
            Vector3f center = chainPoint(at, direction, across, along, length, rise);
            Vector3f flat = index % 2 == 0 ? across : other;
            EffectMesh.ring(ring, entry, center, new Vector3f(direction).mul(1.3f), flat, link * 0.3f, link * 0.5f,
                    12, 0.0f, color, fade, true);
        }
        Vector3f[] line = new Vector3f[Math.max(2, links + 1)];
        for (int index = 0; index < line.length; index++) {
            float along = reached * index / (line.length - 1);
            line[index] = chainPoint(at, direction, across, along, length, rise);
        }
        float[] strengths = ramp(line.length, fade * 0.4f, fade * 0.8f);
        tapered(SlashLayers.glow(consumers, SlashTextures.GLOW), entry, line, strengths,
                constant(line.length, link * 1.4f), new Vector3f(), secondary);
        EffectMesh.square(SlashLayers.glow(consumers, SlashTextures.CRACKS), entry,
                new Vector3f(at).add(0.0f, 0.03f, 0.0f), new Vector3f(1.0f, 0.0f, 0.0f), new Vector3f(0.0f, 0.0f, 1.0f),
                0.4f + 0.6f * rise, secondary, fade, true);
        if (rise < 1.0f) {
            billboard(SlashLayers.glow(consumers, SlashTextures.STAR), entry,
                    chainPoint(at, direction, across, reached, length, rise), camera, link * 1.6f, color, fade);
        }
    }

    /** A point of a rising chain, {@code along} blocks from its foot: it sways a little while it is still rising. */
    private static Vector3f chainPoint(Vector3f at, Vector3f direction, Vector3f across, float along, float length,
                                       float rise) {
        float sway = MathHelper.sin(along / length * MathHelper.PI) * 0.35f * (1.0f - rise);
        return new Vector3f(direction).mul(along).add(new Vector3f(across).mul(sway)).add(at);
    }

    /**
     * A spectral dragon: a long body of light diving from {@code at} onto {@code at + span} and climbing away past
     * it, rippling as it flies, two wings of glowing bones beating and a blazing head leading it. It reaches its
     * target {@link #DRAGON_STRIKE} of the way through its life.
     */
    static void dragon(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f span,
                       float size, int color, int secondary, float strength, float t, double now, Camera camera) {
        Vector3f target = new Vector3f(at).add(span);
        Vector3f flat = new Vector3f(span.x, 0.0f, span.z);
        if (flat.lengthSquared() < 1.0e-6f) {
            flat.set(0.0f, 0.0f, 1.0f);
        }
        flat.normalize();
        float fade = strength * Math.min(1.0f, t / 0.08f) * (t > 0.8f ? 1.0f - (t - 0.8f) / 0.2f : 1.0f);
        if (fade <= 0.0f) {
            return;
        }
        float head = Math.min(1.0f, t * 0.5f / DRAGON_STRIKE);
        Vector3f[] body = new Vector3f[DRAGON_POINTS];
        float[] widths = new float[DRAGON_POINTS];
        float[] strengths = new float[DRAGON_POINTS];
        for (int index = 0; index < DRAGON_POINTS; index++) {
            float share = index / (float) (DRAGON_POINTS - 1);
            float s = Math.max(0.0f, head - DRAGON_BODY * share);
            Vector3f point = dragonPath(at, target, flat, size, s);
            Vector3f ahead = dragonPath(at, target, flat, size, Math.min(1.0f, s + 0.01f)).sub(point);
            Vector3f side = ahead.lengthSquared() < 1.0e-8f ? new Vector3f(flat).cross(UP)
                    : new Vector3f(ahead).cross(UP);
            if (side.lengthSquared() < 1.0e-8f) {
                side.set(1.0f, 0.0f, 0.0f);
            }
            side.normalize();
            float ripple = (float) Math.sin(index * 0.5 - now * 0.4) * 0.12f * size * share;
            body[index] = point.add(side.mul(ripple));
            widths[index] = size * MathHelper.lerp(share, 0.17f, 0.02f);
            strengths[index] = fade * MathHelper.lerp(share, 1.0f, 0.3f);
        }
        Vector3f eye = new Vector3f();
        float[] halo = new float[DRAGON_POINTS];
        for (int index = 0; index < DRAGON_POINTS; index++) {
            halo[index] = widths[index] * 2.2f;
        }
        tapered(SlashLayers.glow(consumers, SlashTextures.GLOW), entry, body, scaled(strengths, 0.6f), halo, eye,
                color);
        VertexConsumer core = SlashLayers.glow(consumers, SlashTextures.CORE);
        tapered(core, entry, body, strengths, widths, eye, secondary);
        wings(core, entry, body, size, fade, now, color);
        VertexConsumer star = SlashLayers.glow(consumers, SlashTextures.STAR);
        billboard(star, entry, body[0], camera, size * 0.22f, secondary, fade);
        billboard(star, entry, body[0], camera, size * 0.1f, 0xFFFFFF, fade);
    }

    /**
     * Where the dragon is {@code s} (0..1) along its flight: a dive curving down from where it starts onto the
     * target (the first half), then a climb away past it (the second).
     */
    private static Vector3f dragonPath(Vector3f start, Vector3f target, Vector3f flat, float size, float s) {
        Vector3f strike = new Vector3f(target).add(0.0f, 1.0f, 0.0f);
        if (s <= 0.5f) {
            float u = s * 2.0f;
            Vector3f control = new Vector3f(start).add(strike).mul(0.5f).add(0.0f, -size * 0.2f, 0.0f);
            return bezier(start, control, strike, u);
        }
        float u = (s - 0.5f) * 2.0f;
        Vector3f control = new Vector3f(flat).mul(size * 0.9f).add(strike);
        Vector3f away = new Vector3f(flat).mul(size * 1.6f).add(strike).add(0.0f, size * 1.2f, 0.0f);
        return bezier(strike, control, away, u);
    }

    /** Two wings of glowing bones fanning out from the dragon's shoulders, beating. */
    private static void wings(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f[] body, float size,
                              float fade, double now, int color) {
        int shoulder = 4;
        Vector3f root = body[shoulder];
        Vector3f forward = new Vector3f(body[shoulder - 1]).sub(body[shoulder + 1]);
        if (forward.lengthSquared() < 1.0e-8f) {
            return;
        }
        forward.normalize();
        Vector3f side = new Vector3f(forward).cross(UP);
        if (side.lengthSquared() < 1.0e-6f) {
            side.set(1.0f, 0.0f, 0.0f);
        }
        side.normalize();
        Vector3f lift = new Vector3f(side).cross(forward).normalize();
        float beat = (float) Math.sin(now * 0.35) * 0.7f;
        Vector3f eye = new Vector3f();
        for (int wing = -1; wing <= 1; wing += 2) {
            for (int bone = 0; bone < WING_BONES; bone++) {
                float span = size * (0.55f - 0.08f * bone);
                float back = size * 0.12f * bone;
                Vector3f out = new Vector3f(side).mul(MathHelper.cos(beat) * span * wing)
                        .add(new Vector3f(lift).mul(MathHelper.sin(beat) * span));
                Vector3f tip = new Vector3f(root).add(out).sub(new Vector3f(forward).mul(back));
                Vector3f middle = new Vector3f(root).lerp(tip, 0.5f).add(new Vector3f(lift).mul(size * 0.05f));
                Vector3f[] line = {new Vector3f(root), middle, tip};
                float[] strengths = {fade, fade * 0.8f, fade * 0.4f};
                float[] widths = {size * 0.06f, size * 0.04f, size * 0.015f};
                tapered(buffer, entry, line, strengths, widths, eye, color);
            }
        }
    }

    /**
     * A huge tentacle bursting out of the ground: a dark, see-through body thinning to its tip with turquoise light
     * running up its middle and glowing eyes along it. It rises curling, slams its top over and sinks back.
     */
    static void tentacle(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f reach,
                         float thickness, int color, int secondary, float strength, float t, double now,
                         Camera camera) {
        float height = reach.length();
        if (height < 1.0e-3f) {
            return;
        }
        Vector3f up = new Vector3f(reach).div(height);
        Vector3f over = new Vector3f(reach.x, 0.0f, reach.z);
        if (over.lengthSquared() < 1.0e-6f) {
            over.set(1.0f, 0.0f, 0.0f);
        }
        over.normalize();
        Vector3f side = new Vector3f(up).cross(over);
        if (side.lengthSquared() < 1.0e-6f) {
            side.set(0.0f, 0.0f, 1.0f);
        }
        side.normalize();
        float rise = easeOut(Math.min(1.0f, t / 0.3f));
        float slam = t < 0.35f ? 0.0f : easeOut(Math.min(1.0f, (t - 0.35f) / 0.2f));
        float sink = t > 0.7f ? (t - 0.7f) / 0.3f : 0.0f;
        float length = height * rise * (1.0f - 0.8f * sink);
        float fade = strength * (1.0f - sink);
        Vector3f[] points = new Vector3f[TENTACLE_POINTS];
        float[] widths = new float[TENTACLE_POINTS];
        float[] strengths = new float[TENTACLE_POINTS];
        for (int index = 0; index < TENTACLE_POINTS; index++) {
            float share = index / (float) (TENTACLE_POINTS - 1);
            float curl = MathHelper.sin(share * 3.8f + (float) now * 0.25f) * 0.22f * height * share;
            float bend = slam * share * share * height * 0.7f;
            points[index] = new Vector3f(up).mul(length * share - bend * 0.6f)
                    .add(new Vector3f(side).mul(curl)).add(new Vector3f(over).mul(bend)).add(at);
            widths[index] = thickness * MathHelper.lerp(share, 1.0f, 0.15f);
            strengths[index] = fade * MathHelper.lerp(share, 0.9f, 0.6f);
        }
        Vector3f eye = new Vector3f();
        tapered(SlashLayers.soft(consumers, SlashTextures.GLOW), entry, points, scaled(strengths, 0.9f), widths, eye,
                secondary, false);
        tapered(SlashLayers.glow(consumers, SlashTextures.CORE), entry, points, scaled(strengths, 0.8f),
                scaled(widths, 0.35f), eye, color, true);
        VertexConsumer star = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (int eyeIndex = 0; eyeIndex < 3; eyeIndex++) {
            int index = (int) ((0.3f + 0.22f * eyeIndex) * (TENTACLE_POINTS - 1));
            Vector3f where = new Vector3f(side).mul(widths[index] * 0.35f).add(points[index]);
            billboard(star, entry, where, camera, thickness * 0.18f, color, fade);
        }
        EffectMesh.square(SlashLayers.glow(consumers, SlashTextures.CRACKS), entry,
                new Vector3f(at).add(0.0f, 0.03f, 0.0f), new Vector3f(1.0f, 0.0f, 0.0f), new Vector3f(0.0f, 0.0f, 1.0f),
                thickness * 1.6f * rise, color, fade * 0.8f, true);
    }

    /**
     * A great magic seal: rings within rings, a six-pointed star turning against them, runes circling and a bright
     * heart, opening out from its middle and fading at the end.
     */
    static void seal(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f facing,
                     float radius, int color, int secondary, float strength, float t) {
        Vector3f normal = new Vector3f(facing);
        if (normal.lengthSquared() < 1.0e-8f) {
            normal.set(0.0f, 1.0f, 0.0f);
        }
        normal.normalize();
        Vector3f axisA = new Vector3f(normal).cross(Math.abs(normal.y) > 0.9f ? new Vector3f(1.0f, 0.0f, 0.0f) : UP)
                .normalize();
        Vector3f axisB = new Vector3f(normal).cross(axisA).normalize();
        float open = easeOut(Math.min(1.0f, t / 0.15f));
        float fade = strength * (t > 0.8f ? 1.0f - (t - 0.8f) / 0.2f : 1.0f);
        float r = radius * open;
        float spin = t * 1.6f;
        VertexConsumer rings = SlashLayers.glow(consumers, SlashTextures.RING);
        EffectMesh.ring(rings, entry, at, axisA, axisB, r * 0.92f, r, SEAL_SEGMENTS, spin * 0.1f, color, fade, true);
        EffectMesh.ring(rings, entry, at, axisA, axisB, r * 0.6f, r * 0.66f, SEAL_SEGMENTS, -spin * 0.1f, secondary,
                fade * 0.9f, true);
        EffectMesh.ring(rings, entry, at, axisA, axisB, r * 0.24f, r * 0.3f, SEAL_SEGMENTS, spin * 0.2f, color,
                fade, true);
        VertexConsumer lines = SlashLayers.glow(consumers, SlashTextures.CORE);
        float width = Math.max(0.06f, radius * 0.025f);
        for (int point = 0; point < SEAL_STAR_POINTS; point++) {
            Vector3f from = onCircle(at, axisA, axisB, r * 0.9f, -spin + point * MathHelper.TAU / SEAL_STAR_POINTS);
            Vector3f to = onCircle(at, axisA, axisB, r * 0.9f,
                    -spin + (point + 2) * MathHelper.TAU / SEAL_STAR_POINTS);
            flat(lines, entry, from, to, normal, width, color, fade);
        }
        for (int point = 0; point < SEAL_STAR_POINTS; point++) {
            Vector3f from = onCircle(at, axisA, axisB, r * 0.6f, spin + point * MathHelper.TAU / SEAL_STAR_POINTS);
            Vector3f to = onCircle(at, axisA, axisB, r * 0.6f, spin + (point + 1) * MathHelper.TAU / SEAL_STAR_POINTS);
            flat(lines, entry, from, to, normal, width * 0.8f, secondary, fade * 0.8f);
        }
        VertexConsumer runes = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (int rune = 0; rune < SEAL_RUNES; rune++) {
            Vector3f where = onCircle(at, axisA, axisB, r * 0.78f, spin * 0.5f + rune * MathHelper.TAU / SEAL_RUNES);
            EffectMesh.square(runes, entry, where, axisA, axisB, r * 0.05f, rune % 2 == 0 ? color : secondary,
                    fade * (0.6f + 0.4f * MathHelper.sin((float) (t * 20.0f + rune))), true);
        }
        EffectMesh.square(runes, entry, at, axisA, axisB, r * 0.22f * (1.0f + 0.15f * MathHelper.sin(t * 30.0f)),
                0xFFFFFF, fade, true);
    }

    /**
     * A clock face of light on the ground: an outer ring, twelve hour marks, two hands turning backwards and a
     * bright pin, beating once a second, for as long as time is slowed there.
     */
    static void clock(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, float radius,
                      int color, int secondary, float strength, float t) {
        Vector3f axisA = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisB = new Vector3f(0.0f, 0.0f, 1.0f);
        float ticks = t * CLOCK_LIFE;
        float open = easeOut(Math.min(1.0f, ticks / 8.0f));
        float fade = strength * Math.min(1.0f, (CLOCK_LIFE - ticks) / 16.0f);
        float beat = 0.85f + 0.15f * (float) Math.exp(-(ticks % 20.0f) * 0.3f);
        float r = radius * open;
        VertexConsumer rings = SlashLayers.glow(consumers, SlashTextures.RING);
        EffectMesh.ring(rings, entry, at, axisA, axisB, r * 0.93f, r, SEAL_SEGMENTS, 0.0f, color, fade * beat, true);
        EffectMesh.ring(rings, entry, at, axisA, axisB, r * 0.5f, r * 0.53f, SEAL_SEGMENTS, 0.0f, color,
                fade * 0.6f, true);
        Vector3f normal = new Vector3f(0.0f, 1.0f, 0.0f);
        VertexConsumer lines = SlashLayers.glow(consumers, SlashTextures.CORE);
        for (int hour = 0; hour < CLOCK_HOURS; hour++) {
            float angle = hour * MathHelper.TAU / CLOCK_HOURS;
            float inner = hour % 3 == 0 ? 0.74f : 0.8f;
            flat(lines, entry, onCircle(at, axisA, axisB, r * inner, angle),
                    onCircle(at, axisA, axisB, r * 0.9f, angle),
                    normal, Math.max(0.08f, radius * 0.02f), 0xFFFFFF, fade * beat);
        }
        // The hands turn back: the minute hand a turn every ten seconds, the hour hand twelve times slower.
        float minute = -ticks * MathHelper.TAU / 200.0f;
        float hour = minute / 12.0f;
        flat(lines, entry, at, onCircle(at, axisA, axisB, r * 0.82f, minute), normal, Math.max(0.1f, radius * 0.03f),
                color, fade);
        flat(lines, entry, at, onCircle(at, axisA, axisB, r * 0.5f, hour), normal, Math.max(0.14f, radius * 0.04f),
                color, fade);
        EffectMesh.square(SlashLayers.glow(consumers, SlashTextures.STAR), entry, new Vector3f(at).add(0.0f, 0.02f,
                0.0f), axisA, axisB, r * 0.12f, 0xFFFFFF, fade * beat, true);
        EffectMesh.ring(SlashLayers.glow(consumers, SlashTextures.AIR), entry, new Vector3f(at).add(0.0f, 0.01f,
                0.0f), axisA, axisB, 0.0f, r * 0.9f, SEAL_SEGMENTS, 0.0f, secondary, fade * 0.35f, true);
    }

    /**
     * A giant crown coming down over a creature: a gold band, spikes rising from it with bubbles of every colour
     * on their points, the whole of it turning; it settles and blazes before it bursts.
     */
    static void crown(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, float radius,
                      int color, int secondary, float strength, float t, double now, Camera camera) {
        float fall = easeOut(Math.min(1.0f, t / 0.5f));
        float blaze = t < 0.6f ? 0.0f : Math.min(1.0f, (t - 0.6f) / 0.15f);
        float fade = strength * (t > 0.75f ? Math.max(0.0f, 1.0f - (t - 0.75f) / 0.25f) * 1.5f : 1.0f);
        Vector3f base = new Vector3f(at).add(0.0f, 3.0f * (1.0f - fall) + 0.2f, 0.0f);
        float spin = (float) now * 0.06f;
        Vector3f axisA = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f axisB = new Vector3f(0.0f, 0.0f, 1.0f);
        float r = radius * (1.0f + 0.25f * blaze);
        VertexConsumer band = SlashLayers.glow(consumers, SlashTextures.RING);
        EffectMesh.ring(band, entry, base, axisA, axisB, r * 0.82f, r, SEAL_SEGMENTS, spin * 0.2f, color, fade, true);
        EffectMesh.ring(band, entry, new Vector3f(base).add(0.0f, r * 0.12f, 0.0f), axisA, axisB, r * 0.84f, r * 0.94f,
                SEAL_SEGMENTS, -spin * 0.2f, secondary, fade * 0.7f, true);
        Vector3f eye = new Vector3f();
        VertexConsumer spikes = SlashLayers.glow(consumers, SlashTextures.CORE);
        Vector3f[] tips = new Vector3f[CROWN_SPIKES];
        for (int spike = 0; spike < CROWN_SPIKES; spike++) {
            float angle = spin + spike * MathHelper.TAU / CROWN_SPIKES;
            Vector3f foot = onCircle(base, axisA, axisB, r * 0.92f, angle);
            float tall = r * (spike % 2 == 0 ? 0.95f : 0.65f);
            Vector3f tip = new Vector3f(foot).add(0.0f, tall, 0.0f);
            tips[spike] = tip;
            tapered(spikes, entry, new Vector3f[] {foot, new Vector3f(foot).lerp(tip, 0.5f), tip},
                    new float[] {fade, fade, fade * 0.8f}, new float[] {r * 0.22f, r * 0.14f, r * 0.04f}, eye, color,
                    true);
        }
        VertexConsumer bubbles = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (int spike = 0; spike < CROWN_SPIKES; spike++) {
            billboard(bubbles, entry, tips[spike], camera, r * (0.12f + 0.1f * blaze),
                    RAINBOW[spike % RAINBOW.length], fade);
        }
        billboard(bubbles, entry, new Vector3f(base).add(0.0f, r * 0.4f, 0.0f), camera, r * (0.3f + 0.5f * blaze),
                0xFFFFFF, fade * (0.4f + 0.6f * blaze));
    }

    /**
     * A thread of light: it shoots out from the hand to its end in the first few ticks, quivers taut (a standing
     * wave dying away), jerks once as it pulls, then fades; a pale core inside a glow of the main colour, a glint
     * where it hooks on.
     */
    static void thread(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f axis,
                       float width, int color, int secondary, float strength, float t, Camera camera) {
        float length = axis.length();
        if (length < 1.0e-3f) {
            return;
        }
        float shoot = easeOut(Math.min(1.0f, t / 0.2f));
        float fade = strength * (t > 0.6f ? Math.max(0.0f, 1.0f - (t - 0.6f) / 0.4f) : 1.0f);
        // The pull: a jerk a third of the way through, the far end drawn back towards the hand.
        float jerk = pulse(t * THREAD_LIFE, 4.5f);
        Vector3f end = new Vector3f(axis).mul(shoot * (1.0f - 0.08f * jerk)).add(at);
        Vector3f side = perpendicular(axis);
        float amplitude = Math.min(0.25f, 0.05f * length) * (1.0f - t) * MathHelper.sin(t * 45.0f);
        Vector3f[] points = new Vector3f[THREAD_POINTS];
        for (int index = 0; index < THREAD_POINTS; index++) {
            float u = index / (float) (THREAD_POINTS - 1);
            float bow = amplitude * MathHelper.sin(u * MathHelper.PI);
            points[index] = new Vector3f(at).lerp(end, u).add(new Vector3f(side).mul(bow));
        }
        Vector3f eye = new Vector3f();
        float glow = fade * (0.7f + 0.3f * jerk);
        tapered(SlashLayers.glow(consumers, SlashTextures.GLOW), entry, points, constant(THREAD_POINTS, glow * 0.8f),
                constant(THREAD_POINTS, width * 4.0f), eye, color);
        tapered(SlashLayers.glow(consumers, SlashTextures.CORE), entry, points, constant(THREAD_POINTS, glow),
                constant(THREAD_POINTS, width), eye, secondary);
        VertexConsumer glints = SlashLayers.glow(consumers, SlashTextures.STAR);
        billboard(glints, entry, end, camera, 0.12f + 0.12f * jerk, secondary, fade);
        billboard(glints, entry, at, camera, 0.06f, color, fade * 0.6f);
    }

    /**
     * A stave of music: five lines unrolling from the baton to the creature in a couple of ticks, rippling, and
     * notes (a bright head on a stem) running along them one after another to burst where the stave ends, the
     * first as the blow lands.
     */
    static void staff(VertexConsumerProvider consumers, MatrixStack.Entry entry, Vector3f at, Vector3f axis,
                      float height, int color, int secondary, float strength, float t, Camera camera) {
        if (axis.lengthSquared() < 1.0e-6f) {
            return;
        }
        float unroll = easeOut(Math.min(1.0f, t / 0.15f));
        float fade = strength * (t > 0.7f ? Math.max(0.0f, 1.0f - (t - 0.7f) / 0.3f) : 1.0f);
        Vector3f side = perpendicular(axis);
        Vector3f across = new Vector3f(side).cross(axis).normalize();
        float spacing = height / (STAFF_LINES - 1);
        Vector3f[][] lines = new Vector3f[STAFF_LINES][STAFF_POINTS];
        for (int line = 0; line < STAFF_LINES; line++) {
            float offset = (line - (STAFF_LINES - 1) * 0.5f) * spacing;
            for (int index = 0; index < STAFF_POINTS; index++) {
                float u = index / (float) (STAFF_POINTS - 1) * unroll;
                float ripple = MathHelper.sin(u * 6.0f - t * 12.0f) * height * 0.08f;
                lines[line][index] = new Vector3f(axis).mul(u).add(at)
                        .add(new Vector3f(across).mul(offset + ripple));
            }
        }
        Vector3f[] heads = new Vector3f[STAFF_NOTES];
        float[] arrived = new float[STAFF_NOTES];
        for (int note = 0; note < STAFF_NOTES; note++) {
            float u = MathHelper.clamp((t - 0.02f - note * 0.05f) / 0.2f, 0.0f, 1.0f);
            int line = (note * 2 + 1) % STAFF_LINES;
            float offset = (line - (STAFF_LINES - 1) * 0.5f) * spacing;
            heads[note] = new Vector3f(axis).mul(easeOut(u)).add(at).add(new Vector3f(across).mul(offset));
            arrived[note] = u >= 1.0f ? 1.0f : 0.0f;
        }
        Vector3f eye = new Vector3f();
        VertexConsumer glow = SlashLayers.glow(consumers, SlashTextures.GLOW);
        for (Vector3f[] line : lines) {
            tapered(glow, entry, line, ramp(STAFF_POINTS, fade * 0.3f, fade * 0.6f), constant(STAFF_POINTS,
                    height * 0.12f), eye, color);
        }
        VertexConsumer core = SlashLayers.glow(consumers, SlashTextures.CORE);
        for (Vector3f[] line : lines) {
            tapered(core, entry, line, ramp(STAFF_POINTS, fade * 0.5f, fade * 0.9f), constant(STAFF_POINTS,
                    height * 0.025f), eye, secondary);
        }
        for (int note = 0; note < STAFF_NOTES; note++) {
            if (arrived[note] > 0.0f) {
                continue;
            }
            Vector3f stemTop = new Vector3f(across).mul(height * 0.55f).add(heads[note]);
            tapered(core, entry, new Vector3f[] {heads[note], stemTop}, new float[] {fade, fade * 0.8f},
                    new float[] {height * 0.05f, height * 0.04f}, eye, secondary);
        }
        VertexConsumer stars = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (int note = 0; note < STAFF_NOTES; note++) {
            float size = height * (arrived[note] > 0.0f ? 0.45f * (1.0f - t) : 0.16f);
            billboard(stars, entry, heads[note], camera, size, note % 2 == 0 ? secondary : color, fade);
        }
    }

    /** A unit vector square to {@code axis}, lying level where it can. */
    private static Vector3f perpendicular(Vector3f axis) {
        Vector3f side = new Vector3f(axis).cross(UP);
        if (side.lengthSquared() < 1.0e-8f) {
            side.set(1.0f, 0.0f, 0.0f);
        }
        return side.normalize();
    }

    /** A point on a circle of radius {@code r} round {@code center} in the plane of two axes. */
    private static Vector3f onCircle(Vector3f center, Vector3f axisA, Vector3f axisB, float r, float angle) {
        return new Vector3f(axisA).mul(MathHelper.cos(angle) * r)
                .add(new Vector3f(axisB).mul(MathHelper.sin(angle) * r))
                .add(center);
    }

    /** A straight strip of light from {@code from} to {@code to} lying in the plane facing {@code normal}. */
    private static void flat(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f from, Vector3f to,
                             Vector3f normal, float width, int color, float strength) {
        Vector3f along = new Vector3f(to).sub(from);
        if (along.lengthSquared() < 1.0e-10f) {
            return;
        }
        Vector3f side = along.cross(normal).normalize().mul(width * 0.5f);
        EffectMesh.vertex(buffer, entry, new Vector3f(from).add(side), 0.0f, 0.0f, color, strength, true);
        EffectMesh.vertex(buffer, entry, new Vector3f(from).sub(side), 0.0f, 1.0f, color, strength, true);
        EffectMesh.vertex(buffer, entry, new Vector3f(to).sub(side), 1.0f, 1.0f, color, strength, true);
        EffectMesh.vertex(buffer, entry, new Vector3f(to).add(side), 1.0f, 0.0f, color, strength, true);
    }

    /**
     * A ribbon through {@code points} facing the eye, {@code widths} wide at each point, its texture's u running
     * along it and v across.
     */
    private static void tapered(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f[] points, float[] strengths,
                                float[] widths, Vector3f eye, int color) {
        tapered(buffer, entry, points, strengths, widths, eye, color, true);
    }

    /** As {@link #tapered(VertexConsumer, MatrixStack.Entry, Vector3f[], float[], float[], Vector3f, int)}, added
     * to what is behind it ({@code additive}) or laid over it. */
    private static void tapered(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f[] points, float[] strengths,
                                float[] widths, Vector3f eye, int color, boolean additive) {
        int count = points.length;
        if (count < 2 || strengths.length != count || widths.length != count) {
            return;
        }
        Vector3f[] left = new Vector3f[count];
        Vector3f[] right = new Vector3f[count];
        for (int index = 0; index < count; index++) {
            Vector3f along = new Vector3f(points[Math.min(count - 1, index + 1)]).sub(points[Math.max(0, index - 1)]);
            Vector3f toEye = new Vector3f(eye).sub(points[index]);
            Vector3f side = along.cross(toEye);
            if (side.lengthSquared() < 1.0e-10f) {
                side.set(0.0f, 1.0f, 0.0f);
            }
            side.normalize().mul(widths[index] * 0.5f);
            left[index] = new Vector3f(points[index]).add(side);
            right[index] = new Vector3f(points[index]).sub(side);
        }
        for (int index = 0; index + 1 < count; index++) {
            float u0 = index / (float) (count - 1);
            float u1 = (index + 1) / (float) (count - 1);
            EffectMesh.vertex(buffer, entry, left[index], u0, 0.0f, color, strengths[index], additive);
            EffectMesh.vertex(buffer, entry, right[index], u0, 1.0f, color, strengths[index], additive);
            EffectMesh.vertex(buffer, entry, right[index + 1], u1, 1.0f, color, strengths[index + 1], additive);
            EffectMesh.vertex(buffer, entry, left[index + 1], u1, 0.0f, color, strengths[index + 1], additive);
        }
    }

    /** A square of light facing the camera. */
    private static void billboard(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, Camera camera,
                                  float half, int color, float strength) {
        if (half <= 0.0f || strength <= 0.0f) {
            return;
        }
        Vector3f right = camera.getRotation().transform(new Vector3f(1.0f, 0.0f, 0.0f));
        Vector3f up = camera.getRotation().transform(new Vector3f(0.0f, 1.0f, 0.0f));
        EffectMesh.square(buffer, entry, at, right, up, half, color, strength, true);
    }

    private static Vector3f bezier(Vector3f from, Vector3f control, Vector3f to, float u) {
        float a = (1.0f - u) * (1.0f - u);
        float b = 2.0f * u * (1.0f - u);
        float c = u * u;
        return new Vector3f(from).mul(a).add(new Vector3f(control).mul(b)).add(new Vector3f(to).mul(c));
    }

    /** A bump 0..1..0 about two ticks wide round {@code at} ticks. */
    private static float pulse(float ticks, float at) {
        float distance = Math.abs(ticks - at);
        return distance >= 2.0f ? 0.0f : 1.0f - distance / 2.0f;
    }

    /** A fixed pseudo-random number 0..1 for three integers (the same every frame for the same ones). */
    private static float noise(int a, int b, int c) {
        int hash = a * 73856093 ^ b * 19349663 ^ c * 83492791;
        hash ^= hash >>> 13;
        hash *= 0x5bd1e995;
        hash ^= hash >>> 15;
        return (hash & 0xFFFF) / 65535.0f;
    }

    private static float[] constant(int count, float value) {
        float[] values = new float[count];
        Arrays.fill(values, value);
        return values;
    }

    /** Values running evenly from {@code first} to {@code last}. */
    private static float[] ramp(int count, float first, float last) {
        float[] values = new float[count];
        for (int index = 0; index < count; index++) {
            values[index] = MathHelper.lerp(index / (float) Math.max(1, count - 1), first, last);
        }
        return values;
    }

    private static float[] scaled(float[] values, float factor) {
        float[] scaled = new float[values.length];
        for (int index = 0; index < values.length; index++) {
            scaled[index] = values[index] * factor;
        }
        return scaled;
    }

    private static float easeOut(float t) {
        float u = 1.0f - MathHelper.clamp(t, 0.0f, 1.0f);
        return 1.0f - u * u * u;
    }
}
