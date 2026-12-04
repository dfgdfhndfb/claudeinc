package com.example.bubblegun.summoner;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Identifier;

/** Status effects of the summoner expansion. */
public final class SummonerEffects {

    /** Shocked by an electric bubble: a small zap of damage every second. */
    public static final RegistryEntry<StatusEffect> SHOCKED = Registry.registerReference(Registries.STATUS_EFFECT,
            Identifier.of(BubbleGunMod.MOD_ID, "shocked"), new ShockedStatusEffect());

    private SummonerEffects() {
    }

    /** Registers the effects (via class loading). */
    public static void initialize() {
        BubbleGunMod.LOGGER.debug("Registered summoner status effects");
    }
}
