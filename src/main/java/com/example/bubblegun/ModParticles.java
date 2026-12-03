package com.example.bubblegun;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * Registry of the particle types added by the mod.
 */
public final class ModParticles {

    private static final String SOAP_BUBBLE_ID = "soap_bubble";
    private static final String BIG_SOAP_BUBBLE_ID = "big_soap_bubble";
    private static final String SOAP_GEYSER_ID = "soap_geyser";
    private static final String SETTLING_SOAP_BUBBLE_ID = "settling_soap_bubble";
    private static final String SOAP_FOG_ID = "soap_fog";
    private static final String SOAP_FOG_EMITTER_ID = "soap_fog_emitter";

    /**
     * A drifting soap bubble. Unlike the vanilla bubble particle it also lives in the air,
     * because the vanilla one removes itself as soon as it leaves the water.
     */
    public static final SimpleParticleType SOAP_BUBBLE = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_BUBBLE_ID),
            FabricParticleTypes.simple());

    /** The same soap bubble, two to four times bigger: the big ones in the grenade geyser. */
    public static final SimpleParticleType BIG_SOAP_BUBBLE = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, BIG_SOAP_BUBBLE_ID),
            FabricParticleTypes.simple());

    /** A soap bubble that sinks slowly, lands on whatever is below and rests there a few seconds before popping. */
    public static final SimpleParticleType SETTLING_SOAP_BUBBLE = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SETTLING_SOAP_BUBBLE_ID),
            FabricParticleTypes.simple());

    /** A big soft pastel puff of soap fog that drifts, fades in and fades out. */
    public static final SimpleParticleType SOAP_FOG = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_FOG_ID),
            FabricParticleTypes.simple(true));

    /** An invisible emitter that keeps the grenade's soap zone filled with fog while the zone lasts. */
    public static final SimpleParticleType SOAP_FOG_EMITTER = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_FOG_EMITTER_ID),
            FabricParticleTypes.simple(true));

    /**
     * An invisible emitter: for two seconds it shoots a column of soap bubbles of all sizes straight up
     * on the client. One emitter is sent instead of hundreds of separate particles. Always shown, even far away.
     */
    public static final SimpleParticleType SOAP_GEYSER = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_GEYSER_ID),
            FabricParticleTypes.simple(true));

    private ModParticles() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered particle types {}, {}, {}, {}, {}, {}", SOAP_BUBBLE_ID, BIG_SOAP_BUBBLE_ID,
                SETTLING_SOAP_BUBBLE_ID, SOAP_FOG_ID, SOAP_FOG_EMITTER_ID, SOAP_GEYSER_ID);
    }
}
