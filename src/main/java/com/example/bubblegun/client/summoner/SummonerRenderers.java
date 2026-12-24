package com.example.bubblegun.client.summoner;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.motion.AmberHopperMotion;
import com.example.bubblegun.client.anim.motion.AstralGuardianMotion;
import com.example.bubblegun.client.anim.motion.BubbleCrabMotion;
import com.example.bubblegun.client.anim.motion.BubbleKrakenMotion;
import com.example.bubblegun.client.anim.motion.BubbleMimicMotion;
import com.example.bubblegun.client.anim.motion.BubblelingMotion;
import com.example.bubblegun.client.anim.motion.CrystalGuardianMotion;
import com.example.bubblegun.client.anim.motion.FoamGolemMotion;
import com.example.bubblegun.client.anim.motion.FoamRamMotion;
import com.example.bubblegun.client.anim.motion.FoamSlimeBomberMotion;
import com.example.bubblegun.client.anim.motion.GlowJellyfishMotion;
import com.example.bubblegun.client.anim.motion.PearlTurtleMotion;
import com.example.bubblegun.client.anim.motion.SoapBeeMotion;
import com.example.bubblegun.client.anim.motion.SoapDancerMotion;
import com.example.bubblegun.client.anim.motion.SoapMothMotion;
import com.example.bubblegun.client.anim.motion.StormJellyfishMotion;
import com.example.bubblegun.client.anim.motion.TidefishMotion;
import com.example.bubblegun.client.model.RigModels;
import com.example.bubblegun.summon.AnimatedCreature;
import com.example.bubblegun.summoner.SummonerEntities;
import com.example.bubblegun.summoner.wild.WildCreatures;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;

/**
 * Client registration of the summoner expansion: model layers and renderers of the minions, the wild bubble
 * creatures and the minions' shots.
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
        creature(SummonerEntities.FOAM_SLIME_BOMBER, "foam_slime_bomber", FoamSlimeBomberMotion.SPEC,
                FoamSlimeBomberMotion::pose, false, 1.0f, 0.55f);
        creature(SummonerEntities.SOAP_DANCER, "soap_dancer", SoapDancerMotion.SPEC, SoapDancerMotion::pose,
                true, 0.7f, 0.25f);
        creature(SummonerEntities.STORM_JELLYFISH, "storm_jellyfish", StormJellyfishMotion.SPEC,
                StormJellyfishMotion::pose, true, 1.0f, 0.35f);
        creature(SummonerEntities.BUBBLE_KRAKEN, "bubble_kraken", BubbleKrakenMotion.SPEC, BubbleKrakenMotion::pose,
                true, 0.9f, 0.35f);
        creature(SummonerEntities.ASTRAL_GUARDIAN, "astral_guardian", AstralGuardianMotion.SPEC,
                AstralGuardianMotion::pose, true, 1.0f, 0.35f);
        creature(WildCreatures.BUBBLE_CRAB, "bubble_crab", BubbleCrabMotion.SPEC, BubbleCrabMotion::pose,
                false, 1.0f, 0.4f);
        creature(WildCreatures.FOAM_GOLEM, "foam_golem", FoamGolemMotion.SPEC, FoamGolemMotion::pose,
                true, 1.05f, 0.7f);
        creature(WildCreatures.AMBER_HOPPER, "amber_hopper", AmberHopperMotion.SPEC, AmberHopperMotion::pose,
                true, 1.0f, 0.35f);
        creature(WildCreatures.SOAP_MOTH, "soap_moth", SoapMothMotion.SPEC, SoapMothMotion::pose,
                true, 1.0f, 0.2f);
        creature(WildCreatures.PEARL_TURTLE, "pearl_turtle", PearlTurtleMotion.SPEC, PearlTurtleMotion::pose,
                true, 1.0f, 0.5f);
        creature(WildCreatures.BUBBLE_MIMIC, "bubble_mimic", BubbleMimicMotion.SPEC, BubbleMimicMotion::pose,
                true, 1.4f, 0.7f);
        // Diagnostic fallback: use the already-proven vanilla ModelPart renderer.
        // This isolates entity registration/visibility from the new GeoMesh renderer.
        creature(WildCreatures.TIDEFISH, "bubbleling", TidefishMotion.SPEC, TidefishMotion::pose,
                false, 1.0f, 0.25f);
        EntityRendererRegistry.register(SummonerEntities.MINION_PROJECTILE,
                context -> new FlyingItemEntityRenderer<>(context, SHOT_SCALE, true));
    }

    /**
     * Registers a creature's model layer and renderer; its texture is {@code textures/entity/<id>.png} and its
     * glowing layer, if any, {@code textures/entity/<id>_glow.png}.
     */
    private static <T extends MobEntity & AnimatedCreature> void creature(EntityType<T> type, String id, RigSpec spec,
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
