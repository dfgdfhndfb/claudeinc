package com.example.bubblegun.client;

import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.EmptyEntityRenderer;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;

/**
 * Client-only entrypoint: registers the renderers of the bubbles and the grenade, the see-through
 * soap puddle, the soap bubble particle, the screen overlay shown while the player is covered with soap solution,
 * and the animations of the 3D gun model (tank level, ring, sloshing soap, sway and recoil).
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
    }
}
