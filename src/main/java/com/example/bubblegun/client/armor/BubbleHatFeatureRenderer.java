package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLoader;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the bubble hat of a summoner helmet on top of the wearer's head: it turns with the head, grows with
 * the armour set, wobbles with the wearer's movement ({@link BubbleHatWobble}) and gets a crown in the top set.
 */
@Environment(EnvType.CLIENT)
public class BubbleHatFeatureRenderer<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {

    /** Top of the head in model units (blocks): the head box reaches 8 pixels above its pivot. */
    private static final float HEAD_TOP = -8.0f / 16.0f;
    /** Bubble size of the first set, and how much bigger every next set's bubble is. */
    private static final float BASE_SIZE = 0.85f;
    private static final float SIZE_STEP = 0.12f;
    /** Squash spreads the bubble sideways by this share of how much it flattens. */
    private static final float SQUASH_SPREAD = 0.5f;

    private static final Map<SummonerArmorTier, Identifier> TEXTURES = new EnumMap<>(SummonerArmorTier.class);

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            TEXTURES.put(tier, Identifier.of(BubbleGunMod.MOD_ID,
                    "textures/models/armor/" + tier.id() + "_bubble_hat.png"));
        }
    }

    private final BubbleHatModel.Parts hat;

    public BubbleHatFeatureRenderer(FeatureRendererContext<T, M> context, EntityModelLoader models) {
        super(context);
        this.hat = BubbleHatModel.Parts.of(models.getModelPart(BubbleHatModel.LAYER));
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, T entity,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress,
                       float headYaw, float headPitch) {
        SummonerArmorItem helmet = BubbleHatWobble.bubbleHat(entity);
        if (helmet == null || entity.isInvisible() || !(getContextModel() instanceof ModelWithHead withHead)) {
            return;
        }
        SummonerArmorTier tier = helmet.getTier();
        BubbleHatWobble.Pose pose = BubbleHatWobble.pose(entity, tickDelta);
        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(TEXTURES.get(tier)));

        matrices.push();
        ModelPart head = withHead.getHead();
        head.rotate(matrices);
        matrices.translate(0.0f, HEAD_TOP, 0.0f);
        hat.band().render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);

        // The bubble turns and squashes around where it sits on the band.
        float size = BASE_SIZE + SIZE_STEP * tier.ordinal();
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(-pose.forwardLean()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(-pose.sideLean()));
        float squash = pose.squash();
        float spread = size * (1.0f + SQUASH_SPREAD * squash);
        matrices.scale(spread, size * (1.0f - squash), spread);
        hat.bubble().render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        if (tier == SummonerArmorTier.BUBBLE_KING) {
            hat.crown().render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        }
        matrices.pop();
    }
}
