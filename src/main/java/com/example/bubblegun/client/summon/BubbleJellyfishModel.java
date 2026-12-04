package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.BubbleJellyfishEntity;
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
 * Model of the jellyfish minions: a rounded see-through dome in three tiers with a face on the front, a frilly
 * skirt, and six long tentacles of three segments each. The kamikaze also wears a bomb belt: a strap around the
 * base of the tentacles with a bomb box on the front ({@link #setBombBelt}).
 *
 * <p>The dome pulses, the tentacles ripple in a wave that runs from the base to the tips (each segment bends a
 * little more than the one before it), and on a sting they flare out. The texture layout (64x64) matches the
 * boxes below and is painted by {@code tools/generate_textures.py}.
 */
@Environment(EnvType.CLIENT)
public class BubbleJellyfishModel extends SinglePartEntityModel<BubbleJellyfishEntity> {

    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "bubble_jellyfish"), "main");
    public static final int TEXTURE_WIDTH = 64;
    public static final int TEXTURE_HEIGHT = 64;

    private static final int TENTACLES = 6;
    private static final int SEGMENTS = 3;
    private static final float SEGMENT_LENGTH = 4.0f;
    private static final float TENTACLE_RING_RADIUS = 3.5f;
    /** Model y of the dome's bottom (24 is the ground): the tentacles just reach the ground. */
    private static final float DOME_BOTTOM_Y = 11.0f;
    private static final float PULSE_SPEED = 0.25f;
    private static final float PULSE_STRENGTH = 0.08f;
    private static final float WAVE_SPEED = 0.22f;
    private static final float WAVE_STRENGTH = 0.22f;
    /** How much later each next segment follows the wave, in radians of its phase. */
    private static final float WAVE_LAG = 0.9f;
    /** Tentacles always hang a little outwards, and much more right after a sting. */
    private static final float REST_SPREAD = 0.12f;
    private static final float STING_SPREAD = 0.9f;

    private final ModelPart root;
    private final ModelPart dome;
    private final ModelPart skirt;
    private final ModelPart belt;
    private final ModelPart[][] segments = new ModelPart[TENTACLES][SEGMENTS];

    public BubbleJellyfishModel(ModelPart root) {
        super(RenderLayer::getEntityTranslucent);
        this.root = root;
        this.dome = root.getChild("dome");
        this.skirt = root.getChild("skirt");
        this.belt = root.getChild("belt");
        for (int i = 0; i < TENTACLES; i++) {
            ModelPart part = root.getChild(tentacleName(i));
            for (int k = 0; k < SEGMENTS; k++) {
                segments[i][k] = part;
                if (k + 1 < SEGMENTS) {
                    part = part.getChild("segment");
                }
            }
        }
        belt.visible = false;
    }

    private static String tentacleName(int index) {
        return "tentacle_" + index;
    }

    private static float tentacleAngle(int index) {
        return index * MathHelper.TAU / TENTACLES + MathHelper.PI / TENTACLES;
    }

    /** The boxes of the model and where they sit in the texture. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        // Dome: a wide lower tier with the face, a narrower middle tier and a cap.
        ModelPartData dome = root.addChild("dome",
                ModelPartBuilder.create().uv(0, 0).cuboid(-5.0f, -5.0f, -5.0f, 10, 5, 10),
                ModelTransform.pivot(0.0f, DOME_BOTTOM_Y, 0.0f));
        dome.addChild("middle", ModelPartBuilder.create().uv(0, 15).cuboid(-4.0f, -7.0f, -4.0f, 8, 2, 8),
                ModelTransform.NONE);
        dome.addChild("cap", ModelPartBuilder.create().uv(32, 15).cuboid(-3.0f, -8.0f, -3.0f, 6, 1, 6),
                ModelTransform.NONE);
        root.addChild("skirt", ModelPartBuilder.create().uv(0, 25).cuboid(-6.0f, 0.0f, -6.0f, 12, 1, 12),
                ModelTransform.pivot(0.0f, DOME_BOTTOM_Y, 0.0f));
        // Bomb belt (kamikaze only): a strap round the tentacles and a bomb box on the front.
        ModelPartData belt = root.addChild("belt",
                ModelPartBuilder.create().uv(0, 38).cuboid(-6.0f, 0.0f, -6.0f, 12, 2, 12),
                ModelTransform.pivot(0.0f, DOME_BOTTOM_Y + 1.5f, 0.0f));
        belt.addChild("bomb", ModelPartBuilder.create().uv(48, 38).cuboid(-2.0f, -1.0f, -8.0f, 4, 4, 2),
                ModelTransform.NONE);
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            ModelPartData segment = root.addChild(tentacleName(i), segmentBox(48, 0),
                    ModelTransform.pivot(MathHelper.cos(angle) * TENTACLE_RING_RADIUS, DOME_BOTTOM_Y + 1.0f,
                            MathHelper.sin(angle) * TENTACLE_RING_RADIUS));
            for (int k = 1; k < SEGMENTS; k++) {
                segment = segment.addChild("segment", segmentBox(k + 1 == SEGMENTS ? 56 : 52, 0),
                        ModelTransform.pivot(0.0f, SEGMENT_LENGTH, 0.0f));
            }
        }
        return TexturedModelData.of(data, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static ModelPartBuilder segmentBox(int u, int v) {
        return ModelPartBuilder.create().uv(u, v).cuboid(-0.5f, 0.0f, -0.5f, 1, (int) SEGMENT_LENGTH, 1);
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
        float pulse = MathHelper.sin(animationProgress * PULSE_SPEED);
        dome.xScale = 1.0f + PULSE_STRENGTH * pulse;
        dome.zScale = dome.xScale;
        dome.yScale = 1.0f - PULSE_STRENGTH * 0.75f * pulse;
        skirt.xScale = 1.0f + PULSE_STRENGTH * 1.25f * pulse;
        skirt.zScale = skirt.xScale;

        float spread = REST_SPREAD + STING_SPREAD * entity.getStingFlare(tickDelta);
        for (int i = 0; i < TENTACLES; i++) {
            float angle = tentacleAngle(i);
            float cos = MathHelper.cos(angle);
            float sin = MathHelper.sin(angle);
            for (int k = 0; k < SEGMENTS; k++) {
                float wave = WAVE_STRENGTH * MathHelper.sin(animationProgress * WAVE_SPEED + i * 1.3f - k * WAVE_LAG);
                float bend = (k == 0 ? spread : spread * 0.3f) + wave * (0.6f + 0.4f * k);
                // Tilting the lower end outwards: pitch moves it along z, roll along -x.
                segments[i][k].pitch = sin * bend;
                segments[i][k].roll = -cos * bend;
            }
        }
    }
}
