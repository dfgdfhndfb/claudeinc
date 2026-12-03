package com.example.bubblegun.client;

import com.example.bubblegun.entity.SoapGrenadeEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the flying grenade as its item that always faces the camera, tumbles around the view axis
 * and rocks a little, so it looks like a real spinning object.
 */
@Environment(EnvType.CLIENT)
public class SoapGrenadeEntityRenderer extends EntityRenderer<SoapGrenadeEntity> {

    private static final float RENDER_SCALE = 1.2f;
    /** How far, in degrees, the grenade rocks away from facing the camera. */
    private static final float WOBBLE_DEGREES = 25.0f;

    private final ItemRenderer itemRenderer;

    public SoapGrenadeEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(SoapGrenadeEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float spin = entity.getSpin(tickDelta);

        matrices.push();
        matrices.translate(0.0f, entity.getHeight() / 2.0f, 0.0f);
        matrices.scale(RENDER_SCALE, RENDER_SCALE, RENDER_SCALE);
        matrices.multiply(this.dispatcher.getRotation());
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(WOBBLE_DEGREES * MathHelper.sin(spin * MathHelper.RADIANS_PER_DEGREE)));
        this.itemRenderer.renderItem(entity.getStack(), ModelTransformationMode.GROUND, light, OverlayTexture.DEFAULT_UV,
                matrices, vertexConsumers, entity.getWorld(), entity.getId());
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(SoapGrenadeEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
