package com.example.bubblegun.client.geo;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Function;

/**
 * Armour drawn with a Bedrock model, through Fabric's {@link ArmorRenderer}: the model's root bones named after
 * the wearer's body parts ({@code head}, {@code body}, {@code right_arm}, {@code left_arm}, {@code right_leg},
 * {@code left_leg}; Blockbench's {@code armorHead} and {@code bipedHead} spellings too) hang on those parts, so the
 * armour follows every pose the wearer's model takes (sneaking, swimming, flying with an elytra, riding). A piece
 * shows only the bones of its own slot (a helmet the head's). Root bones with other names hang at the model's
 * origin.
 *
 * <p>Optionally the piece's own armour layer is drawn under the model ({@link VanillaArmorLayer}). Each wearer has
 * its own animation state ({@link GeoStates}); an {@link Animator} sets it up every frame.
 */
@Environment(EnvType.CLIENT)
public final class GeoArmorRenderer implements ArmorRenderer {

    /** Sets up a wearer's animations and adjusts the pose before it is drawn. */
    public interface Animator {
        /** Sets the parameters and plays the animations for this frame (called before posing). */
        void animate(GeoStates.State state, LivingEntity wearer, ItemStack stack);

        /** Changes the pose after the animations and springs (sizes, hidden bones); does nothing by default. */
        default void adjust(GeoPose pose, GeoModel model, LivingEntity wearer, ItemStack stack) {
        }
    }

    private final Identifier modelId;
    private final Function<ItemStack, Identifier> texture;
    private final Animator animator;
    private final boolean drawsArmorLayer;

    /**
     * @param modelId         the model ({@code bubblegun:bubble_hat} for {@code geo/bubble_hat.geo.json})
     * @param texture         the texture to draw a piece with
     * @param animator        sets up the animations
     * @param drawsArmorLayer whether the piece's own armour layer is drawn under the model
     */
    public GeoArmorRenderer(Identifier modelId, Function<ItemStack, Identifier> texture, Animator animator,
                            boolean drawsArmorLayer) {
        this.modelId = modelId;
        this.texture = texture;
        this.animator = animator;
        this.drawsArmorLayer = drawsArmorLayer;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, ItemStack stack, LivingEntity entity,
                       EquipmentSlot slot, int light, BipedEntityModel<LivingEntity> contextModel) {
        if (drawsArmorLayer) {
            VanillaArmorLayer.render(matrices, consumers, stack, slot, light, contextModel);
        }
        if (entity.isInvisible()) {
            return;
        }
        GeoModel model = GeoResources.model(modelId);
        Identifier skin = GeoResources.loaded(modelId) ? texture.apply(stack) : MissingSprite.getMissingSpriteId();
        GeoStates.State state = GeoStates.of(entity, model);
        animator.animate(state, entity, stack);
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        GeoPose pose = state.pose(tickDelta);
        animator.adjust(pose, model, entity, stack);
        // Like the game's armour, it does not flash red when the wearer is hurt.
        GeoRenderer.render(model, pose, skin, new BodyAttachment(contextModel, slot), matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
    }

    /** Hangs root bones on the wearer's body parts and shows only those of the piece's slot. */
    private record BodyAttachment(BipedEntityModel<LivingEntity> wearer, EquipmentSlot slot)
            implements GeoRenderer.Attachment {

        @Override
        public boolean attach(GeoBone bone, MatrixStack matrices) {
            ModelPart part = part(bone.name());
            if (part == null) {
                return false;
            }
            part.rotate(matrices);
            return true;
        }

        @Override
        public boolean draws(GeoBone bone) {
            ModelPart part = part(bone.name());
            if (part == null) {
                return true;
            }
            if (!part.visible) {
                return false;
            }
            return switch (slot) {
                case HEAD -> part == wearer.head;
                case CHEST -> part == wearer.body || part == wearer.rightArm || part == wearer.leftArm;
                case LEGS -> part == wearer.body || part == wearer.rightLeg || part == wearer.leftLeg;
                case FEET -> part == wearer.rightLeg || part == wearer.leftLeg;
                default -> false;
            };
        }

        /** The wearer's part a bone of the root is named after, or null. */
        @Nullable
        private ModelPart part(String boneName) {
            String name = boneName.toLowerCase(Locale.ROOT).replace("_", "");
            if (name.startsWith("armor")) {
                name = name.substring("armor".length());
            } else if (name.startsWith("biped")) {
                name = name.substring("biped".length());
            }
            return switch (name) {
                case "head", "helmet" -> wearer.head;
                case "body", "chest", "torso" -> wearer.body;
                case "rightarm" -> wearer.rightArm;
                case "leftarm" -> wearer.leftArm;
                case "rightleg", "rightboot" -> wearer.rightLeg;
                case "leftleg", "leftboot" -> wearer.leftLeg;
                default -> null;
            };
        }
    }
}
