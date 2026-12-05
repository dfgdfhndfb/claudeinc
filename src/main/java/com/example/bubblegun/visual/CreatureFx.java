package com.example.bubblegun.visual;

import com.example.bubblegun.ModSounds;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;

/**
 * Server-side effects of the mod's creatures, each in its own material and colours ({@link CreatureVisuals}):
 * appearing, flinching, starting to die, and the final burst when the body goes (bubbles pop, foam melts,
 * jellyfish fade into light, crystal shatters, winged things scatter, spirits disperse; an elite also leaves a
 * golden reward fountain). Purely visual; the creatures' own sounds and animations stay as they are.
 */
public final class CreatureFx {

    /**
     * Death time (ticks) at which a dead creature's body goes in its final burst: the game removes it at 20, so
     * the last tick it is still there.
     */
    public static final int FINAL_DEATH_TICK = 19;
    /** Wider than this, a creature pops with a bigger sound. */
    private static final float BIG_WIDTH = 0.9f;
    private static final int ASTRAL_RAINBOW = 12;
    private static final int REWARD_SPARKS = 20;
    private static final double REWARD_HEIGHT = 2.5;

    private CreatureFx() {
    }

    /**
     * A creature appears (summoned, or spawned in the wild).
     *
     * @param wild whether it spawned in the wild (it then gets a soft shimmer sound; summons have their own)
     */
    public static void spawn(ServerWorld world, LivingEntity entity, boolean wild) {
        CreatureVisuals.Look look = CreatureVisuals.own(entity);
        Vec3d feet = entity.getPos().add(0.0, 0.1, 0.0);
        Vec3d center = center(entity);
        double width = Math.max(0.3, entity.getWidth());
        VisualFx.ring(world, feet, width * 0.6 + 0.2, material(look), 8, 0.05);
        VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(look.primary()), 5, width * 0.4, 0.03);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.primary(), look.elite() ? 2.6f : 1.6f), 1,
                0.0, 0.0);
        if (wild) {
            world.playSound(null, center.x, center.y, center.z, ModSounds.BUBBLE_SHIMMER, entity.getSoundCategory(),
                    0.4f, 1.1f + world.getRandom().nextFloat() * 0.2f);
        }
    }

    /** A creature flinches from a blow: a little of what it is made of flies off. */
    public static void hurt(ServerWorld world, LivingEntity entity) {
        CreatureVisuals.Look look = CreatureVisuals.own(entity);
        VisualFx.burst(world, center(entity), material(look), 3, Math.max(0.15, entity.getWidth() * 0.3), 0.08);
    }

    /** A creature is struck down; its body now plays its death animation. */
    public static void deathStart(ServerWorld world, LivingEntity entity) {
        CreatureVisuals.Look look = CreatureVisuals.own(entity);
        Vec3d center = center(entity);
        VisualFx.burst(world, center, material(look), 6, Math.max(0.2, entity.getWidth() * 0.35), 0.1);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.secondary(), 1.2f), 1, 0.0, 0.0);
    }

    /** The body of a dead creature goes, or a minion is dismissed: the creature's own final burst. */
    public static void vanish(ServerWorld world, LivingEntity entity) {
        CreatureVisuals.Look look = CreatureVisuals.own(entity);
        Vec3d feet = entity.getPos();
        Vec3d center = center(entity);
        double width = Math.max(0.3, entity.getWidth());
        double spread = width * 0.4;
        switch (look.style()) {
            case BUBBLE -> {
                VisualFx.burst(world, center, BubbleParticles.IRIDESCENT_BUBBLE, 8, spread, 0.04);
                VisualFx.burst(world, center, BubbleParticles.BUBBLE_POP, 5, spread, 0.0);
                VisualFx.burst(world, center, BubbleParticles.TINY_BUBBLE, 14, spread, 0.1);
                VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(look.primary()), 4, spread, 0.05);
            }
            case FOAM -> {
                VisualFx.burst(world, center, BubbleParticles.FOAM_PUFF, 6, spread, 0.03);
                VisualFx.burst(world, center, BubbleParticles.FOAM_FLAKE, 16, spread, 0.15);
                VisualFx.burst(world, center, BubbleParticles.SOAP_DROPLET, 10, spread, 0.2);
                VisualFx.ring(world, feet.add(0.0, 0.1, 0.0), width * 0.5, BubbleParticles.FOAM_PUFF, 8, 0.06);
            }
            case JELLY -> {
                VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(look.primary()), 10, spread, 0.02);
                VisualFx.spiral(world, feet, width * 0.5, entity.getHeight() * 1.4,
                        BubbleParticles.ENERGY_MOTE.of(look.primary()), 12);
                VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.primary(), 2.2f), 1, 0.0, 0.0);
                VisualFx.burst(world, center, BubbleParticles.TINY_BUBBLE, 8, spread, 0.05);
            }
            case CRYSTAL -> {
                VisualFx.burst(world, center, BubbleParticles.CRYSTAL_SHARD.of(look.primary()), 16, spread, 0.25);
                VisualFx.burst(world, center, BubbleParticles.CRYSTAL_SHARD.of(look.secondary()), 6, spread, 0.2);
                VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(VisualPalette.FOAM_WHITE), 6, spread,
                        0.1);
                VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.secondary(), 1.8f), 1, 0.0, 0.0);
            }
            case FLUTTER -> {
                VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(look.primary()), 10, spread, 0.15);
                VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(look.secondary()), 6, spread, 0.12);
                VisualFx.burst(world, center, BubbleParticles.TINY_BUBBLE, 8, spread, 0.06);
                VisualFx.burst(world, center, BubbleParticles.FOAM_FLAKE, 4, spread, 0.08);
            }
            case ASTRAL -> {
                VisualFx.burst(world, center, BubbleParticles.ENERGY_SHARD.of(look.primary()), 10, spread, 0.15);
                int points = VisualConfig.get().count(ASTRAL_RAINBOW);
                for (int i = 0; i < points; i++) {
                    double angle = Math.PI * 2.0 * i / points;
                    Vec3d out = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
                    VisualFx.launch(world, center.add(out.multiply(width * 0.4)),
                            BubbleParticles.MAGIC_SPARK.of(VisualPalette.rainbow(i / (float) points)),
                            out.multiply(0.15).add(0.0, 0.04, 0.0));
                }
                VisualFx.spiral(world, feet, width * 0.6, entity.getHeight() * 1.5,
                        BubbleParticles.ENERGY_MOTE.of(look.secondary()), 14);
                VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.primary(), 2.6f), 1, 0.0, 0.0);
            }
        }
        if (look.elite()) {
            elite(world, entity, look, feet, center, width);
        }
        SoundEvent pop = look.elite() ? ModSounds.BUBBLE_POP_GIANT
                : entity.getWidth() > BIG_WIDTH ? ModSounds.BUBBLE_POP_MEDIUM : ModSounds.BUBBLE_POP_SMALL;
        world.playSound(null, center.x, center.y, center.z, pop, SoundCategory.NEUTRAL, 0.7f,
                0.9f + world.getRandom().nextFloat() * 0.2f);
    }

    /** An elite's extra: two rings, a dark mist, and a golden fountain over its reward. */
    private static void elite(ServerWorld world, LivingEntity entity, CreatureVisuals.Look look, Vec3d feet,
                              Vec3d center, double width) {
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.primary(), 3.4f), 1, 0.0, 0.0);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(look.secondary(), 2.2f), 1, 0.0, 0.0);
        VisualFx.burst(world, center, BubbleParticles.IRIDESCENT_BUBBLE, 14, width * 0.5, 0.06);
        VisualFx.burst(world, center, BubbleParticles.SMOKE_WISP.of(look.primary()), 8, width * 0.4, 0.03);
        VisualFx.spiral(world, feet, width * 0.5, REWARD_HEIGHT,
                BubbleParticles.MAGIC_SPARK.of(VisualPalette.DIVINE_GOLD), REWARD_SPARKS);
        VisualFx.burst(world, feet.add(0.0, 0.3, 0.0), BubbleParticles.LIGHT_RING.of(VisualPalette.DIVINE_GOLD,
                2.0f), 1, 0.0, 0.0);
        world.playSound(null, center.x, center.y, center.z, ModSounds.FX_KILL, entity.getSoundCategory(), 1.0f,
                0.8f);
    }

    /** The particle a creature of {@code look} sheds: a piece of what it is made of. */
    public static ParticleEffect material(CreatureVisuals.Look look) {
        return switch (look.style()) {
            case BUBBLE -> BubbleParticles.TINY_BUBBLE;
            case FOAM -> BubbleParticles.FOAM_FLAKE;
            case JELLY -> BubbleParticles.GLOWING_BUBBLE.of(look.primary());
            case CRYSTAL -> BubbleParticles.CRYSTAL_SHARD.of(look.primary());
            case FLUTTER -> BubbleParticles.MAGIC_SPARK.of(look.primary());
            case ASTRAL -> BubbleParticles.ENERGY_SHARD.of(look.primary());
        };
    }

    private static Vec3d center(LivingEntity entity) {
        return entity.getPos().add(0.0, entity.getHeight() * 0.5, 0.0);
    }
}
