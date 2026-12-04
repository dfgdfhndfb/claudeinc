package com.example.bubblegun.client.blower;

import com.example.bubblegun.blower.BlowerConfig;
import com.example.bubblegun.blower.BlowerMath;
import com.example.bubblegun.blower.BlownBubbleEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/**
 * Draws a free bubble through its whole life:
 *
 * <ol>
 *   <li>tearing off the ring: stretched towards the blower, joined by a film neck that thins to a thread and
 *       snaps, then jiggling back to round;</li>
 *   <li>floating: wobbling, stretched a little along its motion;</li>
 *   <li>the omen of the pop: shivering harder, colours flaring, the glint jumping, the sphere squeezing;</li>
 *   <li>the burst and fade: a cluster of little cartoon bubbles flying out, drifting up and popping one after
 *       another.</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public class BlownBubbleEntityRenderer extends EntityRenderer<BlownBubbleEntity> {

    private static final float SETTLE_TICKS = 20.0f;
    /** Little bubbles of a burst: a few always, more per block of radius, never more than the maximum. */
    private static final int CLUSTER_BASE = 14;
    private static final int CLUSTER_PER_BLOCK = 40;
    private static final int MAX_CLUSTER = 72;
    private static final float MIN_CLUSTER_RADIUS = 0.04f;
    private static final int CLUSTER_DETAIL = 6;

    public BlownBubbleEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public Identifier getTexture(BlownBubbleEntity entity) {
        return BubbleShell.TEXTURE;
    }

    @Override
    public void render(BlownBubbleEntity bubble, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        float radius = bubble.getRadius();
        Camera camera = dispatcher.camera;
        Vec3d center = bubble.getLerpedPos(tickDelta).add(0.0, radius, 0.0);
        Vector3f cameraLocal = camera.getPos().subtract(center).toVector3f();
        float time = (bubble.age + tickDelta) / 20.0f;
        float shimmer = bubble.getShimmer();
        Vector3f sky = bubble.getWorld() instanceof ClientWorld world
                ? world.getSkyColor(camera.getPos(), tickDelta).toVector3f()
                : new Vector3f(0.6f, 0.75f, 1.0f);
        int filmLight = brighten(light);
        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        int seed = bubble.getId();

        matrices.push();
        matrices.translate(0.0f, radius, 0.0f);
        MatrixStack.Entry entry = matrices.peek();
        float pop = bubble.popProgress(tickDelta);
        if (pop < 0.0f) {
            drawFloating(bubble, entry, buffer, filmLight, cameraLocal, center, radius, time, shimmer, sky, tickDelta);
        } else if (pop < BlownBubbleEntity.OMEN_TICKS) {
            float omen = pop / BlownBubbleEntity.OMEN_TICKS;
            BubbleShell.Look look = new BubbleShell.Look(time, 0.03f, 0.03f + 0.08f * omen, shimmer + 1.5f * omen,
                    1.0f + 0.3f * omen, sky, 0.6f * omen * MathHelper.sin(pop * 7.0f), false);
            BubbleShell.Shape shape = BubbleShell.Shape.round(radius * (1.0f - 0.12f * omen));
            BubbleShell.sphere(entry, buffer, filmLight, cameraLocal, shape, look, BubbleShell.detailFor(radius),
                    0.0f, seed);
        } else {
            drawBurst(entry, buffer, cameraLocal, radius, pop - BlownBubbleEntity.OMEN_TICKS, time, shimmer,
                    sky, filmLight, seed);
        }
        matrices.pop();
        super.render(bubble, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private void drawFloating(BlownBubbleEntity bubble, MatrixStack.Entry entry, VertexConsumer buffer, int light,
                              Vector3f camera, Vec3d center, float radius, float time, float shimmer, Vector3f sky,
                              float tickDelta) {
        float age = bubble.age + tickDelta;
        float detach = Math.min(1.0f, age / BlownBubbleEntity.DETACH_TICKS);
        float settle = Math.max(0.0f, 1.0f - age / SETTLE_TICKS);
        double size = MathHelper.clamp(radius / BlowerConfig.get().maxRadius(), 0.0, 1.0);

        Vec3d velocity = bubble.getVelocity();
        double speed = velocity.length();
        Vector3f motionDirection = speed > 1.0E-4 ? velocity.multiply(1.0 / speed).toVector3f()
                : new Vector3f(0.0f, 1.0f, 0.0f);
        float motion = (float) Math.min(0.25, speed * 2.5);

        PlayerEntity owner = bubble.getOwner();
        Vector3f pullDirection = new Vector3f(0.0f, -1.0f, 0.0f);
        Vector3f ring = null;
        if (owner != null && detach < 1.0f) {
            ring = BlowerMath.mouth(owner, tickDelta).subtract(center).toVector3f();
            if (ring.lengthSquared() > 1.0E-6f) {
                pullDirection = new Vector3f(ring).normalize();
            }
        }
        float pull = ring == null ? 0.0f : 0.35f * (1.0f - detach) * (1.0f - detach);
        BubbleShell.Shape shape = new BubbleShell.Shape(radius, 0.0f, motionDirection, motion, pullDirection, pull);
        float wobble = 0.025f + 0.015f * (float) size + 0.08f * settle * settle;
        BubbleShell.Look look = new BubbleShell.Look(time, wobble, 0.0f, shimmer, 1.0f, sky, 0.0f, false);
        BubbleShell.sphere(entry, buffer, light, camera, shape, look, BubbleShell.detailFor(radius), 0.0f,
                bubble.getId());
        if (ring != null) {
            // The neck thins to a thread in the middle and snaps when the tear-off is done.
            Vector3f surface = new Vector3f(pullDirection).mul(radius * (1.0f + pull));
            BubbleShell.Look neckLook = new BubbleShell.Look(time, 0.0f, 0.0f, shimmer, 0.9f, sky, 0.0f, false);
            BubbleShell.neck(entry, buffer, light, camera, ring, surface, radius * 0.22f * (1.0f - 0.6f * detach),
                    Math.min(0.95f, detach * 1.1f), neckLook);
        }
    }

    /**
     * The burst of a pop, shared with the Soap Strike bubble: the bubble breaks into a cluster of little cartoon
     * bubbles that fly out in every direction at different speeds, drift upwards, wobble and pop one after
     * another, the last ones by the end of the fade. Bigger bubbles (and the rainbow amulet) give more of them.
     *
     * @param sinceBurst ticks since the burst
     */
    public static void drawBurst(MatrixStack.Entry entry, VertexConsumer buffer, Vector3f cameraLocal, float radius,
                                 float sinceBurst, float time, float shimmer, Vector3f sky, int light,
                                 int seed) {
        float progress = sinceBurst / BlownBubbleEntity.FADE_TICKS;
        if (progress >= 1.0f) {
            return;
        }
        int count = Math.min(MAX_CLUSTER, CLUSTER_BASE + Math.round(radius * CLUSTER_PER_BLOCK * (1.0f + 0.3f * shimmer)));
        for (int i = 0; i < count; i++) {
            int hash = BubbleShell.hash(i, 3, seed);
            float speed = 0.5f + 1.2f * (hash & 0xFF) / 255.0f;
            float popAt = 0.4f + 0.6f * ((hash >>> 8) & 0xFF) / 255.0f;
            if (progress >= popAt) {
                continue;
            }
            float life = progress / popAt;
            float out = 1.0f - (1.0f - life) * (1.0f - life);
            Vector3f center = BubbleShell.spread(i, count, seed).mul(radius * (0.3f + 1.4f * speed * out))
                    .add(0.0f, (0.3f + 0.25f * radius) * life * life, 0.0f);
            float size = Math.max(MIN_CLUSTER_RADIUS,
                    radius * (0.12f + 0.16f * ((hash >>> 16) & 0xFF) / 255.0f) * (1.0f - 0.3f * life));
            // Each little bubble shivers just before it pops.
            float tremble = life > 0.85f ? 0.12f : 0.0f;
            BubbleShell.Look look = new BubbleShell.Look(time + i, 0.05f, tremble, shimmer, 1.0f, sky, 0.0f, false);
            BubbleShell.sphere(entry, buffer, light, cameraLocal, center, BubbleShell.Shape.round(size), look,
                    CLUSTER_DETAIL, 0.0f, seed + i);
        }
    }

    /** Film catches light: never quite as dark as its surroundings. */
    public static int brighten(int light) {
        int block = Math.max(LightmapTextureManager.getBlockLightCoordinates(light), 6);
        return LightmapTextureManager.pack(block, LightmapTextureManager.getSkyLightCoordinates(light));
    }
}
