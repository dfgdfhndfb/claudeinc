package com.example.bubblegun.client.visual;

import com.example.bubblegun.client.visual.ParticleStyle.Animation;
import com.example.bubblegun.client.visual.ParticleStyle.Ending;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.TintedParticleType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.particle.SimpleParticleType;

/**
 * The look and physics of every styled particle (see {@code docs/visual_style.md}), and their registration on the
 * client. Each family behaves its own way: bubbles rise, wobble and pop; foam tumbles, lands and settles; magic
 * glows, twinkles and turns; materials fall hard, bounce and die fast.
 */
@Environment(EnvType.CLIENT)
public final class BubbleParticleStyles {

    public static final ParticleStyle TINY_BUBBLE = ParticleStyle.builder(14, 26, 0.05f, 0.09f, 0.8f)
            .fades(0.1f, 0.2f).moves(-0.04f, 0.92f).jitters(0.003f).leaves(Ending.POP).build();
    public static final ParticleStyle IRIDESCENT_BUBBLE = ParticleStyle.builder(30, 55, 0.14f, 0.26f, 0.9f)
            .grows(0.55f, 1.0f).fades(0.08f, 0.15f).moves(-0.015f, 0.94f).jitters(0.004f)
            .animates(Animation.CYCLE).leaves(Ending.POP).build();
    public static final ParticleStyle GLOWING_BUBBLE = ParticleStyle.builder(18, 32, 0.1f, 0.16f, 0.9f)
            .grows(0.7f, 1.0f).fades(0.15f, 0.25f).moves(-0.02f, 0.9f).jitters(0.003f).glows().twinkles(0.25f)
            .leaves(Ending.POP).build();
    public static final ParticleStyle BUBBLE_POP = ParticleStyle.builder(6, 6, 0.18f, 0.24f, 0.9f)
            .fades(0.0f, 0.0f).moves(0.0f, 0.0f).animates(Animation.OVER_LIFE).build();

    public static final ParticleStyle FOAM_FLAKE = ParticleStyle.builder(30, 60, 0.05f, 0.1f, 0.95f)
            .fades(0.05f, 0.3f).moves(0.03f, 0.93f).spins(0.15f).jitters(0.002f).collides().build();
    public static final ParticleStyle FOAM_PUFF = ParticleStyle.builder(24, 40, 0.25f, 0.4f, 0.7f)
            .grows(0.5f, 1.3f).fades(0.2f, 0.5f).moves(-0.005f, 0.86f).spins(0.03f).build();
    public static final ParticleStyle SOAP_DROPLET = ParticleStyle.builder(18, 30, 0.05f, 0.08f, 0.9f)
            .fades(0.0f, 0.2f).moves(1.0f, 0.98f).collides().leaves(Ending.LANDS).build();

    public static final ParticleStyle MAGIC_SPARK = ParticleStyle.builder(8, 16, 0.08f, 0.14f, 1.0f)
            .grows(1.0f, 0.2f).fades(0.0f, 0.3f).moves(0.0f, 0.85f).spins(0.2f).jitters(0.002f).glows()
            .twinkles(0.4f).build();
    public static final ParticleStyle ENERGY_MOTE = ParticleStyle.builder(20, 40, 0.05f, 0.1f, 0.9f)
            .fades(0.3f, 0.4f).moves(-0.003f, 0.9f).jitters(0.004f).glows().build();
    public static final ParticleStyle RUNE = ParticleStyle.builder(26, 40, 0.16f, 0.22f, 0.95f)
            .grows(0.7f, 1.0f).fades(0.25f, 0.4f).moves(-0.01f, 0.9f).spins(0.03f).glows().build();
    public static final ParticleStyle LIGHT_RING = ParticleStyle.builder(10, 14, 0.15f, 0.15f, 0.9f)
            .grows(0.4f, 3.0f).fades(0.0f, 0.7f).moves(0.0f, 0.0f).glows().build();
    public static final ParticleStyle ENERGY_SHARD = ParticleStyle.builder(20, 32, 0.07f, 0.11f, 0.95f)
            .fades(0.1f, 0.4f).moves(0.01f, 0.9f).spins(0.12f).jitters(0.003f).glows().build();

    public static final ParticleStyle METAL_SPARK = ParticleStyle.builder(6, 12, 0.03f, 0.05f, 1.0f)
            .grows(1.0f, 0.3f).fades(0.0f, 0.3f).moves(0.6f, 0.96f).collides().glows().build();
    public static final ParticleStyle CRYSTAL_SHARD = ParticleStyle.builder(20, 35, 0.06f, 0.1f, 0.95f)
            .fades(0.0f, 0.3f).moves(0.8f, 0.97f).spins(0.3f).collides().build();
    public static final ParticleStyle DUST_MOTE = ParticleStyle.builder(30, 60, 0.03f, 0.06f, 0.7f)
            .fades(0.2f, 0.4f).moves(0.003f, 0.95f).jitters(0.002f).build();
    public static final ParticleStyle SMOKE_WISP = ParticleStyle.builder(30, 50, 0.18f, 0.28f, 0.5f)
            .grows(0.7f, 1.6f).fades(0.2f, 0.5f).moves(-0.01f, 0.92f).spins(0.02f).build();

    public static final ParticleStyle SPARK_STREAK = ParticleStyle.builder(5, 10, 0.12f, 0.2f, 1.0f)
            .grows(1.0f, 0.5f).fades(0.0f, 0.4f).moves(0.45f, 0.9f).collides().glows().aligns().build();
    public static final ParticleStyle SLASH = ParticleStyle.builder(6, 8, 0.55f, 0.7f, 0.95f)
            .grows(0.8f, 1.25f).fades(0.0f, 0.6f).moves(0.0f, 0.6f).glows().aligns().build();
    public static final ParticleStyle IMPACT_FLASH = ParticleStyle.builder(5, 6, 0.4f, 0.5f, 1.0f)
            .grows(0.6f, 1.3f).fades(0.0f, 0.5f).moves(0.0f, 0.0f).glows().animates(Animation.OVER_LIFE)
            .build();

    private BubbleParticleStyles() {
    }

    /** Registers the factory of every styled particle. Call once from the client entrypoint. */
    public static void register() {
        simple(BubbleParticles.TINY_BUBBLE, TINY_BUBBLE);
        simple(BubbleParticles.IRIDESCENT_BUBBLE, IRIDESCENT_BUBBLE);
        tinted(BubbleParticles.GLOWING_BUBBLE, GLOWING_BUBBLE);
        simple(BubbleParticles.BUBBLE_POP, BUBBLE_POP);
        simple(BubbleParticles.FOAM_FLAKE, FOAM_FLAKE);
        simple(BubbleParticles.FOAM_PUFF, FOAM_PUFF);
        simple(BubbleParticles.SOAP_DROPLET, SOAP_DROPLET);
        tinted(BubbleParticles.MAGIC_SPARK, MAGIC_SPARK);
        tinted(BubbleParticles.ENERGY_MOTE, ENERGY_MOTE);
        tinted(BubbleParticles.RUNE, RUNE);
        tinted(BubbleParticles.LIGHT_RING, LIGHT_RING);
        tinted(BubbleParticles.ENERGY_SHARD, ENERGY_SHARD);
        simple(BubbleParticles.METAL_SPARK, METAL_SPARK);
        tinted(BubbleParticles.CRYSTAL_SHARD, CRYSTAL_SHARD);
        simple(BubbleParticles.DUST_MOTE, DUST_MOTE);
        tinted(BubbleParticles.SMOKE_WISP, SMOKE_WISP);
        tinted(BubbleParticles.SPARK_STREAK, SPARK_STREAK);
        tinted(BubbleParticles.SLASH, SLASH);
        tinted(BubbleParticles.IMPACT_FLASH, IMPACT_FLASH);
    }

    private static void simple(SimpleParticleType type, ParticleStyle style) {
        ParticleFactoryRegistry.getInstance().register(type, sprites -> new StyledParticle.Factory(sprites, style));
    }

    private static void tinted(TintedParticleType type, ParticleStyle style) {
        ParticleFactoryRegistry.getInstance().register(type,
                sprites -> new StyledParticle.TintedFactory(sprites, style));
    }
}
