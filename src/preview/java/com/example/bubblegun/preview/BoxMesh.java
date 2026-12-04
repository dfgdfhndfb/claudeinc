package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.RigSpec;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Turns a posed {@link RigSpec} into quads the way Minecraft draws model parts: each part moves to its pivot,
 * rotates roll-yaw-pitch, scales, and its boxes are unfolded onto the texture in the game's cuboid layout.
 */
final class BoxMesh {

    private static final double PIXEL = 1.0 / 16.0;

    private BoxMesh() {
    }

    /**
     * Adds a posed model to the renderer.
     *
     * @param base    transform of the model's root (model pixels are scaled to blocks inside)
     * @param texture texture, or {@code null} to colour each part by {@code colors}
     * @param colors  flat colour (ARGB) of a part by name, used without a texture
     * @param hidden  parts not drawn (with their children)
     */
    static void draw(SoftRenderer renderer, RigSpec spec, Pose pose, Mat4 base, SoftRenderer.Texture texture,
                     ToIntFunction<String> colors, SoftRenderer.Material material, Set<String> hidden) {
        Map<String, Mat4> transforms = new HashMap<>();
        List<RigSpec.Part> parts = spec.parts();
        for (int i = 0; i < parts.size(); i++) {
            RigSpec.Part part = parts.get(i);
            if (hidden.contains(part.name()) || (part.parent() != null && !transforms.containsKey(part.parent()))) {
                continue;
            }
            Mat4 parent = part.parent() == null ? base : transforms.get(part.parent());
            Mat4 transform = parent.copy()
                    .translate((part.pivotX() + pose.get(i, Channel.X)) * PIXEL,
                            (part.pivotY() + pose.get(i, Channel.Y)) * PIXEL,
                            (part.pivotZ() + pose.get(i, Channel.Z)) * PIXEL)
                    .rotateZ(pose.get(i, Channel.ROLL))
                    .rotateY(pose.get(i, Channel.YAW))
                    .rotateX(pose.get(i, Channel.PITCH))
                    .scale(pose.get(i, Channel.SCALE_X), pose.get(i, Channel.SCALE_Y), pose.get(i, Channel.SCALE_Z));
            transforms.put(part.name(), transform);
            int color = colors.applyAsInt(part.name());
            for (RigSpec.Cuboid cuboid : part.cuboids()) {
                cuboid(renderer, transform, cuboid, spec, texture, color, material);
            }
        }
    }

    /** The six faces of a box, with the texture layout of Minecraft's {@code ModelPart.Cuboid}. */
    private static void cuboid(SoftRenderer renderer, Mat4 transform, RigSpec.Cuboid box, RigSpec spec,
                               SoftRenderer.Texture texture, int color, SoftRenderer.Material material) {
        double minX = (box.x() - box.inflate()) * PIXEL;
        double minY = (box.y() - box.inflate()) * PIXEL;
        double minZ = (box.z() - box.inflate()) * PIXEL;
        double maxX = (box.x() + box.sizeX() + box.inflate()) * PIXEL;
        double maxY = (box.y() + box.sizeY() + box.inflate()) * PIXEL;
        double maxZ = (box.z() + box.sizeZ() + box.inflate()) * PIXEL;
        double[] v1 = transform.apply(minX, minY, minZ);
        double[] v2 = transform.apply(maxX, minY, minZ);
        double[] v3 = transform.apply(maxX, maxY, minZ);
        double[] v4 = transform.apply(minX, maxY, minZ);
        double[] v5 = transform.apply(minX, minY, maxZ);
        double[] v6 = transform.apply(maxX, minY, maxZ);
        double[] v7 = transform.apply(maxX, maxY, maxZ);
        double[] v8 = transform.apply(minX, maxY, maxZ);
        float u = box.u();
        float v = box.v();
        int sx = box.sizeX();
        int sy = box.sizeY();
        int sz = box.sizeZ();
        float j = u;
        float k = u + sz;
        float l = u + sz + sx;
        float m = u + sz + sx + sx;
        float n = u + sz + sx + sz;
        float o = u + sz + sx + sz + sx;
        float p = v;
        float q = v + sz;
        float r = v + sz + sy;
        face(renderer, new double[][] {v6, v5, v1, v2}, k, p, l, q, spec, texture, color, material);
        face(renderer, new double[][] {v3, v4, v8, v7}, l, q, m, p, spec, texture, color, material);
        face(renderer, new double[][] {v1, v5, v8, v4}, j, q, k, r, spec, texture, color, material);
        face(renderer, new double[][] {v2, v1, v4, v3}, k, q, l, r, spec, texture, color, material);
        face(renderer, new double[][] {v6, v2, v3, v7}, l, q, n, r, spec, texture, color, material);
        face(renderer, new double[][] {v5, v6, v7, v8}, n, q, o, r, spec, texture, color, material);
    }

    /** One face: corners get (u2,v1), (u1,v1), (u1,v2), (u2,v2) like the game's quads. */
    private static void face(SoftRenderer renderer, double[][] corners, float u1, float v1, float u2, float v2,
                             RigSpec spec, SoftRenderer.Texture texture, int color, SoftRenderer.Material material) {
        if (texture == null) {
            renderer.quad(corners, null, null, color, material);
            return;
        }
        double w = spec.textureWidth();
        double h = spec.textureHeight();
        double[][] uvs = {
                {u2 / w, v1 / h}, {u1 / w, v1 / h}, {u1 / w, v2 / h}, {u2 / w, v2 / h},
        };
        renderer.quad(corners, uvs, texture, color, material);
    }
}
