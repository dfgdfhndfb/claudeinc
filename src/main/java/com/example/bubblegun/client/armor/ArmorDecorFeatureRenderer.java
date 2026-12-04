package com.example.bubblegun.client.armor;

import com.example.bubblegun.armor.DecoratedArmor;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.armor.WarriorArmorTier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLoader;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the big 3D parts of class armour ({@link ArmorDecorModel}) on biped creatures: each group follows its
 * body part, so pauldrons move with the arms, knee guards with the legs and the crest with the head. Capes hang
 * a little away from the back and swing out more the faster the wearer moves, and sway gently at rest.
 */
@Environment(EnvType.CLIENT)
public class ArmorDecorFeatureRenderer<T extends LivingEntity, M extends BipedEntityModel<T>>
        extends FeatureRenderer<T, M> {

    private static final float CAPE_REST = 0.1f;
    private static final float CAPE_PER_SPEED = 1.1f;
    private static final float CAPE_MAX = 1.2f;
    private static final float CAPE_SNEAK = 0.4f;
    private static final float CAPE_SWAY = 0.04f;

    private final Map<String, ModelPart> models = new HashMap<>();

    public ArmorDecorFeatureRenderer(FeatureRendererContext<T, M> context, EntityModelLoader loader) {
        super(context);
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            models.put(tier.id(), loader.getModelPart(ArmorDecorModel.layer(tier.id())));
        }
        for (WarriorArmorTier tier : WarriorArmorTier.values()) {
            models.put(tier.id(), loader.getModelPart(ArmorDecorModel.layer(tier.id())));
        }
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, T entity,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress,
                       float headYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        M model = getContextModel();
        for (EquipmentSlot slot : new EquipmentSlot[] {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = entity.getEquippedStack(slot);
            if (!(stack.getItem() instanceof DecoratedArmor armor)) {
                continue;
            }
            ModelPart decor = models.get(armor.decorSetId());
            if (decor == null) {
                continue;
            }
            VertexConsumer buffer = vertexConsumers.getBuffer(
                    RenderLayer.getEntityTranslucent(ArmorDecorModel.texture(armor.decorSetId())));
            switch (slot) {
                case HEAD -> draw(matrices, buffer, light, model.head, decor, ArmorDecorModel.HEAD);
                case CHEST -> {
                    ModelPart body = decor.getChild(ArmorDecorModel.CHEST_BODY);
                    swingCapes(body, entity, limbDistance, animationProgress);
                    draw(matrices, buffer, light, model.body, decor, ArmorDecorModel.CHEST_BODY);
                    draw(matrices, buffer, light, model.rightArm, decor, ArmorDecorModel.CHEST_RIGHT_ARM);
                    draw(matrices, buffer, light, model.leftArm, decor, ArmorDecorModel.CHEST_LEFT_ARM);
                }
                case LEGS -> {
                    draw(matrices, buffer, light, model.body, decor, ArmorDecorModel.LEGS_BODY);
                    draw(matrices, buffer, light, model.rightLeg, decor, ArmorDecorModel.LEGS_RIGHT_LEG);
                    draw(matrices, buffer, light, model.leftLeg, decor, ArmorDecorModel.LEGS_LEFT_LEG);
                }
                case FEET -> {
                    draw(matrices, buffer, light, model.rightLeg, decor, ArmorDecorModel.FEET_RIGHT_LEG);
                    draw(matrices, buffer, light, model.leftLeg, decor, ArmorDecorModel.FEET_LEFT_LEG);
                }
                case MAINHAND, OFFHAND, BODY -> throw new IllegalStateException("not an armour slot: " + slot);
            }
        }
    }

    /** Lifts the capes backwards by the wearer's speed, more when sneaking, with a gentle sway. */
    private static void swingCapes(ModelPart body, LivingEntity entity, float limbDistance, float animationProgress) {
        List<ModelPart> capes = ArmorDecorModel.capes(body);
        if (capes.isEmpty()) {
            return;
        }
        float horizontalSpeed = (float) entity.getVelocity().horizontalLength();
        float lift = CAPE_REST + Math.min(CAPE_MAX, (horizontalSpeed * 4.0f + limbDistance) * CAPE_PER_SPEED)
                + (entity.isInSneakingPose() ? CAPE_SNEAK : 0.0f)
                + CAPE_SWAY * MathHelper.sin(animationProgress * 0.08f);
        for (ModelPart cape : capes) {
            // The cape hangs down the back (+z), so lifting it turns it towards +z around x.
            cape.pitch = lift;
        }
    }

    private static void draw(MatrixStack matrices, VertexConsumer buffer, int light, ModelPart bodyPart,
                             ModelPart decor, String group) {
        if (!bodyPart.visible) {
            return;
        }
        matrices.push();
        bodyPart.rotate(matrices);
        decor.getChild(group).render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }
}
