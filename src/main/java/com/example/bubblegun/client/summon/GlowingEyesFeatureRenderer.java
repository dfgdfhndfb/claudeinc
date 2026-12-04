package com.example.bubblegun.client.summon;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;

/**
 * Draws a minion's eyes at full brightness from a texture with only the eyes painted, so they glow in the
 * dark like a spider's.
 */
@Environment(EnvType.CLIENT)
public class GlowingEyesFeatureRenderer<T extends LivingEntity, M extends EntityModel<T>>
        extends EyesFeatureRenderer<T, M> {

    private final RenderLayer layer;

    public GlowingEyesFeatureRenderer(FeatureRendererContext<T, M> context, Identifier eyesTexture) {
        super(context);
        this.layer = RenderLayer.getEyes(eyesTexture);
    }

    @Override
    public RenderLayer getEyesTexture() {
        return layer;
    }
}
