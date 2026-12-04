package com.example.bubblegun.client.mop;

import com.example.bubblegun.ModItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

/**
 * Carries the mop on the player's back, diagonally with the head above the shoulder, while it sits in the
 * hotbar and neither hand holds it. The fibers still swing with the player's moves.
 */
@Environment(EnvType.CLIENT)
public class MopBackFeatureRenderer
        extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    private static final float BACK_DEPTH = 0.24f;
    private static final float GRIP_DOWN = 0.62f;
    private static final float DIAGONAL_DEGREES = 38.0f;

    private final ItemRenderer itemRenderer;

    public MopBackFeatureRenderer(
            FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context,
            ItemRenderer itemRenderer) {
        super(context);
        this.itemRenderer = itemRenderer;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta,
                       float animationProgress, float headYaw, float headPitch) {
        if (player.isInvisible() || player.getMainHandStack().isOf(ModItems.BUBBLE_MOP)
                || player.getOffHandStack().isOf(ModItems.BUBBLE_MOP)) {
            return;
        }
        ItemStack mop = hotbarMop(player.getInventory());
        if (mop.isEmpty()) {
            return;
        }
        matrices.push();
        getContextModel().body.rotate(matrices);
        matrices.translate(0.0f, GRIP_DOWN, BACK_DEPTH);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(DIAGONAL_DEGREES));
        // The pole runs along -z; turn it to point up (model y points down).
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0f));
        MopItemRenderer.HOLDER.set(player);
        try {
            itemRenderer.renderItem(mop, ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV, matrices,
                    vertexConsumers, player.getWorld(), player.getId());
        } finally {
            MopItemRenderer.HOLDER.remove();
        }
        matrices.pop();
    }

    private static ItemStack hotbarMop(PlayerInventory inventory) {
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isOf(ModItems.BUBBLE_MOP)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
