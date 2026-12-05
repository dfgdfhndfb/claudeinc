package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * The mod's styled particles, by family (see {@code docs/visual_style.md}): each has its own sprites, size curve,
 * fading, spin, drift and physics (client: {@code StyledParticle}). The tinted ones take a colour.
 */
public final class BubbleParticles {

    // Bubbles.
    /** A small clear bubble with a pastel rim: rises, wobbles, pops. */
    public static final SimpleParticleType TINY_BUBBLE = simple("tiny_bubble");
    /** A large soap bubble with the film's rainbow swirling on it: floats up slowly, pops. */
    public static final SimpleParticleType IRIDESCENT_BUBBLE = simple("iridescent_bubble");
    /** A bubble of energy glowing in its colour, pulsing. */
    public static final TintedParticleType GLOWING_BUBBLE = tinted("glowing_bubble");
    /** A bubble popping: its rim breaks into arcs and droplets. */
    public static final SimpleParticleType BUBBLE_POP = simple("bubble_pop");

    // Foam.
    /** A flake of foam: tumbles down, lands and settles. */
    public static final SimpleParticleType FOAM_FLAKE = simple("foam_flake");
    /** A soft puff of foam: swells and thins away. */
    public static final SimpleParticleType FOAM_PUFF = simple("foam_puff");
    /** A droplet of soapy water: falls and vanishes where it lands. */
    public static final SimpleParticleType SOAP_DROPLET = simple("soap_droplet");

    // Magic.
    /** A twinkling four-pointed star. */
    public static final TintedParticleType MAGIC_SPARK = tinted("magic_spark");
    /** A soft dot of light drifting. */
    public static final TintedParticleType ENERGY_MOTE = tinted("energy_mote");
    /** A small glowing glyph turning slowly as it rises. */
    public static final TintedParticleType RUNE = tinted("rune");
    /** A ring of light spreading out. */
    public static final TintedParticleType LIGHT_RING = tinted("light_ring");
    /** A fragment of energy spinning slowly. */
    public static final TintedParticleType ENERGY_SHARD = tinted("energy_shard");

    // Materials.
    /** A hot spark of struck metal: flies, falls, bounces, dies. */
    public static final SimpleParticleType METAL_SPARK = simple("metal_spark");
    /** A splinter of crystal: tumbles down and lands. */
    public static final TintedParticleType CRYSTAL_SHARD = tinted("crystal_shard");
    /** A speck of dust hanging in the air. */
    public static final SimpleParticleType DUST_MOTE = simple("dust_mote");
    /** A curl of smoke swelling as it rises. */
    public static final TintedParticleType SMOKE_WISP = tinted("smoke_wisp");
    /** A streak of a flying spark, turned along its flight: arcs down and dies fast. */
    public static final TintedParticleType SPARK_STREAK = tinted("spark_streak");
    /** A crescent of a blade's cut, turned along the cut: flares and fades in a few ticks. */
    public static final TintedParticleType SLASH = tinted("slash");
    /** The flash of a blow landing: a burning core throwing out rays, over a few ticks. */
    public static final TintedParticleType IMPACT_FLASH = tinted("impact_flash");

    private BubbleParticles() {
    }

    private static SimpleParticleType simple(String name) {
        return Registry.register(Registries.PARTICLE_TYPE, Identifier.of(BubbleGunMod.MOD_ID, name),
                FabricParticleTypes.simple());
    }

    private static TintedParticleType tinted(String name) {
        return Registry.register(Registries.PARTICLE_TYPE, Identifier.of(BubbleGunMod.MOD_ID, name),
                new TintedParticleType(false));
    }

    /** Forces class loading, so the types above are registered at a set point of mod initialization. */
    public static void initialize() {
        ParticleType<?> last = IMPACT_FLASH;
        BubbleGunMod.LOGGER.debug("Registered styled particles up to {}", Registries.PARTICLE_TYPE.getId(last));
    }
}
