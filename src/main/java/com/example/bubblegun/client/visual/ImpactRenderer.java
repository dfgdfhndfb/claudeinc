package com.example.bubblegun.client.visual;

import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.ImpactFx;
import com.example.bubblegun.visual.ImpactPayload;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.visual.WeaponVisuals;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

/**
 * Draws a hit of one of the mod's weapons ({@link ImpactPayload}) in layers, all scaled by how hard it landed:
 * <ol>
 *   <li>a flash: a burst of rays and a ring of light in the weapon's colour;</li>
 *   <li>a spray of spark streaks bursting back out of the struck side, in the colour of what was struck;</li>
 *   <li>debris of the material: steel sparks, bone chips, crystal shards, bubbles, foam, energy or soap
 *       droplets, thrown along the same spray;</li>
 *   <li>the weapon family's mark: crescent cuts for blades, a shockwave rolling over the ground for blunt
 *       weapons, a rune and a swirl of motes for magic, a ring of bubbles for bubble weapons, a puff for foam;</li>
 *   <li>a few motes of the weapon's colour lingering after the blow.</li>
 * </ol>
 * Legendary weapons throw rainbow sparks. Counts follow the particle intensity.
 */
@Environment(EnvType.CLIENT)
public final class ImpactRenderer {

    /** Half-angle of the spray of sparks around its axis, in radians. */
    private static final double SPRAY_HALF_ANGLE = 1.05;
    private static final int SHOCKWAVE_POINTS = 14;
    private static final int BUBBLE_RING_POINTS = 10;

    private ImpactRenderer() {
    }

    /** Listens for impacts. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ImpactPayload.ID, (payload, context) -> play(payload));
    }

    /** Draws one impact. */
    public static void play(ImpactPayload impact) {
        ClientWorld world = MinecraftClient.getInstance().world;
        if (world == null || !VisualConfig.get().particles()) {
            return;
        }
        Random random = world.getRandom();
        float strength = impact.strength();
        Vec3d at = impact.at();
        Vec3d blow = impact.direction().lengthSquared() < 1.0e-6 ? new Vec3d(0.0, -1.0, 0.0)
                : impact.direction().normalize();
        // Sparks burst back out of the struck side, a little upwards.
        Vec3d sprayAxis = blow.multiply(-1.0).add(0.0, 0.35, 0.0).normalize();

        flash(world, at, impact, strength);
        sparks(world, random, at, sprayAxis, impact, strength);
        debris(world, random, at, sprayAxis, impact, strength);
        mark(world, random, at, blow, impact, strength);
        linger(world, random, at, impact);
    }

    /** The flash: rays and a ring of light. */
    private static void flash(ClientWorld world, Vec3d at, ImpactPayload impact, float strength) {
        world.addParticle(BubbleParticles.IMPACT_FLASH.of(VisualPalette.FOAM_WHITE, 0.8f + 0.7f * strength),
                at.x, at.y, at.z, 0.0, 0.0, 0.0);
        world.addParticle(BubbleParticles.IMPACT_FLASH.of(accent(impact, 0.0f), 1.1f + 0.9f * strength),
                at.x, at.y, at.z, 0.0, 0.0, 0.0);
        world.addParticle(BubbleParticles.LIGHT_RING.of(accent(impact, 0.3f), 0.7f + 0.8f * strength),
                at.x, at.y, at.z, 0.0, 0.0, 0.0);
    }

    /** Spark streaks bursting out of the struck side. */
    private static void sparks(ClientWorld world, Random random, Vec3d at, Vec3d axis, ImpactPayload impact,
                               float strength) {
        int count = VisualConfig.get().count(Math.round(6 + 10 * strength));
        int color = sparkColor(impact);
        for (int i = 0; i < count; i++) {
            Vec3d velocity = cone(random, axis, SPRAY_HALF_ANGLE).multiply(0.22 + random.nextDouble() * 0.33
                    * (0.6 + strength));
            int shade = impact.legendary() ? VisualPalette.rainbow(i / (float) count)
                    : random.nextFloat() < 0.25f ? VisualPalette.FOAM_WHITE : color;
            world.addParticle(BubbleParticles.SPARK_STREAK.of(shade, 0.8f + 0.4f * strength), at.x, at.y, at.z,
                    velocity.x, velocity.y, velocity.z);
        }
    }

    /** What the struck material throws off, along the spray. */
    private static void debris(ClientWorld world, Random random, Vec3d at, Vec3d axis, ImpactPayload impact,
                               float strength) {
        int count = VisualConfig.get().count(Math.round(4 + 6 * strength));
        for (int i = 0; i < count; i++) {
            Vec3d velocity = cone(random, axis, SPRAY_HALF_ANGLE * 1.3).multiply(0.08 + random.nextDouble() * 0.2);
            world.addParticle(debrisParticle(impact.material(), random), at.x, at.y, at.z, velocity.x,
                    velocity.y + 0.05, velocity.z);
        }
        if (impact.material() == ImpactFx.Material.BUBBLE || impact.material() == ImpactFx.Material.FOAM) {
            world.addParticle(BubbleParticles.FOAM_PUFF, at.x, at.y, at.z, axis.x * 0.03, 0.01, axis.z * 0.03);
        }
        if (impact.material() == ImpactFx.Material.BUBBLE) {
            world.addParticle(BubbleParticles.BUBBLE_POP, at.x, at.y, at.z, 0.0, 0.0, 0.0);
        }
    }

    private static ParticleEffect debrisParticle(ImpactFx.Material material, Random random) {
        return switch (material) {
            case ARMORED -> BubbleParticles.METAL_SPARK;
            case BONE -> BubbleParticles.CRYSTAL_SHARD.of(0xE8E2D0, 0.8f);
            case CRYSTAL -> BubbleParticles.CRYSTAL_SHARD.of(random.nextBoolean() ? 0xB8E8FF : 0xE6D2FF);
            case BUBBLE -> random.nextFloat() < 0.2f ? BubbleParticles.IRIDESCENT_BUBBLE : BubbleParticles.TINY_BUBBLE;
            case FOAM -> random.nextBoolean() ? BubbleParticles.FOAM_FLAKE : BubbleParticles.SOAP_DROPLET;
            case ENERGY -> random.nextBoolean() ? BubbleParticles.ENERGY_SHARD.of(0xCFE8FF)
                    : BubbleParticles.ENERGY_MOTE.of(0xFFF0B0);
            case FLESH -> random.nextFloat() < 0.75f ? BubbleParticles.SOAP_DROPLET : BubbleParticles.TINY_BUBBLE;
        };
    }

    /** The weapon family's mark on the blow. */
    private static void mark(ClientWorld world, Random random, Vec3d at, Vec3d blow, ImpactPayload impact,
                             float strength) {
        switch (impact.family()) {
            case BLADE -> cuts(world, random, at, blow, impact, strength);
            case BLUNT -> shockwave(world, random, at, impact, strength);
            case MAGIC -> {
                world.addParticle(BubbleParticles.RUNE.of(impact.accent(), 1.2f), at.x, at.y, at.z, 0.0, 0.0, 0.0);
                swirl(world, at, impact.width() * 0.6, impact.accent(), VisualConfig.get().count(8));
            }
            case BUBBLE -> bubbleRing(world, at, blow, impact.accent(), strength);
            case FOAM -> {
                for (int i = 0; i < VisualConfig.get().count(3); i++) {
                    Vec3d velocity = cone(random, blow, 0.6).multiply(0.06);
                    world.addParticle(BubbleParticles.FOAM_PUFF, at.x, at.y, at.z, velocity.x, velocity.y,
                            velocity.z);
                }
            }
        }
    }

    /** One or two crescent cuts across the blow, in a plane square to it, with a thin trail of sparks. */
    private static void cuts(ClientWorld world, Random random, Vec3d at, Vec3d blow, ImpactPayload impact,
                             float strength) {
        Vec3d side = blow.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        side = side.lengthSquared() < 1.0e-6 ? new Vec3d(1.0, 0.0, 0.0) : side.normalize();
        Vec3d up = side.crossProduct(blow).normalize();
        int cuts = strength > 0.9f ? 2 : 1;
        for (int i = 0; i < cuts; i++) {
            double tilt = (random.nextDouble() - 0.5) * 1.6;
            Vec3d along = side.multiply(Math.cos(tilt)).add(up.multiply(Math.sin(tilt)));
            // The cut's tiny drift sets the way its crescent faces; it barely moves.
            Vec3d drift = along.multiply(random.nextBoolean() ? 0.02 : -0.02);
            int color = i == 0 ? accent(impact, 0.0f) : impact.secondary();
            world.addParticle(BubbleParticles.SLASH.of(color, 0.9f + 0.6f * strength), at.x, at.y, at.z, drift.x,
                    drift.y, drift.z);
            int trail = VisualConfig.get().count(5);
            for (int j = 0; j < trail; j++) {
                double share = (j / (double) Math.max(1, trail - 1) - 0.5) * impact.width() * 1.4;
                Vec3d point = at.add(along.multiply(share));
                world.addParticle(BubbleParticles.MAGIC_SPARK.of(color, 0.6f), point.x, point.y, point.z,
                        drift.x * 2.0, drift.y * 2.0, drift.z * 2.0);
            }
        }
    }

    /** A ring of dust and foam rolling out over the ground under the target, and a ring of light. */
    private static void shockwave(ClientWorld world, Random random, Vec3d at, ImpactPayload impact,
                                  float strength) {
        double groundY = at.y - impact.drop() + 0.1;
        int points = VisualConfig.get().count(SHOCKWAVE_POINTS);
        double radius = impact.width() * 0.6;
        double speed = 0.12 + 0.1 * strength;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points + random.nextDouble() * 0.2;
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            world.addParticle(i % 2 == 0 ? BubbleParticles.FOAM_PUFF : BubbleParticles.DUST_MOTE,
                    at.x + x * radius, groundY, at.z + z * radius, x * speed, 0.01, z * speed);
        }
        world.addParticle(BubbleParticles.LIGHT_RING.of(impact.accent(), 1.4f + strength), at.x, groundY + 0.2,
                at.z, 0.0, 0.0, 0.0);
    }

    /** Motes spiralling up round the struck point. */
    private static void swirl(ClientWorld world, Vec3d at, double radius, int color, int count) {
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2.0 * i / Math.max(1, count);
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            world.addParticle(BubbleParticles.ENERGY_MOTE.of(color), at.x + x * radius, at.y - 0.2,
                    at.z + z * radius, -z * 0.05, 0.04, x * 0.05);
        }
    }

    /** A ring of glowing bubbles bursting out square to the blow. */
    private static void bubbleRing(ClientWorld world, Vec3d at, Vec3d blow, int color, float strength) {
        Vec3d side = blow.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        side = side.lengthSquared() < 1.0e-6 ? new Vec3d(1.0, 0.0, 0.0) : side.normalize();
        Vec3d up = side.crossProduct(blow).normalize();
        int points = VisualConfig.get().count(BUBBLE_RING_POINTS);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / Math.max(1, points);
            Vec3d out = side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle))).multiply(0.08 + 0.06
                    * strength);
            world.addParticle(BubbleParticles.GLOWING_BUBBLE.of(color, 0.8f), at.x, at.y, at.z, out.x, out.y, out.z);
        }
    }

    /** A few motes of the weapon's colour drifting where the blow landed. */
    private static void linger(ClientWorld world, Random random, Vec3d at, ImpactPayload impact) {
        for (int i = 0; i < VisualConfig.get().count(3); i++) {
            world.addParticle(BubbleParticles.ENERGY_MOTE.of(accent(impact, i * 0.3f)),
                    at.x + (random.nextDouble() - 0.5) * 0.4, at.y + (random.nextDouble() - 0.5) * 0.4,
                    at.z + (random.nextDouble() - 0.5) * 0.4, 0.0, 0.015, 0.0);
        }
    }

    /** A direction within {@code halfAngle} of {@code axis}, spread evenly over the cone. */
    private static Vec3d cone(Random random, Vec3d axis, double halfAngle) {
        Vec3d side = axis.crossProduct(Math.abs(axis.y) < 0.9 ? new Vec3d(0.0, 1.0, 0.0) : new Vec3d(1.0, 0.0, 0.0))
                .normalize();
        Vec3d up = side.crossProduct(axis).normalize();
        double cosMax = Math.cos(halfAngle);
        double cos = MathHelper.lerp(random.nextDouble(), cosMax, 1.0);
        double sin = Math.sqrt(Math.max(0.0, 1.0 - cos * cos));
        double around = random.nextDouble() * Math.PI * 2.0;
        return axis.multiply(cos).add(side.multiply(sin * Math.cos(around))).add(up.multiply(sin * Math.sin(around)));
    }

    /** The weapon's colour (a rainbow for legendary weapons, the hue offset by {@code shift}). */
    private static int accent(ImpactPayload impact, float shift) {
        if (impact.legendary()) {
            MinecraftClient client = MinecraftClient.getInstance();
            float time = client.world == null ? 0.0f : client.world.getTime() * 0.05f;
            return VisualPalette.rainbow(time + shift);
        }
        return impact.accent();
    }

    /** The colour of the sparks: hot for steel, pale for bone and crystal, the weapon's own for the rest. */
    private static int sparkColor(ImpactPayload impact) {
        return switch (impact.material()) {
            case ARMORED -> 0xFFB050;
            case BONE -> 0xF2EAD8;
            case CRYSTAL -> 0xC8F0FF;
            case ENERGY -> 0xFFF0B0;
            case BUBBLE, FOAM, FLESH -> impact.family() == WeaponVisuals.Family.BLUNT ? impact.secondary()
                    : impact.accent();
        };
    }
}
