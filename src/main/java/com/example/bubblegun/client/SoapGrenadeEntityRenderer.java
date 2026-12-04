package com.example.bubblegun.client;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.GrenadeMotion;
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
 * Draws the flying grenade as its 3D item model, tumbling end over end in the direction it flies
 * and rocking a little from side to side, like a real thrown grenade.
 */
@Environment(EnvType.CLIENT)
public class SoapGrenadeEntityRenderer extends EntityRenderer<SoapGrenadeEntity> {

    /** The model is about half a block wide at scale 1; this makes it match the grenade's hitbox. */
    private static final float RENDER_SCALE = 0.7f;
    private static final int GRENADE = GrenadeMotion.RIG.part("grenade");

    private final ItemRenderer itemRenderer;
    private final Pose pose = new Pose(GrenadeMotion.RIG);

    public SoapGrenadeEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(SoapGrenadeEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float flightYaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevYaw, entity.getYaw());
        GrenadeMotion.pose(flightYaw, entity.getSpin(tickDelta), pose);

        matrices.push();
        matrices.translate(0.0f, entity.getHeight() / 2.0f, 0.0f);
        // Face the flight direction (the game keeps a projectile's yaw along its velocity), then tumble forward.
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(pose.get(GRENADE, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(GRENADE, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(pose.get(GRENADE, Channel.ROLL)));
        matrices.scale(RENDER_SCALE, RENDER_SCALE, RENDER_SCALE);
        this.itemRenderer.renderItem(entity.getStack(), ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV,
                matrices, vertexConsumers, entity.getWorld(), entity.getId());
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(SoapGrenadeEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
