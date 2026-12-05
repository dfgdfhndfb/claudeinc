package com.example.bubblegun.client.slash;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.TintedParticleEffect;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.util.List;

/**
 * The pixel fragments and sparks a striking blade throws off along its path: spread over the very path the blade
 * swept since the last frame (so a fast swing leaves an even line of them at any frame rate), from the outer part
 * of the blade line, drifting on in the way it moved. Each weapon throws its own kind (see
 * {@link SlashStyle.SparkKind}); the count follows the blade's speed, how hard the move strikes and the effect
 * level.
 */
@Environment(EnvType.CLIENT)
final class SwingSparks {

    /** The most fragments one trail throws off in one frame (a long frame after a stall). */
    private static final int MAX_PER_FRAME = 14;
    /** Fewer in first person, where they fly right in front of the eyes. */
    private static final float FIRST_PERSON_SHARE = 0.45f;
    /** How much of the blade's own speed a fragment keeps. */
    private static final float CARRY = 0.12f;
    private static final float SCATTER = 0.05f;

    private SwingSparks() {
    }

    /**
     * Throws off this frame's fragments along a held or flying blade's trail.
     *
     * @param color    the trail's glow colour (0xRRGGBB)
     * @param velocity how fast and which way the blade's tip moves now (blocks per tick, in the world)
     * @param stretch  the first person widening of the view (see {@link SwingTrail#toWorld})
     */
    static void emit(SwingTrail trail, WeaponAnchors anchors, SlashStyle style, int color, Vector3f velocity,
                     float stretch, boolean firstPerson, double now) {
        VisualConfig config = VisualConfig.get();
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null || !trail.drawable()) {
            return;
        }
        SwingTrail.Placement newest = new SwingTrail.Placement();
        trail.placement(trail.newest(), newest);
        float speed = velocity.length();
        float level = newest.strike * newest.emphasis
                * smooth(style.minSpeed(), style.fullSpeed(), speed);
        float rate = style.sparks().rate() * level * config.intensity().countScale()
                * (firstPerson ? FIRST_PERSON_SHARE : 1.0f);
        if (!config.combatEffects() || !config.particles()) {
            rate = 0.0f;
        }
        double[] step = trail.sparkStep(now, rate);
        int count = Math.min(MAX_PER_FRAME, (int) step[1]);
        if (count <= 0) {
            return;
        }
        Random random = world.getRandom();
        List<WeaponAnchors.Point> line = anchors.blades().get(0).trail();
        Vector3f drift = new Vector3f(velocity).mul(CARRY);
        SwingTrail.Placement pose = new SwingTrail.Placement();
        Vector3f point = new Vector3f();
        Vec3d origin = trail.origin();
        for (int index = 0; index < count; index++) {
            trail.placement(now - random.nextDouble() * step[0], pose);
            // Mostly from the outer half of the blade, where it moves fastest.
            float along = 1.0f - random.nextFloat() * random.nextFloat();
            pointOnLine(line, along, point).mul(1.0f / 16.0f);
            SwingTrail.toWorld(pose, point, stretch, point);
            ParticleEffect effect = effect(style, color, random, index);
            world.addParticle(effect, origin.x + point.x, origin.y + point.y, origin.z + point.z,
                    drift.x + (random.nextFloat() - 0.5f) * 2.0f * SCATTER,
                    drift.y + (random.nextFloat() - 0.5f) * 2.0f * SCATTER + lift(style.sparks().kind()),
                    drift.z + (random.nextFloat() - 0.5f) * 2.0f * SCATTER);
        }
    }

    /** What one fragment is, by the weapon's kind: two sorts mixed, the second one in three times. */
    private static ParticleEffect effect(SlashStyle style, int color, Random random, int index) {
        boolean second = index % 3 == 2;
        float size = 0.6f + random.nextFloat() * 0.5f;
        return switch (style.sparks().kind()) {
            case STEEL -> second ? BubbleParticles.METAL_SPARK
                    : new TintedParticleEffect(BubbleParticles.SPARK_STREAK, mix(style.core(), 0xFFFFFF, 0.5f), size);
            case MAGIC -> second ? new TintedParticleEffect(BubbleParticles.ENERGY_MOTE, style.core(), size)
                    : new TintedParticleEffect(BubbleParticles.MAGIC_SPARK, color, size);
            case SHADOW -> second ? new TintedParticleEffect(BubbleParticles.MAGIC_SPARK, color, size)
                    : new TintedParticleEffect(BubbleParticles.SMOKE_WISP, 0x24123E, size * 1.3f);
            case EMBER -> second ? BubbleParticles.METAL_SPARK
                    : new TintedParticleEffect(BubbleParticles.SPARK_STREAK, color, size);
            case BUBBLE -> second ? BubbleParticles.TINY_BUBBLE
                    : new TintedParticleEffect(BubbleParticles.GLOWING_BUBBLE, color, size * 0.7f);
            case PRISM -> new TintedParticleEffect(second ? BubbleParticles.MAGIC_SPARK : BubbleParticles.CRYSTAL_SHARD,
                    MathHelper.hsvToRgb(random.nextFloat(), 0.45f, 1.0f), size);
            case SHARD -> second ? new TintedParticleEffect(BubbleParticles.ENERGY_MOTE, style.core(), size)
                    : new TintedParticleEffect(BubbleParticles.ENERGY_SHARD, color, size);
        };
    }

    /** Upward speed added to a kind's fragments: embers fall away, bubbles and shadow drift up. */
    private static float lift(SlashStyle.SparkKind kind) {
        return switch (kind) {
            case EMBER, STEEL -> -0.02f;
            case BUBBLE, SHADOW -> 0.02f;
            default -> 0.0f;
        };
    }

    /** The point {@code share} of the way along a line of two or more points (model pixels). */
    private static Vector3f pointOnLine(List<WeaponAnchors.Point> line, float share, Vector3f out) {
        float position = MathHelper.clamp(share, 0.0f, 1.0f) * (line.size() - 1);
        int index = Math.min(line.size() - 2, (int) position);
        float fraction = position - index;
        WeaponAnchors.Point a = line.get(index);
        WeaponAnchors.Point b = line.get(index + 1);
        return out.set(a.x() + (b.x() - a.x()) * fraction, a.y() + (b.y() - a.y()) * fraction,
                a.z() + (b.z() - a.z()) * fraction);
    }

    private static float smooth(float from, float full, float value) {
        float t = MathHelper.clamp((value - from) / Math.max(1.0e-4f, full - from), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    /** {@code a} moved {@code amount} of the way to {@code b} (0xRRGGBB colours). */
    private static int mix(int a, int b, float amount) {
        int red = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * amount);
        int green = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * amount);
        int blue = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * amount);
        return (red << 16) | (green << 8) | blue;
    }
}
