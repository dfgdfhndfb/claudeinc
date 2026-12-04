package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.util.Identifier;

/**
 * Client registration of the summoner minions: model layers and renderers.
 */
@Environment(EnvType.CLIENT)
public final class MinionRenderers {

    private static final Identifier JELLYFISH_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/bubble_jellyfish.png");
    private static final Identifier SLUG_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/soap_slug.png");
    private static final float JELLYFISH_SHADOW = 0.3f;
    private static final float SLUG_SHADOW = 0.35f;

    private MinionRenderers() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        EntityModelLayerRegistry.registerModelLayer(BubbleJellyfishModel.LAYER, BubbleJellyfishModel::getTexturedModelData);
        EntityModelLayerRegistry.registerModelLayer(SoapSlugModel.LAYER, SoapSlugModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.BUBBLE_JELLYFISH, JellyfishRenderer::new);
        EntityRendererRegistry.register(ModEntities.SOAP_SLUG, SlugRenderer::new);
    }

    /** Draws the bubble jellyfish. */
    @Environment(EnvType.CLIENT)
    public static class JellyfishRenderer extends MobEntityRenderer<BubbleJellyfishEntity, BubbleJellyfishModel> {

        public JellyfishRenderer(EntityRendererFactory.Context context) {
            super(context, new BubbleJellyfishModel(context.getPart(BubbleJellyfishModel.LAYER)), JELLYFISH_SHADOW);
        }

        @Override
        public Identifier getTexture(BubbleJellyfishEntity entity) {
            return JELLYFISH_TEXTURE;
        }
    }

    /** Draws the soap slug. */
    @Environment(EnvType.CLIENT)
    public static class SlugRenderer extends MobEntityRenderer<SoapSlugEntity, SoapSlugModel> {

        public SlugRenderer(EntityRendererFactory.Context context) {
            super(context, new SoapSlugModel(context.getPart(SoapSlugModel.LAYER)), SLUG_SHADOW);
        }

        @Override
        public Identifier getTexture(SoapSlugEntity entity) {
            return SLUG_TEXTURE;
        }
    }
}
