package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;

/**
 * Draws soap solution poured over a soaped creature: the creature's own model is drawn again with cartoon
 * soap blots in the style of the puddles, only on the faces that look up (the top of the head, shoulders,
 * back; see {@link TopFacingVertexConsumer}), then the whole body gets a faint wet rainbow sheen that slowly
 * slides across it (the way the charged creeper's glow does). It all fades out as the effect runs out.
 */
@Environment(EnvType.CLIENT)
public class SoapCoatFeatureRenderer<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {

    private static final Identifier BLOT_TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/soap_coat.png");
    private static final Identifier SHEEN_TEXTURE = Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/soap_sheen.png");
    /** How fast the sheen slides, in texture widths per tick, along each axis. */
    private static final float SHEEN_SPEED_U = 0.004f;
    private static final float SHEEN_SPEED_V = 0.0025f;
    /** Brightness of the sheen at full strength; it is added on top, so it must stay subtle. */
    private static final float SHEEN_BRIGHTNESS = 0.3f;

    public SoapCoatFeatureRenderer(FeatureRendererContext<T, M> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, T entity,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress,
                       float headYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        float strength = SoapCoatTracker.strength(entity, tickDelta);
        if (strength <= 0.0f) {
            return;
        }
        M model = getContextModel();

        int blotColor = ColorHelper.Argb.getArgb(MathHelper.floor(255 * strength), 255, 255, 255);
        TopFacingVertexConsumer blots =
                new TopFacingVertexConsumer(vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(BLOT_TEXTURE)));
        model.render(matrices, blots, light, LivingEntityRenderer.getOverlay(entity, 0.0f), blotColor);

        float u = (animationProgress * SHEEN_SPEED_U) % 1.0f;
        float v = (animationProgress * SHEEN_SPEED_V) % 1.0f;
        int glow = MathHelper.floor(255 * SHEEN_BRIGHTNESS * strength);
        model.render(matrices, vertexConsumers.getBuffer(RenderLayer.getEnergySwirl(SHEEN_TEXTURE, u, v)),
                light, OverlayTexture.DEFAULT_UV, ColorHelper.Argb.getArgb(255, glow, glow, glow));
    }
}
