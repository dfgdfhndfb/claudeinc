package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxFrame;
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
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;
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

        /**
         * Poses an item nobody animates (in the inventory, a frame, on the ground): {@code pose} starts at rest and
         * may hide bones that are only shown by animations. Does nothing by default.
         */
        default void still(GeoPose pose, GeoModel model, ItemStack stack) {
        }

        /**
         * The bones whose drawn positions are recorded for effects to hang on ({@code BubbleFX.attachAura} with a
         * bone); none by default.
         */
        default Set<String> anchors(ItemStack stack) {
            return Set.of();
        }
    }

    /** Records anchored bones of the wearer being drawn as world positions (only while the world is drawn). */
    private static final class AnchorSink implements GeoRenderer.Anchors {
        private Set<String> wanted = Set.of();
        private @Nullable LivingEntity wearer;
        private double cameraX;
        private double cameraY;
        private double cameraZ;

        @Override
        public boolean wants(String bone) {
            return wanted.contains(bone);
        }

        @Override
        public void anchor(String bone, float x, float y, float z) {
            if (wearer != null) {
                FxAnchors.record(wearer, bone, cameraX + x, cameraY + y, cameraZ + z);
            }
        }
    }

    private final AnchorSink sink = new AnchorSink();

    private final Function<ItemStack, Identifier> modelId;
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
        this(stack -> modelId, texture, animator, drawsArmorLayer);
    }

    /**
     * Armour whose model depends on the piece (one model per set and slot, say).
     *
     * @param modelId         the model to draw a piece with
     * @param texture         the texture to draw a piece with
     * @param animator        sets up the animations
     * @param drawsArmorLayer whether the piece's own armour layer is drawn under the model
     */
    public GeoArmorRenderer(Function<ItemStack, Identifier> modelId, Function<ItemStack, Identifier> texture,
                            Animator animator, boolean drawsArmorLayer) {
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
        Identifier id = modelId.apply(stack);
        GeoModel model = GeoResources.model(id);
        Identifier skin = GeoResources.loaded(id) ? texture.apply(stack) : MissingSprite.getMissingSpriteId();
        GeoStates.State state = GeoStates.of(entity, model);
        animator.animate(state, entity, stack);
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        GeoPose pose = state.pose(tickDelta);
        animator.adjust(pose, model, entity, stack);
        MinecraftClient client = MinecraftClient.getInstance();
        boolean world = FxFrame.inWorld();
        float distance = 0.0f;
        GeoRenderer.Anchors anchors = null;
        if (world) {
            Vec3d camera = client.gameRenderer.getCamera().getPos();
            distance = (float) Math.sqrt(entity.squaredDistanceTo(camera));
            Set<String> wanted = animator.anchors(stack);
            if (!wanted.isEmpty()) {
                sink.wanted = wanted;
                sink.wearer = entity;
                sink.cameraX = camera.x;
                sink.cameraY = camera.y;
                sink.cameraZ = camera.z;
                anchors = sink;
            }
        }
        GeoRenderer.Detail detail = new GeoRenderer.Detail(distance, stack.hasGlint(),
                world && FxEngine.get().settings().bloom(), anchors);
        // Like the game's armour, it does not flash red when the wearer is hurt.
        GeoRenderer.render(model, pose, skin, new BodyAttachment(contextModel, slot), matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, detail);
        sink.wearer = null;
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
