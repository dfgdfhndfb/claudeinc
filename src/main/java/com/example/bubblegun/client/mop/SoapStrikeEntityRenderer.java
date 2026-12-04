package com.example.bubblegun.client.mop;

import com.example.bubblegun.client.blower.BlownBubbleEntityRenderer;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.mop.SoapStrikeEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Draws the Soap Strike bubble: a bright, trembling, stretched bubble in flight, and on impact the same burst as
 * a blown bubble's pop (shreds, flash, shock wave, rays, sparkles), scaled to the strike's charge.
 */
@Environment(EnvType.CLIENT)
public class SoapStrikeEntityRenderer extends EntityRenderer<SoapStrikeEntity> {

    public SoapStrikeEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public Identifier getTexture(SoapStrikeEntity entity) {
        return BubbleShell.TEXTURE;
    }

    @Override
    public boolean shouldRender(SoapStrikeEntity entity, Frustum frustum, double x,
                                double y, double z) {
        Box box = entity.getBoundingBox().expand(entity.visualRadius() * 3.0 + 1.0);
        return frustum.isVisible(box);
    }

    @Override
    public void render(SoapStrikeEntity strike, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float radius = strike.visualRadius();
        Camera camera = dispatcher.camera;
        Vec3d center = strike.getLerpedPos(tickDelta).add(0.0, strike.getHeight() / 2.0, 0.0);
        Vector3f cameraLocal = camera.getPos().subtract(center).toVector3f();
        Vector3f sky = strike.getWorld() instanceof ClientWorld world
                ? world.getSkyColor(camera.getPos(), tickDelta).toVector3f()
                : new Vector3f(0.6f, 0.75f, 1.0f);
        float time = (strike.age + tickDelta) / 20.0f;
        float shimmer = strike.getShimmer() + 1.0f;
        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        int filmLight = BlownBubbleEntityRenderer.brighten(light);

        matrices.push();
        matrices.translate(0.0f, strike.getHeight() / 2.0f, 0.0f);
        MatrixStack.Entry entry = matrices.peek();
        float pop = strike.popProgress(tickDelta);
        if (pop < 0.0f) {
            Vec3d velocity = strike.getVelocity();
            double speed = velocity.length();
            Vector3f direction = speed > 1.0E-4 ? velocity.multiply(1.0 / speed).toVector3f()
                    : new Vector3f(0.0f, 1.0f, 0.0f);
            BubbleShell.Shape shape = new BubbleShell.Shape(radius, 0.0f, direction, (float) Math.min(0.3, speed * 0.3),
                    direction, 0.0f);
            BubbleShell.Look look = new BubbleShell.Look(time, 0.05f, 0.04f, shimmer, 1.2f, sky, 0.0f, false);
            BubbleShell.sphere(entry, buffer, LightmapTextureManager.MAX_LIGHT_COORDINATE, cameraLocal, shape, look,
                    BubbleShell.detailFor(radius), 0.0f, strike.getId());
        } else {
            BlownBubbleEntityRenderer.drawBurst(entry, buffer, cameraLocal, camera, radius * 1.5f, pop, time,
                    shimmer + 1.0f, sky, filmLight, strike.getId());
        }
        matrices.pop();
        super.render(strike, yaw, tickDelta, matrices, vertexConsumers, light);
    }
}
