package com.example.bubblegun.client.mop;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The fibers of one mop head, simulated: each fiber is a chain of points that hangs from the ring, pulled back
 * towards its rest shape by its stiffness (stiffer near the root), dragged by gravity and inertia, so it lags
 * behind sharp moves, keeps swinging after a stop, splays out when spun and springs back.
 *
 * <p>The simulation runs in world space (absolute coordinates), so turning and walking move the fibers too;
 * the renderer gives the transform from mop space to world space every frame. Fixed sub-steps keep it stable
 * at any frame rate; if the mop jumps far (teleport, first frame) the fibers snap to their rest shape.
 */
@Environment(EnvType.CLIENT)
final class MopFibers {

    static final int FIBERS = 30;
    static final int SEGMENTS = 4;
    /** Ring radius and fiber length in blocks, in mop space. */
    static final float ROOT_RADIUS = 0.13f;
    static final float FIBER_LENGTH = 0.5f;
    /** Mop-space z of the ring the fibers hang from. */
    static final float ROOT_Z = -34.5f / 16.0f;

    private static final float STEP = 1.0f / 120.0f;
    private static final int MAX_STEPS = 6;
    private static final float DAMPING = 0.9f;
    private static final float GRAVITY = 5.0f;
    private static final float ROOT_STIFFNESS = 0.35f;
    private static final float SNAP_DISTANCE = 3.0f;

    /** World positions, [fiber][point]; point 0 is the root. */
    final Vector3f[][] points = new Vector3f[FIBERS][SEGMENTS + 1];
    private final Vector3f[][] previous = new Vector3f[FIBERS][SEGMENTS + 1];
    private final float[] lengths = new float[FIBERS];
    private final float[] angles = new float[FIBERS];
    private boolean initialized;
    private long lastNanos;
    private float accumulator;
    /** Last frame this state was used, to drop states of mops no longer drawn. */
    long lastUsed;

    MopFibers() {
        for (int i = 0; i < FIBERS; i++) {
            angles[i] = MathHelper.TAU * i / FIBERS + hash(i) * 0.3f;
            lengths[i] = FIBER_LENGTH * (0.8f + 0.4f * hash(i + 97)) / SEGMENTS;
            for (int k = 0; k <= SEGMENTS; k++) {
                points[i][k] = new Vector3f();
                previous[i][k] = new Vector3f();
            }
        }
    }

    /** A stable pseudo random 0..1 per index. */
    static float hash(int index) {
        int h = index * 0x45D9F3B;
        h ^= h >>> 16;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535.0f;
    }

    /** Relative length of a fiber (worn mops have frayed, shorter and missing fibers). */
    float lengthOf(int fiber) {
        return lengths[fiber];
    }

    /**
     * Rest position of point {@code k} of a fiber in mop space.
     *
     * @param splay  how far the fibers fan out (0 straight ahead, 1 = 90 degrees)
     * @param squash shortening of the fibers, 0..1
     */
    Vector3f rest(int fiber, int k, float splay, float squash) {
        float angle = angles[fiber];
        float cos = MathHelper.cos(angle);
        float sin = MathHelper.sin(angle);
        float along = k * lengths[fiber] * (1.0f - 0.45f * squash);
        float fan = MathHelper.HALF_PI * MathHelper.clamp(splay, 0.0f, 1.2f);
        float outward = ROOT_RADIUS + along * MathHelper.sin(fan);
        return new Vector3f(cos * outward, sin * outward, ROOT_Z - along * MathHelper.cos(fan));
    }

    /**
     * Advances the simulation to now.
     *
     * @param toWorld transform from mop space to world space
     * @param splay   how far the fibers fan out at rest
     * @param squash  how much they are squashed (a hit)
     */
    void update(Matrix4f toWorld, float splay, float squash, long nowNanos) {
        lastUsed = nowNanos;
        Vector3f root = toWorld.transformPosition(rest(0, 0, splay, squash), new Vector3f());
        if (!initialized || root.distance(points[0][0]) > SNAP_DISTANCE) {
            snap(toWorld, splay, squash);
            lastNanos = nowNanos;
            accumulator = 0.0f;
            initialized = true;
            return;
        }
        accumulator += Math.min(0.1f, (nowNanos - lastNanos) / 1.0E9f);
        lastNanos = nowNanos;
        int steps = 0;
        while (accumulator >= STEP && steps < MAX_STEPS) {
            step(toWorld, splay, squash);
            accumulator -= STEP;
            steps++;
        }
        if (steps == MAX_STEPS) {
            accumulator = 0.0f;
        }
    }

    private void snap(Matrix4f toWorld, float splay, float squash) {
        for (int i = 0; i < FIBERS; i++) {
            for (int k = 0; k <= SEGMENTS; k++) {
                toWorld.transformPosition(rest(i, k, splay, squash), points[i][k]);
                previous[i][k].set(points[i][k]);
            }
        }
    }

    private void step(Matrix4f toWorld, float splay, float squash) {
        Vector3f velocity = new Vector3f();
        Vector3f target = new Vector3f();
        for (int i = 0; i < FIBERS; i++) {
            toWorld.transformPosition(rest(i, 0, splay, squash), points[i][0]);
            previous[i][0].set(points[i][0]);
            float segment = lengths[i] * (1.0f - 0.45f * squash);
            for (int k = 1; k <= SEGMENTS; k++) {
                Vector3f point = points[i][k];
                points[i][k].sub(previous[i][k], velocity).mul(DAMPING);
                previous[i][k].set(point);
                point.add(velocity).add(0.0f, -GRAVITY * STEP * STEP, 0.0f);
                // Stiffness: pulled towards the rest shape, more strongly near the root.
                toWorld.transformPosition(rest(i, k, splay, squash), target);
                float stiffness = ROOT_STIFFNESS / k;
                point.lerp(target, stiffness);
                // Keep the segment length.
                Vector3f parent = points[i][k - 1];
                Vector3f offset = new Vector3f(point).sub(parent);
                float length = offset.length();
                if (length > 1.0E-5f) {
                    point.set(parent).add(offset.mul(segment / length));
                }
            }
        }
    }
}
