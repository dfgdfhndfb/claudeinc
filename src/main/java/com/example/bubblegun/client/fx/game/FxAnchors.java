package com.example.bubblegun.client.fx.game;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Where the bones of drawn models were this frame, in the world: model renderers record the bones effects are
 * anchored to while the world is drawn, and effects read them back ({@link com.example.bubblegun.client.fx.FxAnchor}).
 * A bone not recorded for {@link #MAX_AGE_FRAMES} frames counts as unknown (its model is not being drawn: first
 * person, invisible, off screen), and effects fall back to the owner's middle.
 *
 * <p>Owners are held weakly; everything is dropped with the world. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class FxAnchors {

    /** How many frames a recorded bone stays good for. */
    public static final int MAX_AGE_FRAMES = 3;

    private static final Map<Entity, Map<String, Point>> POINTS = new WeakHashMap<>();
    private static long frame;

    /** A recorded bone. */
    private static final class Point {
        private double x;
        private double y;
        private double z;
        private long frame;
    }

    private FxAnchors() {
    }

    /** Moves on to a new frame. Call once per frame, before the world is drawn. */
    public static void nextFrame() {
        frame++;
    }

    /**
     * Records where a bone of an owner's model is now.
     *
     * @param owner the model's owner
     * @param bone  the bone's name
     * @param x     world x
     * @param y     world y
     * @param z     world z
     */
    public static void record(Entity owner, String bone, double x, double y, double z) {
        if (!Double.isFinite(x + y + z)) {
            return;
        }
        Point point = POINTS.computeIfAbsent(owner, ignored -> new HashMap<>(8)).computeIfAbsent(bone,
                ignored -> new Point());
        point.x = x;
        point.y = y;
        point.z = z;
        point.frame = frame;
    }

    /**
     * Where a bone was last recorded, if lately.
     *
     * @param out receives x, y, z
     * @return whether the bone was recorded within the last {@link #MAX_AGE_FRAMES} frames
     */
    public static boolean find(Entity owner, String bone, double[] out) {
        Map<String, Point> bones = POINTS.get(owner);
        @Nullable Point point = bones == null ? null : bones.get(bone);
        if (point == null || frame - point.frame > MAX_AGE_FRAMES) {
            return false;
        }
        out[0] = point.x;
        out[1] = point.y;
        out[2] = point.z;
        return true;
    }

    /** Forgets everything (a new world). */
    public static void clear() {
        POINTS.clear();
    }
}
