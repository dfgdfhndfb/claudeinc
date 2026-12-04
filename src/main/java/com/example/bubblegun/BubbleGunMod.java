package com.example.bubblegun;

import com.example.bubblegun.accessory.ModAccessories;
import com.example.bubblegun.blower.BlowerConfig;
import com.example.bubblegun.armor.ModArmor;
import com.example.bubblegun.item.ShotScheduler;
import com.example.bubblegun.mop.MopCombat;
import com.example.bubblegun.mop.MopConfig;
import com.example.bubblegun.mop.MopNetworking;
import com.example.bubblegun.network.SoakedSync;
import com.example.bubblegun.summoner.SummonerAccessories;
import com.example.bubblegun.summoner.SummonerEffects;
import com.example.bubblegun.summoner.SummonerEntities;
import com.example.bubblegun.summoner.SummonerItems;
import com.example.bubblegun.summoner.SummonerMaterials;
import com.example.bubblegun.summoner.SummonerSounds;
import com.example.bubblegun.summoner.wild.WildCreatures;
import net.fabricmc.api.ModInitializer;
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
        ModAttributes.initialize();
        ModSounds.initialize();
        ModComponents.initialize();
        ModEffects.initialize();
        ModParticles.initialize();
        ModBlocks.initialize();
        ModEntities.initialize();
        ModItems.initialize();
        ModArmor.initialize();
        ModAccessories.initialize();
        SummonerMaterials.initialize();
        SummonerSounds.initialize();
        SummonerEffects.initialize();
        SummonerEntities.initialize();
        SummonerItems.initialize();
        WildCreatures.initialize();
        SummonerAccessories.initialize();
        ModItemGroup.initialize();
        ShotScheduler.initialize();
        SoakedSync.initialize();
        MopNetworking.initialize();
        MopCombat.initialize();
        LOGGER.info("Bubble Gun initialized");
    }
}
