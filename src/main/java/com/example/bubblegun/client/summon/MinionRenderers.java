package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModEntities;
import com.example.bubblegun.client.visual.CreatureScale;
import com.example.bubblegun.client.visual.JellyfishPulseFx;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import com.example.bubblegun.summon.KamikazeJellyfishEntity;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * Client registration of the summoner minions: model layers, renderers and the minion HUD.
 */
@Environment(EnvType.CLIENT)
public final class MinionRenderers {

    private static final Identifier JELLYFISH_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/bubble_jellyfish.png");
    private static final Identifier KAMIKAZE_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/kamikaze_jellyfish.png");
    private static final Identifier SLUG_TEXTURE =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/soap_slug.png");
    private static final Identifier JELLYFISH_EYES =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/bubble_jellyfish_eyes.png");
    private static final Identifier KAMIKAZE_EYES =
            Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/kamikaze_jellyfish_eyes.png");
    private static final Identifier SLUG_EYES = Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/soap_slug_eyes.png");
    private static final float JELLYFISH_SHADOW = 0.3f;
    /** The jellyfish model is drawn a bit smaller than its boxes, to fit its small body. */
    private static final float JELLYFISH_SCALE = 0.7f;
    private static final float SLUG_SHADOW = 0.35f;

    private MinionRenderers() {
    }

    /** Registers everything. Call once from the client entrypoint. */
    public static void register() {
        EntityModelLayerRegistry.registerModelLayer(BubbleJellyfishModel.LAYER, BubbleJellyfishModel::getTexturedModelData);
        EntityModelLayerRegistry.registerModelLayer(SoapSlugModel.LAYER, SoapSlugModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.BUBBLE_JELLYFISH,
                context -> new JellyfishRenderer(context, JELLYFISH_TEXTURE, JELLYFISH_EYES, false));
        EntityRendererRegistry.register(ModEntities.KAMIKAZE_JELLYFISH,
                context -> new JellyfishRenderer(context, KAMIKAZE_TEXTURE, KAMIKAZE_EYES, true));
        EntityRendererRegistry.register(ModEntities.SOAP_SLUG, SlugRenderer::new);
        MinionHud.initialize();
    }

    /**
     * Draws a jellyfish; the variants share the model and differ in colour, glowing eyes and (for the
     * kamikaze) the bomb belt and lit fuse.
     */
    @Environment(EnvType.CLIENT)
    public static class JellyfishRenderer extends MobEntityRenderer<BubbleJellyfishEntity, BubbleJellyfishModel> {

        private final Identifier texture;

        public JellyfishRenderer(EntityRendererFactory.Context context, Identifier texture, Identifier eyes,
                                 boolean kamikaze) {
            super(context, new BubbleJellyfishModel(context.getPart(BubbleJellyfishModel.LAYER)), JELLYFISH_SHADOW);
            this.texture = texture;
            getModel().setKamikaze(kamikaze);
            addFeature(new GlowingEyesFeatureRenderer<>(this, eyes));
        }

        @Override
        public Identifier getTexture(BubbleJellyfishEntity entity) {
            return texture;
        }

        @Override
        protected void scale(BubbleJellyfishEntity entity, MatrixStack matrices, float amount) {
            matrices.scale(JELLYFISH_SCALE, JELLYFISH_SCALE, JELLYFISH_SCALE);
            CreatureScale.apply(entity, matrices, amount);
        }

        @Override
        public void render(BubbleJellyfishEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                           VertexConsumerProvider consumers, int light) {
            super.render(entity, yaw, tickDelta, matrices, consumers, light);
            JellyfishPulseFx.onRender(entity, tickDelta);
        }

        /** The kamikaze flashes white faster and faster as it closes in to burst, like a lit fuse. */
        @Override
        protected float getAnimationCounter(BubbleJellyfishEntity entity, float tickDelta) {
            return entity instanceof KamikazeJellyfishEntity kamikaze ? kamikaze.warningFlash(tickDelta) : 0.0f;
        }
    }

    /** Draws the soap slime, with its face glowing faintly. */
    @Environment(EnvType.CLIENT)
    public static class SlugRenderer extends MobEntityRenderer<SoapSlugEntity, SoapSlugModel> {

        public SlugRenderer(EntityRendererFactory.Context context) {
            super(context, new SoapSlugModel(context.getPart(SoapSlugModel.LAYER)), SLUG_SHADOW);
            addFeature(new GlowingEyesFeatureRenderer<>(this, SLUG_EYES));
        }

        @Override
        public Identifier getTexture(SoapSlugEntity entity) {
            return SLUG_TEXTURE;
        }

        @Override
        protected void scale(SoapSlugEntity entity, MatrixStack matrices, float amount) {
            CreatureScale.apply(entity, matrices, amount);
        }
    }
}
