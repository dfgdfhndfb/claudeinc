package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.visual.TrailFx;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.WeaponVisuals;
import com.example.bubblegun.warrior.weapon.ChakramEntity;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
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
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Draws a Royal Chakram in flight: its own model ({@code royal_chakrams} or the off hand's
 * {@code royal_chakrams_off}) lying almost flat, tilted into its flight and spinning fast around its centre, with a
 * glowing ribbon trailing behind it, gold fading to turquoise (in orbit the ribbons draw the glowing circles).
 */
@Environment(EnvType.CLIENT)
public class ChakramRenderer extends EntityRenderer<ChakramEntity> {

    /** Distance of the disc's centre from the model's grip, in pixels. */
    public static final float DISC_CENTER = 4.5f;
    private static final float PIXEL = 1.0f / 16.0f;
    private static final float SPIN_PER_TICK = 0.95f;
    private static final float TILT = 0.3f;
    private static final int TRAIL_POINTS = 14;
    private static final long TRAIL_NANOS = 450_000_000L;
    private static final long STALE_NANOS = 3_000_000_000L;
    private static final float TRAIL_HALF_WIDTH = 0.22f;
    private static final double SHED_SPEED_SQUARED = 0.04;
    private static final int GOLD = 0xFFD76A;
    private static final int TURQUOISE = 0x40E8D8;

    private record TrailPoint(Vec3d position, long nanos) {
    }

    private final Map<Integer, Deque<TrailPoint>> trails = new HashMap<>();

    public ChakramRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ChakramEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ChakramEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        Vec3d position = entity.getLerpedPos(tickDelta);
        Vec3d velocity = entity.getVelocity();
        float heading = velocity.horizontalLengthSquared() > 1.0e-4
                ? (float) Math.atan2(velocity.x, velocity.z) : 0.0f;
        float time = entity.age + tickDelta;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(heading));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(TILT));
        // The model's disc stands in its y-z plane: lay it flat, then spin it about its own centre.
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation((float) (Math.PI / 2.0)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(time * SPIN_PER_TICK));
        matrices.translate(0.0f, 0.0f, DISC_CENTER * PIXEL);
        WarriorModels.draw(entity.offHand() ? "royal_chakrams_off" : "royal_chakrams", matrices, consumers, light,
                OverlayTexture.DEFAULT_UV);
        matrices.pop();
        if (VisualConfig.get().trails()) {
            trail(entity, position, matrices, consumers);
            if (velocity.lengthSquared() > SHED_SPEED_SQUARED) {
                TrailFx.emit(TrailFx.Source.CHAKRAM, entity.getId(), position.x, position.y, position.z,
                        WeaponVisuals.of(WarriorWeapons.ROYAL_CHAKRAMS));
            }
        }
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    /** The glowing ribbon behind the chakram, from where it was in the last half second. */
    private void trail(ChakramEntity entity, Vec3d position, MatrixStack matrices,
                       VertexConsumerProvider consumers) {
        long now = System.nanoTime();
        Deque<TrailPoint> points = trails.computeIfAbsent(entity.getId(), id -> new ArrayDeque<>());
        TrailPoint last = points.peekLast();
        if (last == null || last.position().squaredDistanceTo(position) > 0.01) {
            points.addLast(new TrailPoint(position, now));
        }
        while (points.size() > TRAIL_POINTS || !points.isEmpty() && now - points.peekFirst().nanos() > TRAIL_NANOS) {
            points.removeFirst();
        }
        trails.values().removeIf(deque -> deque.isEmpty() || now - deque.peekLast().nanos() > STALE_NANOS);
        if (points.size() < 2) {
            return;
        }
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityTranslucent(BubbleShell.TEXTURE));
        MatrixStack.Entry entry = matrices.peek();
        Iterator<TrailPoint> iterator = points.iterator();
        TrailPoint previous = iterator.next();
        int index = 0;
        int count = points.size();
        while (iterator.hasNext()) {
            TrailPoint next = iterator.next();
            float older = index / (float) count;
            float newer = (index + 1) / (float) count;
            Vector3f[] from = edges(previous.position(), next.position(), position, previous.position());
            Vector3f[] to = edges(previous.position(), next.position(), position, next.position());
            BoxQuads.quad(buffer, entry, from[0], from[1], to[1], to[0], mix(older), Math.round(200 * older),
                    mix(newer), Math.round(200 * newer), LightmapTextureManager.MAX_LIGHT_COORDINATE);
            previous = next;
            index++;
        }
    }

    /**
     * The two edges of the ribbon at {@code at} on the segment from {@code from} to {@code to}, relative to the
     * chakram's position {@code origin}.
     */
    private static Vector3f[] edges(Vec3d from, Vec3d to, Vec3d origin, Vec3d at) {
        Vec3d along = to.subtract(from);
        Vec3d side = new Vec3d(-along.z, 0.0, along.x);
        side = side.lengthSquared() < 1.0e-8 ? new Vec3d(TRAIL_HALF_WIDTH, 0.0, 0.0)
                : side.normalize().multiply(TRAIL_HALF_WIDTH);
        Vec3d local = at.subtract(origin);
        return new Vector3f[] {
                new Vector3f((float) (local.x + side.x), (float) local.y, (float) (local.z + side.z)),
                new Vector3f((float) (local.x - side.x), (float) local.y, (float) (local.z - side.z))};
    }

    /** Gold at the old end of the trail turning turquoise at the new end. */
    private static int mix(float share) {
        int r = Math.round(((GOLD >>> 16) & 0xFF) * (1.0f - share) + ((TURQUOISE >>> 16) & 0xFF) * share);
        int g = Math.round(((GOLD >>> 8) & 0xFF) * (1.0f - share) + ((TURQUOISE >>> 8) & 0xFF) * share);
        int b = Math.round((GOLD & 0xFF) * (1.0f - share) + (TURQUOISE & 0xFF) * share);
        return r << 16 | g << 8 | b;
    }

    @Override
    public Identifier getTexture(ChakramEntity entity) {
        return BubbleShell.TEXTURE;
    }
}
