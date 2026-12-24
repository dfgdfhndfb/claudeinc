package com.example.bubblegun;

import com.example.bubblegun.accessory.ModAccessories;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.block.SoapyBlocks;
import com.example.bubblegun.blower.BlowerConfig;
import com.example.bubblegun.fluid.ModFluids;
import com.example.bubblegun.item.ShotScheduler;
import com.example.bubblegun.mop.MopCombat;
import com.example.bubblegun.mop.MopConfig;
import com.example.bubblegun.mop.MopNetworking;
import com.example.bubblegun.network.SoakedSync;
import com.example.bubblegun.ranger.Ranger;
import com.example.bubblegun.ranger.special.VfxShowcase;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.summoner.SummonerEffects;
import com.example.bubblegun.summoner.SummonerEntities;
import com.example.bubblegun.summoner.SummonerItems;
import com.example.bubblegun.summoner.SummonerMaterials;
import com.example.bubblegun.summoner.SummonerSounds;
import com.example.bubblegun.summoner.whip.SummonerWhips;
import com.example.bubblegun.summoner.wild.WildCreatures;
import com.example.bubblegun.ultimate.UltimateCommands;
import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.CombatFx;
import com.example.bubblegun.visual.EquipmentFx;
import com.example.bubblegun.visual.PickupFx;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.VisualShowcase;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorConfig;
import com.example.bubblegun.warrior.WarriorEffects;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.DualFormMastery;
import com.example.bubblegun.warrior.TideboundArcItem;
import com.example.bubblegun.warrior.WarriorNetworking;
import com.example.bubblegun.warrior.tide.TideWeapons;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common (client and server) entrypoint of the Bubble Gun mod.
 */
public final class BubbleGunMod implements ModInitializer {

    public static final String MOD_ID = "bubblegun";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        BlowerConfig.load();
        MopConfig.load();
        WarriorConfig.load();
        VisualConfig.load();
        ModAttributes.initialize();
        ModSounds.initialize();
        ModComponents.initialize();
        ModEffects.initialize();
        ModParticles.initialize();
        BubbleParticles.initialize();
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            VisualShowcase.register(dispatcher);
            VfxShowcase.register(dispatcher);
            UltimateCommands.register(dispatcher);
        });
        ModBlocks.initialize();
        ModEntities.initialize();
        ModItems.initialize();
        SoapyBlocks.initialize();
        ModFluids.initialize();
        ModArmor.initialize();
        ModAccessories.initialize();
        SummonerMaterials.initialize();
        SummonerSounds.initialize();
        SummonerEffects.initialize();
        SummonerEntities.initialize();
        SummonerItems.initialize();
        WildCreatures.initialize();
        SummonerAccessories.initialize();
        WarriorMastery.initialize();
        DualFormMastery.initialize();
        WarriorEffects.initialize();
        WarriorWeapons.initialize();
        TideboundArcItem.initialize();
        SummonerWhips.initialize();
        Ranger.initialize();
        ModItemGroup.initialize();
        ShotScheduler.initialize();
        SoakedSync.initialize();
        MopNetworking.initialize();
        MopCombat.initialize();
        WarriorNetworking.initialize();
        WarriorCombat.initialize();
        TideWeapons.initialize();
        CombatFx.initialize();
        EquipmentFx.initialize();
        PickupFx.initialize();
        Ultimates.initialize();
        LOGGER.info("Bubble Gun initialized");
    }
}
