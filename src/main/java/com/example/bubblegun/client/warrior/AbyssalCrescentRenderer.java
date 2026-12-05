package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.warrior.weapon.AbyssalCrescentEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

/**
 * Draws the Abyssal Crescent: a curved blade of light, a bright turquoise edge fading into a rainbow film behind
 * it, thick in the middle and thin at the tips, flickering slightly. Drawn as a ribbon of quads full bright.
 */
@Environment(EnvType.CLIENT)
public class AbyssalCrescentRenderer extends EntityRenderer<AbyssalCrescentEntity> {

    private static final int SEGMENTS = 16;
    private static final float CURVE = 0.55f;
    private static final float THICKNESS = 0.5f;
    private static final int[] EDGE = {150, 255, 245};

    public AbyssalCrescentRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(AbyssalCrescentEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(AbyssalCrescentEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-entity.getYaw()));
        float time = (entity.age + tickDelta) / 20.0f;
        float half = entity.crescentWidth() / 2.0f;
        float fadeIn = MathHelper.clamp((entity.age + tickDelta) / 3.0f, 0.0f, 1.0f);
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        for (int i = 0; i < SEGMENTS; i++) {
            float a = i / (float) SEGMENTS * 2.0f - 1.0f;
            float b = (i + 1) / (float) SEGMENTS * 2.0f - 1.0f;
            // The crescent bows forward in the middle; the back edge trails behind more in the middle too.
            float frontA = (1.0f - a * a) * CURVE;
            float frontB = (1.0f - b * b) * CURVE;
            float thickA = THICKNESS * (1.0f - a * a);
            float thickB = THICKNESS * (1.0f - b * b);
            int[] tail = rainbow(time + i * 0.05f);
            int alphaEdge = Math.round(230 * fadeIn);
            int alphaTail = Math.round(60 * fadeIn);
            quad(buffer, matrix, a * half, frontA, b * half, frontB, frontB - thickB, frontA - thickA,
                    EDGE, tail, alphaEdge, alphaTail);
        }
        matrices.pop();
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    /** One segment: front edge from (xa, za) to (xb, zb), back edge at zbBack and zaBack; z forward. */
    private static void quad(VertexConsumer buffer, Matrix4f matrix, float xa, float za, float xb, float zb,
                             float zbBack, float zaBack, int[] edge, int[] tail, int alphaEdge, int alphaTail) {
        int light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        vertex(buffer, matrix, xa, za, edge, alphaEdge, light);
        vertex(buffer, matrix, xb, zb, edge, alphaEdge, light);
        vertex(buffer, matrix, xb, zbBack, tail, alphaTail, light);
        vertex(buffer, matrix, xa, zaBack, tail, alphaTail, light);
        // The other side, so it shows from below too.
        vertex(buffer, matrix, xa, zaBack, tail, alphaTail, light);
        vertex(buffer, matrix, xb, zbBack, tail, alphaTail, light);
        vertex(buffer, matrix, xb, zb, edge, alphaEdge, light);
        vertex(buffer, matrix, xa, za, edge, alphaEdge, light);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, float x, float z, int[] color, int alpha,
                               int light) {
        buffer.vertex(matrix, x, 0.0f, z)
                .color(color[0], color[1], color[2], alpha)
                .texture(0.5f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(0.0f, 1.0f, 0.0f);
    }

    private static int[] rainbow(float hue) {
        int rgb = MathHelper.hsvToRgb(MathHelper.fractionalPart(hue), 0.5f, 1.0f);
        return new int[] {(rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF};
    }

    @Override
    public Identifier getTexture(AbyssalCrescentEntity entity) {
        return BubbleShell.TEXTURE;
    }
}
