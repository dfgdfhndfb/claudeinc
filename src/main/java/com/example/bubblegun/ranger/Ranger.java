package com.example.bubblegun.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.armor.RangerArmor;
import com.example.bubblegun.ranger.entity.RangerEntities;
import com.example.bubblegun.ranger.special.SpecialAttacks;
import com.example.bubblegun.ranger.special.VfxShowcase;

/**
 * The ranger class's common entrypoint: registers everything in order (components, sounds, effects, entities,
 * items, armour) and starts the networking and the combat. Called once from {@link BubbleGunMod#onInitialize()},
 * after the summoner materials it reuses are registered.
 */
public final class Ranger {

    private Ranger() {
    }

    /** Registers the ranger class. */
    public static void initialize() {
        RangerComponents.initialize();
        RangerSounds.initialize();
        RangerEffects.initialize();
        RangerEntities.initialize();
        RangerItems.initialize();
        RangerArmor.initialize();
        RangerNetworking.initialize();
        RangerCombat.initialize();
        SpecialAttacks.initialize();
        OceanicCataclysm.initialize();
        VfxShowcase.initialize();
        BubbleGunMod.LOGGER.info("Ranger class ready: {} weapons, {} kinds of ammunition, {} armour pieces",
                RangerItems.WEAPONS.size(), RangerItems.AMMO.size(), RangerArmor.ALL.size());
    }
}
