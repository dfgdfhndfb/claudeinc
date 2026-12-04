package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.LightmapTextureManager;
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
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the 3D inlays of every summoner armour piece a biped creature wears ({@link ArmorInlayModel}):
 * material sticking out all over the armour, each surface attached to its body part so it follows arms, legs
 * and head. Echo spikes of the top set glow.
 */
@Environment(EnvType.CLIENT)
public class ArmorInlayFeatureRenderer<T extends LivingEntity, M extends BipedEntityModel<T>>
        extends FeatureRenderer<T, M> {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    private final Map<SummonerArmorTier, ModelPart> models = new EnumMap<>(SummonerArmorTier.class);
    private final Map<SummonerArmorTier, Identifier> textures = new EnumMap<>(SummonerArmorTier.class);

    public ArmorInlayFeatureRenderer(FeatureRendererContext<T, M> context, EntityModelLoader loader) {
        super(context);
        for (SummonerArmorTier tier : SummonerArmorTier.values()) {
            models.put(tier, loader.getModelPart(ArmorInlayModel.layer(tier)));
            textures.put(tier, Identifier.of(BubbleGunMod.MOD_ID,
                    "textures/models/armor/" + tier.id() + "_inlay.png"));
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
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getEquippedStack(slot);
            if (!(stack.getItem() instanceof SummonerArmorItem piece)) {
                continue;
            }
            SummonerArmorTier tier = piece.getTier();
            ModelPart inlays = models.get(tier);
            VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(textures.get(tier)));
            int gemLight = tier == SummonerArmorTier.BUBBLE_KING ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
            switch (slot) {
                case HEAD -> draw(matrices, buffer, gemLight, model.head, inlays, ArmorInlayModel.Surface.HAT_BAND);
                case CHEST -> {
                    draw(matrices, buffer, gemLight, model.body, inlays, ArmorInlayModel.Surface.CHEST);
                    draw(matrices, buffer, gemLight, model.rightArm, inlays, ArmorInlayModel.Surface.RIGHT_ARM);
                    draw(matrices, buffer, gemLight, model.leftArm, inlays, ArmorInlayModel.Surface.LEFT_ARM);
                }
                case LEGS -> {
                    draw(matrices, buffer, gemLight, model.body, inlays, ArmorInlayModel.Surface.BELT);
                    draw(matrices, buffer, gemLight, model.rightLeg, inlays, ArmorInlayModel.Surface.RIGHT_THIGH);
                    draw(matrices, buffer, gemLight, model.leftLeg, inlays, ArmorInlayModel.Surface.LEFT_THIGH);
                }
                case FEET -> {
                    draw(matrices, buffer, gemLight, model.rightLeg, inlays, ArmorInlayModel.Surface.RIGHT_BOOT);
                    draw(matrices, buffer, gemLight, model.leftLeg, inlays, ArmorInlayModel.Surface.LEFT_BOOT);
                }
                case MAINHAND, OFFHAND, BODY -> throw new IllegalStateException("not an armour slot: " + slot);
            }
        }
    }

    /** Draws one group of inlays in the frame of the body part it sits on. */
    private static void draw(MatrixStack matrices, VertexConsumer buffer, int light, ModelPart bodyPart,
                             ModelPart inlays, ArmorInlayModel.Surface surface) {
        if (!bodyPart.visible) {
            return;
        }
        matrices.push();
        bodyPart.rotate(matrices);
        ArmorInlayModel.group(inlays, surface).render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }
}
