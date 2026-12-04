package com.example.bubblegun.client.summoner;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.motion.AbyssalAnglerMotion;
import com.example.bubblegun.client.anim.motion.BubblelingMotion;
import com.example.bubblegun.client.anim.motion.CelestialSpiritMotion;
import com.example.bubblegun.client.anim.motion.CrystalGuardianMotion;
import com.example.bubblegun.client.anim.motion.FoamBubblerMotion;
import com.example.bubblegun.client.anim.motion.FoamRamMotion;
import com.example.bubblegun.client.anim.motion.GlowJellyfishMotion;
import com.example.bubblegun.client.anim.motion.RainbowPuppetMotion;
import com.example.bubblegun.client.anim.motion.SoapBeeMotion;
import com.example.bubblegun.client.anim.motion.StormBubbleMotion;
import com.example.bubblegun.client.model.RigModels;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summoner.SummonerEntities;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.entity.EntityType;
import net.minecraft.util.Identifier;

/**
 * Client registration of the summoner expansion: model layers and renderers of the creatures and their shots.
 */
@Environment(EnvType.CLIENT)
public final class SummonerRenderers {

    /** Minion shots are drawn this big. */
    private static final float SHOT_SCALE = 0.6f;

    private SummonerRenderers() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        creature(SummonerEntities.BUBBLELING, "bubbleling", BubblelingMotion.SPEC, BubblelingMotion::pose,
                true, 1.0f, 0.25f);
        creature(SummonerEntities.FOAM_RAM, "foam_ram", FoamRamMotion.SPEC, FoamRamMotion::pose,
                false, 1.0f, 0.4f);
        creature(SummonerEntities.GLOW_JELLYFISH, "glow_jellyfish", GlowJellyfishMotion.SPEC,
                GlowJellyfishMotion::pose, true, 0.9f, 0.25f);
        creature(SummonerEntities.SOAP_BEE, "soap_bee", SoapBeeMotion.SPEC, SoapBeeMotion::pose,
                false, 1.0f, 0.15f);
        creature(SummonerEntities.CRYSTAL_GUARDIAN, "crystal_guardian", CrystalGuardianMotion.SPEC,
                CrystalGuardianMotion::pose, true, 1.0f, 0.5f);
        creature(SummonerEntities.FOAM_BUBBLER, "foam_bubbler", FoamBubblerMotion.SPEC, FoamBubblerMotion::pose,
                true, 1.0f, 0.45f);
        creature(SummonerEntities.RAINBOW_PUPPET, "rainbow_puppet", RainbowPuppetMotion.SPEC,
                RainbowPuppetMotion::pose, false, 1.0f, 0.25f);
        creature(SummonerEntities.STORM_BUBBLE, "storm_bubble", StormBubbleMotion.SPEC, StormBubbleMotion::pose,
                true, 1.0f, 0.4f);
        creature(SummonerEntities.ABYSSAL_ANGLER, "abyssal_angler", AbyssalAnglerMotion.SPEC,
                AbyssalAnglerMotion::pose, true, 1.0f, 0.35f);
        creature(SummonerEntities.CELESTIAL_SPIRIT, "celestial_spirit", CelestialSpiritMotion.SPEC,
                CelestialSpiritMotion::pose, true, 1.1f, 0.4f);
        EntityRendererRegistry.register(SummonerEntities.MINION_PROJECTILE,
                context -> new FlyingItemEntityRenderer<>(context, SHOT_SCALE, true));
    }

    /**
     * Registers a creature's model layer and renderer; its texture is {@code textures/entity/<id>.png} and its
     * glowing layer, if any, {@code textures/entity/<id>_glow.png}.
     */
    private static <T extends CombatMinionEntity> void creature(EntityType<T> type, String id, RigSpec spec,
                                                               CreatureModel.Motion motion, boolean glows,
                                                               float scale, float shadow) {
        EntityModelLayer layer = new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, id), "main");
        EntityModelLayerRegistry.registerModelLayer(layer, () -> RigModels.texturedModelData(spec));
        Identifier texture = Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/" + id + ".png");
        Identifier glow = glows
                ? Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/" + id + "_glow.png") : null;
        EntityRendererRegistry.register(type, context -> new CreatureRenderer<>(context,
                new CreatureModel<>(context.getPart(layer), spec, motion), texture, glow, scale, shadow));
    }
}
