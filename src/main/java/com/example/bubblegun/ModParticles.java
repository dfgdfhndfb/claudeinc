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

    /**
     * A drifting soap bubble. Unlike the vanilla bubble particle it also lives in the air,
     * because the vanilla one removes itself as soon as it leaves the water.
     */
    public static final SimpleParticleType SOAP_BUBBLE = Registry.register(
            Registries.PARTICLE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, SOAP_BUBBLE_ID),
            FabricParticleTypes.simple());

    private ModParticles() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered particle type {}", SOAP_BUBBLE_ID);
    }
}
