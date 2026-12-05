package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.warrior.weapon.RiftEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws Worldsplitter's rift: a tall lens-shaped cut of white light standing in the air ahead, edged with rainbow
 * glow and facing the wielder, and rainbow cracks zigzagging along the ground from their feet as far as the wave
 * ran, branching here and there. The cut opens at once, then narrows and fades; the cracks spread out with the
 * wave and fade with the cut. The cracks of each rift have their own shape (seeded from its id).
 */
@Environment(EnvType.CLIENT)
public class RiftRenderer extends EntityRenderer<RiftEntity> {

    private static final float CUT_DISTANCE = 3.0f;
    private static final float CUT_HEIGHT = 6.0f;
    private static final float CUT_WIDTH = 1.3f;
    private static final float CUT_BASE = 0.2f;
    private static final int CUT_ROWS = 18;
    private static final float CRACK_STEP = 0.7f;
    private static final float CRACK_WANDER = 0.35f;
    private static final float CRACK_HALF_WIDTH = 0.09f;
    private static final float CRACK_LIFT = 0.03f;
    /** Ticks the cracks take to spread to their full length (with the wave). */
    private static final float SPREAD_TICKS = 12.0f;
    private static final int BRANCHES = 4;

    public RiftRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(RiftEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(RiftEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        float time = entity.age + tickDelta;
        float open = RiftEntity.openness(time);
        if (open <= 0.0f) {
            return;
        }
        double radians = Math.toRadians(entity.getYaw());
        Vector3f forward = new Vector3f((float) -Math.sin(radians), 0.0f, (float) Math.cos(radians));
        Vector3f side = new Vector3f((float) Math.cos(radians), 0.0f, (float) Math.sin(radians));
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        MatrixStack.Entry entry = matrices.peek();
        cut(buffer, entry, forward, side, open, time);
        float spread = Math.min(1.0f, time / SPREAD_TICKS);
        cracks(buffer, entry, entity, forward, side, entity.length() * spread, open);
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    /** The cut: rows of a white core and a wider rainbow glow, widest in the middle, narrowing as it closes. */
    private static void cut(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f forward, Vector3f side,
                            float open, float time) {
        Vector3f center = new Vector3f(forward).mul(CUT_DISTANCE);
        int coreAlpha = Math.round(255 * open);
        int glowAlpha = Math.round(120 * open);
        for (int row = 0; row < CUT_ROWS; row++) {
            float lower = row / (float) CUT_ROWS;
            float upper = (row + 1) / (float) CUT_ROWS;
            float lowerWidth = width(lower) * open;
            float upperWidth = width(upper) * open;
            float lowerY = CUT_BASE + lower * CUT_HEIGHT;
            float upperY = CUT_BASE + upper * CUT_HEIGHT;
            int lowerHue = rainbow(lower + time * 0.02f);
            int upperHue = rainbow(upper + time * 0.02f);
            band(buffer, entry, center, side, lowerY, upperY, lowerWidth * 1.8f, upperWidth * 1.8f, lowerHue,
                    upperHue, glowAlpha);
            band(buffer, entry, center, side, lowerY, upperY, lowerWidth * 0.45f, upperWidth * 0.45f, 0xFFFFFF,
                    0xFFFFFF, coreAlpha);
        }
    }

    /** The cut's half-width at a height (0 bottom .. 1 top): a lens, sharp at both ends. */
    private static float width(float height) {
        return CUT_WIDTH * 0.5f * (float) Math.pow(Math.sin(Math.PI * height), 0.7);
    }

    /** One row of the cut: a horizontal band of the lens between two heights. */
    private static void band(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f center, Vector3f side,
                             float lowerY, float upperY, float lowerHalf, float upperHalf, int lowerColor,
                             int upperColor, int alpha) {
        Vector3f a = new Vector3f(center).add(new Vector3f(side).mul(-lowerHalf)).add(0.0f, lowerY, 0.0f);
        Vector3f b = new Vector3f(center).add(new Vector3f(side).mul(lowerHalf)).add(0.0f, lowerY, 0.0f);
        Vector3f c = new Vector3f(center).add(new Vector3f(side).mul(upperHalf)).add(0.0f, upperY, 0.0f);
        Vector3f d = new Vector3f(center).add(new Vector3f(side).mul(-upperHalf)).add(0.0f, upperY, 0.0f);
        BoxQuads.quad(buffer, entry, a, b, c, d, lowerColor, alpha, upperColor, alpha,
                LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    /**
     * The cracks: one zigzag down the wave's path as far as {@code reach}, and a few short branches off it, all
     * glowing in rainbow colours along their length.
     */
    private static void cracks(VertexConsumer buffer, MatrixStack.Entry entry, RiftEntity entity, Vector3f forward,
                               Vector3f side, float reach, float open) {
        if (reach <= CRACK_STEP) {
            return;
        }
        Random random = Random.create(entity.getId() * 7919L);
        List<Vector3f> spine = new ArrayList<>();
        int steps = MathHelper.ceil(entity.length() / CRACK_STEP);
        for (int i = 0; i <= steps; i++) {
            float along = Math.min(i * CRACK_STEP + 0.5f, entity.length());
            float wander = (random.nextFloat() * 2.0f - 1.0f) * CRACK_WANDER;
            spine.add(new Vector3f(forward).mul(along).add(new Vector3f(side).mul(wander)).add(0.0f, CRACK_LIFT,
                    0.0f));
        }
        int alpha = Math.round(230 * open);
        strip(buffer, entry, spine, reach, alpha, 0.0f);
        for (int branch = 0; branch < BRANCHES; branch++) {
            int from = 2 + random.nextInt(Math.max(1, spine.size() - 4));
            float turn = (random.nextBoolean() ? 1.0f : -1.0f) * (0.6f + random.nextFloat() * 0.4f);
            Vector3f direction = new Vector3f(forward).mul((float) Math.cos(turn))
                    .add(new Vector3f(side).mul((float) Math.sin(turn)));
            List<Vector3f> twig = new ArrayList<>();
            Vector3f point = new Vector3f(spine.get(from));
            twig.add(new Vector3f(point));
            for (int i = 0; i < 3; i++) {
                point.add(new Vector3f(direction).mul(CRACK_STEP * 0.8f))
                        .add(new Vector3f(side).mul((random.nextFloat() * 2.0f - 1.0f) * CRACK_WANDER * 0.5f));
                twig.add(new Vector3f(point));
            }
            float start = from * CRACK_STEP;
            if (start < reach) {
                strip(buffer, entry, twig, reach - start + 0.5f, alpha, branch * 0.23f);
            }
        }
    }

    /** A glowing ribbon lying on the ground along a line of points, drawn only as far as {@code reach} along it. */
    private static void strip(VertexConsumer buffer, MatrixStack.Entry entry, List<Vector3f> points, float reach,
                              int alpha, float hueOffset) {
        float travelled = 0.0f;
        for (int i = 0; i < points.size() - 1 && travelled < reach; i++) {
            Vector3f a = points.get(i);
            Vector3f b = points.get(i + 1);
            Vector3f along = new Vector3f(b).sub(a);
            float length = along.length();
            if (length < 1.0e-4f) {
                continue;
            }
            Vector3f across = new Vector3f(-along.z, 0.0f, along.x).normalize().mul(CRACK_HALF_WIDTH);
            int colorA = rainbow(hueOffset + travelled * 0.08f);
            int colorB = rainbow(hueOffset + (travelled + length) * 0.08f);
            BoxQuads.quad(buffer, entry, new Vector3f(a).add(across), new Vector3f(a).sub(across),
                    new Vector3f(b).sub(across), new Vector3f(b).add(across), colorA, alpha, colorB, alpha,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE);
            travelled += length;
        }
    }

    /** A bright rainbow colour for a hue (any number; wraps round). */
    private static int rainbow(float hue) {
        return MathHelper.hsvToRgb(hue - (float) Math.floor(hue), 0.55f, 1.0f);
    }

    @Override
    public Identifier getTexture(RiftEntity entity) {
        return BubbleShell.TEXTURE;
    }
}
