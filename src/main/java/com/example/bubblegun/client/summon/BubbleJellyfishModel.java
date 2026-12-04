package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.JellyfishMotion;
import com.example.bubblegun.client.model.RigModels;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.util.Identifier;

/**
 * Model of the jellyfish minions. Geometry and motion live in {@link JellyfishMotion} (shared with the animation
 * preview); the kamikaze also wears the bomb belt ({@link #setBombBelt}).
 */
@Environment(EnvType.CLIENT)
public class BubbleJellyfishModel extends SinglePartEntityModel<BubbleJellyfishEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "bubble_jellyfish"), "main");
    /** Jellyfish do not pulse in step: each one's stroke is offset by its id, by this many ticks per id. */
    private static final float PHASE_PER_ID = 7.3f;

    private final ModelPart root;
    private final ModelPart[] parts;
    private final ModelPart belt;
    private final Pose pose = new Pose(JellyfishMotion.RIG);

    public BubbleJellyfishModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.parts = RigModels.bind(root, JellyfishMotion.SPEC);
        this.belt = parts[JellyfishMotion.RIG.part("belt")];
        belt.visible = false;
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        return RigModels.texturedModelData(JellyfishMotion.SPEC);
    }

    /** Shows or hides the kamikaze's bomb belt. */
    public void setBombBelt(boolean shown) {
        belt.visible = shown;
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(BubbleJellyfishEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        float tickDelta = animationProgress - entity.age;
        float time = animationProgress + entity.getId() * PHASE_PER_ID;
        JellyfishMotion.pose(new JellyfishMotion.Input(time, entity.getStingFlare(tickDelta), limbDistance), pose);
        RigModels.apply(pose, parts, JellyfishMotion.SPEC);
    }
}
