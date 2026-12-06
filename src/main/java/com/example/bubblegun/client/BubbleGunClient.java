package com.example.bubblegun.client;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.armor.WarriorArmorTier;
import com.example.bubblegun.client.accessory.AccessoryBagClient;
import com.example.bubblegun.client.armor.ArmorDecorFeatureRenderer;
import com.example.bubblegun.client.armor.ArmorDecorModel;
import com.example.bubblegun.client.armor.ArmorInlayFeatureRenderer;
import com.example.bubblegun.client.armor.ArmorInlayModel;
import com.example.bubblegun.client.armor.BubbleHatFeatureRenderer;
import com.example.bubblegun.client.armor.BubbleHatModel;
import com.example.bubblegun.client.armor.BubbleHatWobble;
import com.example.bubblegun.client.blower.BlownBubbleEntityRenderer;
import com.example.bubblegun.client.blower.HeldBubbleRenderer;
import com.example.bubblegun.client.mop.MopBackFeatureRenderer;
import com.example.bubblegun.client.mop.MopClient;
import com.example.bubblegun.client.slash.WaveRenderer;
import com.example.bubblegun.client.slash.WeaponSlashes;
import com.example.bubblegun.client.summon.MinionRenderers;
import com.example.bubblegun.client.summoner.SummonerRenderers;
import com.example.bubblegun.client.summoner.whip.WhipClient;
import com.example.bubblegun.client.ui.Notices;
import com.example.bubblegun.client.visual.AmbientFx;
import com.example.bubblegun.client.visual.ArmorFx;
import com.example.bubblegun.client.visual.BubbleParticleStyles;
import com.example.bubblegun.client.visual.CritMarkerHud;
import com.example.bubblegun.client.visual.DropFx;
import com.example.bubblegun.client.visual.EquipFx;
import com.example.bubblegun.client.visual.ImpactRenderer;
import com.example.bubblegun.client.warrior.WarriorClient;
import com.example.bubblegun.client.warrior.WeaponWhooshes;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.entity.LivingEntity;

/**
 * Client-only entrypoint: registers the renderers of the bubbles and the grenade, the see-through
 * soap puddle, the soap bubble particle, the screen overlay shown while the player is covered with soap solution,
 * the animations of the 3D gun model (tank level, ring, sloshing soap, sway and recoil),
 * and the soap film drawn over soaped creatures.
 */
@Environment(EnvType.CLIENT)
public final class BubbleGunClient implements ClientModInitializer {

    /** The big bubble uses the same sprite as the small one, only drawn this many times larger. */
    private static final float BIG_BUBBLE_RENDER_SCALE = 2.5f;
    /** Soap blobs are drawn a bit smaller than a block item. */
    private static final float SOAP_BLOB_RENDER_SCALE = 0.6f;

    @Override
    public void onInitializeClient() {
        // Bubbles and blobs are drawn as their item sprite (bubble_shot, soap_blob), like a snowball.
        EntityRendererRegistry.register(ModEntities.BUBBLE_PROJECTILE, FlyingItemEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.BIG_BUBBLE,
                context -> new FlyingItemEntityRenderer<>(context, BIG_BUBBLE_RENDER_SCALE, false));
        EntityRendererRegistry.register(ModEntities.SOAP_GRENADE, SoapGrenadeEntityRenderer::new);
        // The soap zone is invisible: the geyser particles show it.
        EntityRendererRegistry.register(ModEntities.SOAP_ZONE, EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.SOAP_BLOB,
                context -> new FlyingItemEntityRenderer<>(context, SOAP_BLOB_RENDER_SCALE, false));
        // The puddle texture is half transparent, so it needs the translucent layer.
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.SOAP_PUDDLE, RenderLayer.getTranslucent());
        BubbleParticleStyles.register();
        CritMarkerHud.register();
        EquipFx.register();
        DropFx.register();
        ArmorFx.register();
        Notices.register();
        AmbientFx.register();
        ImpactRenderer.register();
        WeaponSlashes.register();
        WeaponWhooshes.register();
        WaveRenderer.register();
        ParticleFactoryRegistry particles = ParticleFactoryRegistry.getInstance();
        particles.register(ModParticles.SOAP_BUBBLE, SoapBubbleParticle.Factory::new);
        particles.register(ModParticles.BIG_SOAP_BUBBLE, SoapBubbleParticle.BigFactory::new);
        particles.register(ModParticles.SETTLING_SOAP_BUBBLE, SoapBubbleParticle.SettlingFactory::new);
        particles.register(ModParticles.SOAP_GEYSER, new SoapGeyserParticle.Factory());
        particles.register(ModParticles.SOAP_FOG, SoapFogParticle.Factory::new);
        particles.register(ModParticles.SOAP_FOG_EMITTER, new SoapFogParticle.Emitter.Factory());
        SoapScreenOverlay.initialize();
        GunModelPredicates.register();
        GunRecoil.initialize();
        GunSway.initialize();
        SoapCoatTracker.initialize();
        BubbleHatWobble.initialize();
        EntityModelLayerRegistry.registerModelLayer(BubbleHatModel.LAYER, BubbleHatModel::getTexturedModelData);
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            EntityModelLayerRegistry.registerModelLayer(ArmorInlayModel.layer(tier),
                    () -> ArmorInlayModel.getTexturedModelData(tier));
        }
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            EntityModelLayerRegistry.registerModelLayer(ArmorDecorModel.layer(tier.id()),
                    () -> ArmorDecorModel.getTexturedModelData("summoner", tier.ordinal()));
        }
        for (WarriorArmorTier tier : WarriorArmorTier.values()) {
            EntityModelLayerRegistry.registerModelLayer(ArmorDecorModel.layer(tier.id()),
                    () -> ArmorDecorModel.getTexturedModelData("warrior", tier.ordinal()));
        }
        MinionRenderers.register();
        SummonerRenderers.register();
        AccessoryBagClient.register();
        EntityRendererRegistry.register(ModEntities.BLOWN_BUBBLE, BlownBubbleEntityRenderer::new);
        HeldBubbleRenderer.register();
        MopClient.register();
        WarriorClient.register();
        WhipClient.register();
        // Every living creature, modded ones included, can be covered with the soap film.
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    addSoapCoat(entityRenderer, registrationHelper);
                    addBubbleHat(entityRenderer, registrationHelper, context);
                    if (entityRenderer instanceof PlayerEntityRenderer playerRenderer) {
                        registrationHelper.register(new MopBackFeatureRenderer(playerRenderer,
                                context.getItemRenderer()));
                    }
                });
    }

    /** Adds the soap film layer to one creature renderer; generic so the model type of the renderer is kept. */
    private static <T extends LivingEntity, M extends EntityModel<T>> void addSoapCoat(
            LivingEntityRenderer<T, M> renderer,
            LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper registrationHelper) {
        registrationHelper.register(new SoapCoatFeatureRenderer<>(renderer));
    }

    /** Adds the summoner helmet's bubble hat to creature renderers whose model has a head. */
    private static <T extends LivingEntity, M extends EntityModel<T>> void addBubbleHat(
            LivingEntityRenderer<T, M> renderer,
            LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper registrationHelper,
            EntityRendererFactory.Context context) {
        if (renderer.getModel() instanceof ModelWithHead) {
            registrationHelper.register(new BubbleHatFeatureRenderer<>(renderer, context.getModelLoader()));
        }
        if (renderer.getModel() instanceof BipedEntityModel<?>) {
            addArmorInlays(asBipedRenderer(renderer), registrationHelper, context);
        }
    }

    /**
     * The same renderer typed with its biped model. Safe: only called after checking that the model is a
     * {@link BipedEntityModel}, and a renderer's model is fixed for its whole life.
     */
    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> LivingEntityRenderer<T, BipedEntityModel<T>> asBipedRenderer(
            LivingEntityRenderer<T, ?> renderer) {
        return (LivingEntityRenderer<T, BipedEntityModel<T>>) renderer;
    }

    /** Adds the 3D inlays of the summoner armour and the big 3D parts of all class armour to a biped renderer. */
    private static <T extends LivingEntity> void addArmorInlays(
            LivingEntityRenderer<T, BipedEntityModel<T>> renderer,
            LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper registrationHelper,
            EntityRendererFactory.Context context) {
        registrationHelper.register(new ArmorInlayFeatureRenderer<>(renderer, context.getModelLoader()));
        registrationHelper.register(new ArmorDecorFeatureRenderer<>(renderer, context.getModelLoader()));
    }
}
