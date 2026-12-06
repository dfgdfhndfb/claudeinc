package com.example.bubblegun.client.geo;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.ItemStack;
import net.minecraft.item.trim.ArmorTrim;
import net.minecraft.registry.entry.RegistryEntry;
import org.jetbrains.annotations.Nullable;

/**
 * The game's own armour layer of a piece, drawn the way the game draws it (its texture on the armour model, its
 * trim and its enchantment glint), for armour renderers that add a Bedrock model on top rather than replace the
 * piece. Fabric's armour renderers take over the whole piece, so this puts the game's part back.
 */
@Environment(EnvType.CLIENT)
public final class VanillaArmorLayer {

    @Nullable
    private static BipedEntityModel<LivingEntity> outer;
    @Nullable
    private static BipedEntityModel<LivingEntity> inner;
    private static int generation = -1;

    private VanillaArmorLayer() {
    }

    /**
     * Draws the piece's armour layer, posed like the wearer.
     *
     * @param contextModel the wearer's model, whose pose the armour copies
     */
    public static void render(MatrixStack matrices, VertexConsumerProvider consumers, ItemStack stack,
                              EquipmentSlot slot, int light, BipedEntityModel<LivingEntity> contextModel) {
        if (!(stack.getItem() instanceof ArmorItem armor)) {
            return;
        }
        boolean legs = slot == EquipmentSlot.LEGS;
        BipedEntityModel<LivingEntity> model = model(legs);
        contextModel.copyBipedStateTo(model);
        model.setVisible(false);
        switch (slot) {
            case HEAD -> {
                model.head.visible = true;
                model.hat.visible = true;
            }
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case LEGS -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            case FEET -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> {
                return;
            }
        }
        RegistryEntry<ArmorMaterial> material = armor.getMaterial();
        for (ArmorMaterial.Layer layer : material.value().layers()) {
            VertexConsumer buffer = ItemRenderer.getArmorGlintConsumer(consumers,
                    RenderLayer.getArmorCutoutNoCull(layer.getTexture(legs)), stack.hasGlint());
            model.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        }
        ArmorTrim trim = stack.get(DataComponentTypes.TRIM);
        if (trim != null) {
            Sprite sprite = MinecraftClient.getInstance().getBakedModelManager()
                    .getAtlas(TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE)
                    .getSprite(legs ? trim.getLeggingsModelId(material) : trim.getGenericModelId(material));
            VertexConsumer buffer = sprite.getTextureSpecificVertexConsumer(consumers.getBuffer(
                    TexturedRenderLayers.getArmorTrims(trim.getPattern().value().decal())));
            model.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        }
    }

    /** The game's armour model (inner for leggings, outer otherwise), made again after resources reload. */
    private static BipedEntityModel<LivingEntity> model(boolean legs) {
        if (outer == null || inner == null || generation != GeoResources.generation()) {
            MinecraftClient client = MinecraftClient.getInstance();
            outer = new BipedEntityModel<>(client.getEntityModelLoader().getModelPart(
                    EntityModelLayers.PLAYER_OUTER_ARMOR));
            inner = new BipedEntityModel<>(client.getEntityModelLoader().getModelPart(
                    EntityModelLayers.PLAYER_INNER_ARMOR));
            generation = GeoResources.generation();
        }
        return legs ? inner : outer;
    }
}
