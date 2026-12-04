package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.HatMotion;
import com.example.bubblegun.client.model.RigModels;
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

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the bubble hat of a summoner helmet on top of the wearer's head: it turns with the head, grows with
 * the armour set, wobbles with the wearer's movement ({@link BubbleHatWobble}) and breathes at rest
 * ({@link HatMotion}), and gets a crown in the top set.
 */
@Environment(EnvType.CLIENT)
public class BubbleHatFeatureRenderer<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {

    /** Top of the head in model units (blocks): the head box reaches 8 pixels above its pivot. */
    private static final float HEAD_TOP = -8.0f / 16.0f;
    /** Bubble size of the first set, and how much bigger every next set's bubble is. */
    private static final float BASE_SIZE = 0.85f;
    private static final float SIZE_STEP = 0.12f;

    private static final Map<SummonerArmorTier, Identifier> TEXTURES = new EnumMap<>(SummonerArmorTier.class);

    static {
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            TEXTURES.put(tier, Identifier.of(BubbleGunMod.MOD_ID,
                    "textures/models/armor/" + tier.id() + "_bubble_hat.png"));
        }
    }

    private final ModelPart root;
    private final ModelPart[] parts;
    private final ModelPart crown;
    private final Pose pose = new Pose(HatMotion.RIG);

    public BubbleHatFeatureRenderer(FeatureRendererContext<T, M> context, EntityModelLoader models) {
        super(context);
        this.root = models.getModelPart(BubbleHatModel.LAYER);
        this.parts = RigModels.bind(root, HatMotion.SPEC);
        this.crown = parts[HatMotion.RIG.part("crown")];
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
        BubbleHatWobble.Pose wobble = BubbleHatWobble.pose(entity, tickDelta);
        float size = BASE_SIZE + SIZE_STEP * tier.ordinal();
        HatMotion.pose(new HatMotion.Input(wobble.forwardLean(), wobble.sideLean(), wobble.squash(), size,
                animationProgress), pose);
        RigModels.apply(pose, parts, HatMotion.SPEC);
        crown.visible = tier == SummonerArmorTier.BUBBLE_KING;

        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(TEXTURES.get(tier)));
        matrices.push();
        withHead.getHead().rotate(matrices);
        matrices.translate(0.0f, HEAD_TOP, 0.0f);
        root.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }
}
