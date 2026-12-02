package com.example.bubblegun.client;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;

/**
 * Client-only entrypoint: registers the renderer of the bubble projectile and the soap bubble particle.
 */
@Environment(EnvType.CLIENT)
public final class BubbleGunClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // Renders the entity as its item (bubble_shot), like a snowball.
        EntityRendererRegistry.register(ModEntities.BUBBLE_PROJECTILE, FlyingItemEntityRenderer::new);
        ParticleFactoryRegistry.getInstance().register(ModParticles.SOAP_BUBBLE, SoapBubbleParticle.Factory::new);
    }
}
