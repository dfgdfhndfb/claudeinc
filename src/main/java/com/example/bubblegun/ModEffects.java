package com.example.bubblegun;

import com.example.bubblegun.effect.SoakedStatusEffect;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/**
 * Registry of the status effects added by the mod.
 */
public final class ModEffects {

    private static final String SOAKED_ID = "soaked";

    /** How long the soap solution stays on a creature: five seconds. */
    public static final int SOAK_DURATION_TICKS = 100;

    /** Soap solution: slows the creature down and makes it choke as if it were under water. */
    public static final RegistryEntry<StatusEffect> SOAKED = Registry.registerReference(
            Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, SOAKED_ID),
            new SoakedStatusEffect());

    private ModEffects() {
    }

    /**
     * Forces class loading so that the static fields above are registered
     * at a well-defined point of mod initialization.
     */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered status effect {}", SOAKED_ID);
    }
}
