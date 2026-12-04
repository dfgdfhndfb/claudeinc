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
 * Model of the soap slug: a long mint body with a head, two eye stalks with eyes and a soap bubble on its back.
 *
 * <p>The body ripples while crawling and stretches when the slug leaps, the stalks sway, and the bubble wobbles.
 * The texture layout (64x32) matches the boxes below and is painted by {@code tools/generate_textures.py}.
 */
@Environment(EnvType.CLIENT)
public class SoapSlugModel extends SinglePartEntityModel<SoapSlugEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "soap_slug"), "main");

    private static final float CRAWL_SPEED = 0.8f;
    private static final float CRAWL_STRETCH = 0.08f;
    private static final float LEAP_STRETCH = 0.3f;
    private static final float STALK_REST_PITCH = -0.2f;
    private static final float STALK_SWAY = 0.15f;
    private static final float BUBBLE_WOBBLE = 0.05f;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftStalk;
    private final ModelPart rightStalk;
    private final ModelPart bubble;

    public SoapSlugModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.leftStalk = root.getChild("left_stalk");
        this.rightStalk = root.getChild("right_stalk");
        this.bubble = root.getChild("bubble");
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        root.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-3.0f, -4.0f, -6.0f, 6, 4, 12),
                ModelTransform.pivot(0.0f, 24.0f, 0.0f));
        root.addChild("head", ModelPartBuilder.create().uv(0, 16).cuboid(-2.5f, -3.0f, -3.0f, 5, 3, 3),
                ModelTransform.pivot(0.0f, 24.0f, -6.0f));
        addStalk(root, "left_stalk", -1.5f);
        addStalk(root, "right_stalk", 1.5f);
        root.addChild("bubble", ModelPartBuilder.create().uv(16, 16).cuboid(-2.5f, -5.0f, -2.5f, 5, 5, 5),
                ModelTransform.pivot(0.0f, 20.0f, 2.0f));
        return TexturedModelData.of(data, 64, 32);
    }

    private static void addStalk(ModelPartData root, String name, float x) {
        ModelPartData stalk = root.addChild(name,
                ModelPartBuilder.create().uv(36, 0).cuboid(-0.5f, -4.0f, -0.5f, 1, 4, 1),
                ModelTransform.pivot(x, 21.0f, -7.5f));
        stalk.addChild("eye", ModelPartBuilder.create().uv(40, 0).cuboid(-1.0f, -6.0f, -1.0f, 2, 2, 2),
                ModelTransform.NONE);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(SoapSlugEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        float tickDelta = animationProgress - entity.age;
        float crawl = MathHelper.sin(limbAngle * CRAWL_SPEED) * Math.min(1.0f, limbDistance);
        float leap = entity.getLeapStretch(tickDelta);
        body.zScale = (1.0f + CRAWL_STRETCH * crawl) * (1.0f + LEAP_STRETCH * leap);
        body.yScale = (1.0f - CRAWL_STRETCH * 0.75f * crawl) * (1.0f - LEAP_STRETCH * 0.5f * leap);
        head.pivotZ = -6.0f * body.zScale;

        float headTurn = headYaw * MathHelper.RADIANS_PER_DEGREE;
        leftStalk.pitch = STALK_REST_PITCH + STALK_SWAY * MathHelper.sin(animationProgress * 0.15f);
        rightStalk.pitch = STALK_REST_PITCH + STALK_SWAY * MathHelper.sin(animationProgress * 0.15f + 1.3f);
        leftStalk.roll = -0.15f + 0.1f * MathHelper.sin(animationProgress * 0.2f);
        rightStalk.roll = 0.15f - 0.1f * MathHelper.sin(animationProgress * 0.2f + 0.7f);
        leftStalk.yaw = headTurn;
        rightStalk.yaw = headTurn;
        leftStalk.pivotZ = head.pivotZ - 1.5f;
        rightStalk.pivotZ = head.pivotZ - 1.5f;

        float wobble = 1.0f + BUBBLE_WOBBLE * MathHelper.sin(animationProgress * 0.2f);
        bubble.xScale = wobble;
        bubble.zScale = wobble;
        bubble.yScale = 2.0f - wobble;
    }
}
