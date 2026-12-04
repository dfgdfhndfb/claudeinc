package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.SlimeMotion;
import com.example.bubblegun.client.model.RigModels;
import com.example.bubblegun.summon.SoapSlugEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.util.Identifier;

/**
 * Model of the soap slime. Geometry and motion live in {@link SlimeMotion} (shared with the animation preview).
 */
@Environment(EnvType.CLIENT)
public class SoapSlugModel extends SinglePartEntityModel<SoapSlugEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "soap_slug"), "main");

    private final ModelPart root;
    private final ModelPart[] parts;
    private final Pose pose = new Pose(SlimeMotion.RIG);

    public SoapSlugModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.parts = RigModels.bind(root, SlimeMotion.SPEC);
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        return RigModels.texturedModelData(SlimeMotion.SPEC);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(SoapSlugEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        float tickDelta = animationProgress - entity.age;
        SlimeMotion.pose(new SlimeMotion.Input(animationProgress, limbAngle, limbDistance,
                entity.getLeapStretch(tickDelta), headYaw), pose);
        RigModels.apply(pose, parts, SlimeMotion.SPEC);
    }
}
