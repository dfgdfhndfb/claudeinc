package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/** Status effects of the summoner's whips. */
public final class WhipEffects {

    /** The Serpent Lash's soap venom: burning foam eating at the creature every second. */
    public static final RegistryEntry<StatusEffect> SOAP_VENOM = Registry.registerReference(Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, "soap_venom"), new SoapVenomStatusEffect());

    private WhipEffects() {
    }

    /** Registers the effects (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered whip status effects");
    }
}
