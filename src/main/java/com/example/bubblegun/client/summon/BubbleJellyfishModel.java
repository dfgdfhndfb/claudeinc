package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Dilation;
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
 * Model of the bubble jellyfish: a see-through bell with a rim and six tentacles.
 *
 * <p>The bell pulses, the tentacles sway in a slow wave, and on a sting they flare out. The texture layout
 * (64x32) matches the boxes below and is painted by {@code tools/generate_textures.py}.
 */
@Environment(EnvType.CLIENT)
public class BubbleJellyfishModel extends SinglePartEntityModel<BubbleJellyfishEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "bubble_jellyfish"), "main");

    private static final int TENTACLES = 6;
    private static final float TENTACLE_RING_RADIUS = 3.0f;
    /** Model y of the bell bottom (24 is the ground). */
    private static final float BELL_BOTTOM_Y = 16.0f;
    private static final float PULSE_SPEED = 0.25f;
    private static final float PULSE_STRENGTH = 0.08f;
    private static final float SWAY_SPEED = 0.3f;
    private static final float SWAY_STRENGTH = 0.15f;
    /** Tentacles always hang a little outwards, and much more right after a sting. */
    private static final float REST_SPREAD = 0.15f;
    private static final float STING_SPREAD = 0.9f;

    private final ModelPart root;
    private final ModelPart bell;
    private final ModelPart rim;
    private final ModelPart[] tentacles = new ModelPart[TENTACLES];

    public BubbleJellyfishModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.bell = root.getChild("bell");
        this.rim = root.getChild("rim");
        for (int i = 0; i < TENTACLES; i++) {
            tentacles[i] = root.getChild(tentacleName(i));
        }
    }

    private static String tentacleName(int index) {
        return "tentacle_" + index;
    }

    private static float tentacleAngle(int index) {
        return index * MathHelper.TAU / TENTACLES;
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        root.addChild("bell", ModelPartBuilder.create().uv(0, 0).cuboid(-4.0f, -5.0f, -4.0f, 8, 5, 8),
                ModelTransform.pivot(0.0f, BELL_BOTTOM_Y, 0.0f));
        root.addChild("rim", ModelPartBuilder.create().uv(0, 13).cuboid(-5.0f, 0.0f, -5.0f, 10, 1, 10),
                ModelTransform.pivot(0.0f, BELL_BOTTOM_Y, 0.0f));
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            root.addChild(tentacleName(i),
                    ModelPartBuilder.create().uv(40, 0).cuboid(-0.5f, 0.0f, -0.5f, 1, 7, 1, Dilation.NONE),
                    ModelTransform.pivot(MathHelper.cos(angle) * TENTACLE_RING_RADIUS, BELL_BOTTOM_Y + 1.0f,
                            MathHelper.sin(angle) * TENTACLE_RING_RADIUS));
        }
        return TexturedModelData.of(data, 64, 32);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(BubbleJellyfishEntity entity, float limbAngle, float limbDistance, float animationProgress,
                          float headYaw, float headPitch) {
        float tickDelta = animationProgress - entity.age;
        float pulse = MathHelper.sin(animationProgress * PULSE_SPEED);
        bell.xScale = 1.0f + PULSE_STRENGTH * pulse;
        bell.zScale = bell.xScale;
        bell.yScale = 1.0f - PULSE_STRENGTH * 0.75f * pulse;
        rim.xScale = 1.0f + PULSE_STRENGTH * 1.25f * pulse;
        rim.zScale = rim.xScale;

        float spread = REST_SPREAD + STING_SPREAD * entity.getStingFlare(tickDelta);
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            float sway = SWAY_STRENGTH * MathHelper.sin(animationProgress * SWAY_SPEED + i);
            // Tilting the tentacle's lower end outwards: pitch moves it along z, roll along -x.
            tentacles[i].pitch = MathHelper.sin(angle) * (spread + sway);
            tentacles[i].roll = -MathHelper.cos(angle) * (spread + sway);
        }
    }
}
