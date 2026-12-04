package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Model of the soap slime: a see-through rainbow jelly cube with a cute face, around a denser core.
 *
 * <p>It squashes and bulges with every hop while it moves, stretches tall when it leaps at a target, and wobbles
 * gently at rest. The texture layout (64x32) matches the boxes below and is painted by
 * {@code tools/generate_textures.py}.
 */
@Environment(EnvType.CLIENT)
public class SoapSlugModel extends SinglePartEntityModel<SoapSlugEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "soap_slug"), "main");

    private static final float HOP_SPEED = 0.6f;
    private static final float HOP_SQUASH = 0.18f;
    private static final float LEAP_STRETCH = 0.35f;
    private static final float IDLE_WOBBLE = 0.03f;

    private final ModelPart root;
    private final ModelPart body;

    public SoapSlugModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.body = root.getChild("body");
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        ModelPartData body = root.addChild("body",
                ModelPartBuilder.create().uv(0, 0).cuboid(-4.0f, -8.0f, -4.0f, 8, 8, 8),
                ModelTransform.pivot(0.0f, 24.0f, 0.0f));
        body.addChild("core", ModelPartBuilder.create().uv(0, 16).cuboid(-3.0f, -7.0f, -3.0f, 6, 6, 6),
                ModelTransform.NONE);
        return TexturedModelData.of(data, 64, 32);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(SoapSlugEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        float tickDelta = animationProgress - entity.age;
        float hop = Math.abs(MathHelper.sin(limbAngle * HOP_SPEED)) * Math.min(1.0f, limbDistance * 1.5f);
        float leap = entity.getLeapStretch(tickDelta);
        float wobble = IDLE_WOBBLE * MathHelper.sin(animationProgress * 0.15f);
        // Squashed between hops, stretched up in a leap; the width bulges the other way, keeping the volume.
        float height = (1.0f - HOP_SQUASH * (1.0f - hop) * Math.min(1.0f, limbDistance * 3.0f))
                * (1.0f + LEAP_STRETCH * leap) * (1.0f + wobble);
        float width = 1.0f / MathHelper.sqrt(height);
        body.yScale = height;
        body.xScale = width;
        body.zScale = width;
        body.yaw = headYaw * MathHelper.RADIANS_PER_DEGREE * 0.3f;
    }
}
