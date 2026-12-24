package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.fx.render.FxFrame;
import com.example.bubblegun.client.warrior.WarriorWeaponRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * An item drawn with a Bedrock model, in every place an item is shown: in the hands in first and third person, in
 * the inventory and in an item frame, on the ground. The item's model JSON should have {@code builtin/entity} as
 * its parent and say in its {@code display} how big the item is in each place, as for any item drawn in code;
 * a different model can stand in for the inventory and frames (a coiled whip, say).
 *
 * <p>Held items are animated with their holder's state ({@link GeoStates}), so springs answer the holder's moves;
 * items shown elsewhere stand in their rest pose. The model's origin is the bottom middle of the item's block
 * space, like a creature standing in it. While the world is drawn, the bones the animator names
 * ({@link GeoArmorRenderer.Animator#anchors}) of an item held in third person are recorded where they were drawn,
 * for effects to hang on.
 */
@Environment(EnvType.CLIENT)
public final class GeoItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    private static final float PIXEL = 1.0f / 16.0f;
    /** Ground level of a model in model pixels (24 = the ground), lifted to the item block's floor. */
    private static final float GROUND = 24.0f * PIXEL;

    /** Records anchored bones of the held item being drawn as world positions. */
    private static final class AnchorSink implements GeoRenderer.Anchors {
        private Set<String> wanted = Set.of();
        @Nullable
        private Entity holder;
        private Vec3d camera = Vec3d.ZERO;

        @Override
        public boolean wants(String bone) {
            return wanted.contains(bone);
        }

        @Override
        public void anchor(String bone, float x, float y, float z) {
            if (holder != null) {
                FxAnchors.record(holder, bone, camera.x + x, camera.y + y, camera.z + z);
            }
        }
    }

    private final AnchorSink sink = new AnchorSink();
    private final Map<GeoModel, GeoPose> stillPoses = new WeakHashMap<>();
    private final Identifier modelId;
    private final Identifier texture;
    @Nullable
    private final Identifier iconModelId;
    @Nullable
    private final GeoArmorRenderer.Animator animator;

    /**
     * @param modelId     the model for the hands and the ground
     * @param texture     its texture
     * @param iconModelId a model for the inventory and item frames, or null to use the same one
     * @param animator    sets up a held item's animations, or null for none
     */
    public GeoItemRenderer(Identifier modelId, Identifier texture, @Nullable Identifier iconModelId,
                           @Nullable GeoArmorRenderer.Animator animator) {
        this.modelId = modelId;
        this.texture = texture;
        this.iconModelId = iconModelId;
        this.animator = animator;
    }

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light, int overlay) {
        boolean icon = mode == ModelTransformationMode.GUI || mode == ModelTransformationMode.FIXED;
        Identifier id = icon && iconModelId != null ? iconModelId : modelId;
        GeoModel model = GeoResources.model(id);
        Identifier skin = GeoResources.loaded(id) ? texture : MissingSprite.getMissingSpriteId();
        GeoPose pose = null;
        Entity holder = holder(mode);
        if (!icon && holder instanceof LivingEntity living && animator != null) {
            GeoStates.State state = GeoStates.of(living, model);
            animator.animate(state, living, stack);
            pose = state.pose(MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true));
            animator.adjust(pose, model, living, stack);
        } else if (animator != null) {
            pose = stillPose(model);
            animator.still(pose, model, stack);
        }
        GeoRenderer.Detail detail = GeoRenderer.Detail.FULL;
        if (pose != null && animator != null && !mode.isFirstPerson() && FxFrame.inWorld()) {
            Set<String> wanted = animator.anchors(stack);
            if (!wanted.isEmpty()) {
                sink.wanted = wanted;
                sink.holder = holder;
                sink.camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
                detail = new GeoRenderer.Detail(0.0f, false, false, sink);
            }
        }
        matrices.push();
        // Model space has y down and its ground at 24 pixels: stand it on the floor of the item's block space.
        matrices.translate(0.5f, GROUND, 0.5f);
        matrices.scale(1.0f, -1.0f, -1.0f);
        GeoRenderer.render(model, pose, skin, null, matrices, consumers, light, overlay, 0xFFFFFFFF, detail);
        matrices.pop();
        sink.holder = null;
    }

    /** A pose at rest for an item nobody animates, one per model, reused frame to frame. */
    private GeoPose stillPose(GeoModel model) {
        GeoPose pose = stillPoses.get(model);
        if (pose == null || pose.size() != model.boneCount()) {
            pose = new GeoPose(model.boneCount());
            stillPoses.put(model, pose);
        }
        pose.reset();
        return pose;
    }

    /** Who holds the item being drawn in a hand, if known. */
    @Nullable
    private static Entity holder(ModelTransformationMode mode) {
        if (mode.isFirstPerson()) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            return player;
        }
        if (mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) {
            return WarriorWeaponRenderer.HOLDER.get();
        }
        return null;
    }
}
