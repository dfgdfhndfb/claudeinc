package com.example.bubblegun.client.geo;

import com.example.bubblegun.client.fx.render.FxSurfaces;
import com.example.bubblegun.visual.VisualConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws a {@link GeoModel} in a pose: every bone placed like a {@code ModelPart} (moved to its pivot, turned Z, Y,
 * X, scaled), its faces drawn in its layer: cut-out (and pearl, with its sheen on top), the enchantment glint if
 * asked, translucent (sorted, for bubbles), iridescent, emissive (full bright whatever the light) and channels;
 * then what glows again into the bloom buffer. The BubbleFX materials fall back to the game's own layers when they
 * cannot be used ({@link FxSurfaces}). Bones too far away for their detail ({@link GeoBone#lodDistance()}) are not
 * drawn, and bones an {@link Anchors} listener asks for are reported where they ended up. With
 * {@link VisualConfig#debugGeoBones()} on, each bone's axes and pivot are drawn over it.
 *
 * <p>Bones are placed once per draw into reused matrices, and each layer's buffer is fetched once and filled
 * before the next is fetched; nothing is allocated per face. Draw only from the render thread.
 */
@Environment(EnvType.CLIENT)
public final class GeoRenderer {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final float AXIS_LENGTH = 0.25f;
    private static final float PIVOT_SIZE = 0.03f;
    private static final float MIN_SCALE = 1.0e-4f;

    /**
     * Places a bone of the root where something outside the model says (an armour piece on the wearer's head, say)
     * instead of at its own pivot.
     */
    @FunctionalInterface
    public interface Attachment {
        /**
         * Moves {@code matrices} to where the root bone {@code bone} hangs; returns false to leave the bone at its
         * own pivot, or to draw it at all only if {@link #draws} says so.
         */
        boolean attach(GeoBone bone, MatrixStack matrices);

        /** Whether the root bone is drawn at all (a helmet's renderer draws only the bones on the head). */
        default boolean draws(GeoBone bone) {
            return true;
        }
    }

    /**
     * Wants to know where some bones were drawn (to hang effects on them).
     */
    public interface Anchors {
        /** Whether the bone named {@code bone} should be reported. */
        boolean wants(String bone);

        /**
         * Where a wanted bone's pivot was drawn, in the coordinates of the matrices the model was drawn with (for
         * the world, relative to the camera).
         */
        void anchor(String bone, float x, float y, float z);
    }

    /**
     * How much of a model to draw and what to report.
     *
     * @param distance how far the model is from the camera, blocks (0 in menus and hands: every bone is drawn)
     * @param glint    whether the enchantment glint goes over its opaque surfaces
     * @param bloom    whether glowing surfaces also go into the bloom buffer
     * @param anchors  told where wanted bones were drawn, or null
     */
    public record Detail(float distance, boolean glint, boolean bloom, @Nullable Anchors anchors) {

        /** Everything drawn, no glint, no bloom, nothing reported. */
        public static final Detail FULL = new Detail(0.0f, false, false, null);
    }

    /** How a layer's vertices carry their light. */
    private enum Lighting {
        /** The light where the model is. */
        WORLD,
        /** Full brightness. */
        FULL,
        /** Flowing channel: the light slot carries the wave phase, the overlay slot the flow flag. */
        FLOW,
        /** Steady glow (for the bloom pass): no flow. */
        STEADY
    }

    /** Wave phase per model pixel of height; the shader turns it into a wavelength. */
    private static final float FLOW_PER_PIXEL = 4.0f;
    private static final int FLOW_ORIGIN = 4096;

    private static Matrix4f[] positions = new Matrix4f[0];
    private static Matrix3f[] normals = new Matrix3f[0];
    private static boolean[] shown = new boolean[0];
    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();
    private static final Quaternionf TURN = new Quaternionf();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Vector3f SIDE = new Vector3f();
    private static final Vector3f UPWARD = new Vector3f();
    private static final Vector3f FACING = new Vector3f();
    private static final Vector3f SCALE = new Vector3f();
    /** Drawn for sphere bones when the bubble material cannot be used (a shader pack is on). */
    private static final Identifier FALLBACK_BUBBLE = Identifier.of("bubblegun", "textures/fx/bubble.png");

    private GeoRenderer() {
    }

    /**
     * Draws a model.
     *
     * @param model      the model
     * @param pose       its pose this frame (sized for the model), or null for its rest pose
     * @param texture    its texture
     * @param attachment where its root bones hang, or null to hang them at their pivots
     * @param matrices   placed at the model's origin (y down, like an entity model)
     * @param light      the light at the model
     * @param overlay    the overlay (hurt tint)
     * @param color      tint, ARGB
     */
    public static void render(GeoModel model, @Nullable GeoPose pose, Identifier texture,
                              @Nullable Attachment attachment, MatrixStack matrices, VertexConsumerProvider consumers,
                              int light, int overlay, int color) {
        render(model, pose, texture, attachment, matrices, consumers, light, overlay, color, Detail.FULL);
    }

    /**
     * Draws a model with a level of detail, glint, bloom and anchors.
     *
     * @param detail what to draw and report
     * @see #render(GeoModel, GeoPose, Identifier, Attachment, MatrixStack, VertexConsumerProvider, int, int, int)
     */
    public static void render(GeoModel model, @Nullable GeoPose pose, Identifier texture,
                              @Nullable Attachment attachment, MatrixStack matrices, VertexConsumerProvider consumers,
                              int light, int overlay, int color, Detail detail) {
        int count = model.boneCount();
        if (count == 0) {
            return;
        }
        if (pose != null && pose.size() != count) {
            throw new IllegalArgumentException("the pose is sized for another model");
        }
        ensureCapacity(count);
        for (int index = 0; index < count; index++) {
            GeoBone bone = model.bone(index);
            if (bone.isRoot()) {
                place(model, pose, attachment, index, matrices, detail.distance());
            }
        }
        if (detail.anchors() != null) {
            report(model, detail.anchors());
        }
        boolean glow = VisualConfig.get().glow();
        int full = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        if (has(model, GeoLayer.CUTOUT) || has(model, GeoLayer.PEARL)) {
            VertexConsumer cutout = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(texture));
            drawLayer(model, GeoLayer.CUTOUT, cutout, Lighting.WORLD, light, overlay, color);
            drawLayer(model, GeoLayer.PEARL, cutout, Lighting.WORLD, light, overlay, color);
            if (detail.glint()) {
                VertexConsumer sheen = consumers.getBuffer(RenderLayer.getArmorEntityGlint());
                drawLayer(model, GeoLayer.CUTOUT, sheen, Lighting.WORLD, light, overlay, color);
                drawLayer(model, GeoLayer.PEARL, sheen, Lighting.WORLD, light, overlay, color);
            }
            RenderLayer pearl = FxSurfaces.pearl(texture);
            if (pearl != null && has(model, GeoLayer.PEARL)) {
                drawLayer(model, GeoLayer.PEARL, consumers.getBuffer(pearl), Lighting.WORLD, light, overlay, color);
            }
        }
        if (has(model, GeoLayer.TRANSLUCENT)) {
            drawLayer(model, GeoLayer.TRANSLUCENT, consumers.getBuffer(RenderLayer.getEntityTranslucent(texture)),
                    Lighting.WORLD, light, overlay, color);
        }
        if (has(model, GeoLayer.IRIDESCENT)) {
            RenderLayer iridescent = FxSurfaces.iridescent(texture);
            drawLayer(model, GeoLayer.IRIDESCENT, consumers.getBuffer(iridescent != null ? iridescent
                    : RenderLayer.getEntityTranslucent(texture)), Lighting.WORLD, light, overlay, color);
        }
        RenderLayer plainGlow = glow ? RenderLayer.getEntityTranslucentEmissive(texture)
                : RenderLayer.getEntityTranslucent(texture);
        if (has(model, GeoLayer.EMISSIVE)) {
            drawLayer(model, GeoLayer.EMISSIVE, consumers.getBuffer(plainGlow), glow ? Lighting.FULL : Lighting.WORLD,
                    glow ? full : light, overlay, color);
        }
        if (has(model, GeoLayer.CHANNEL)) {
            RenderLayer channel = glow ? FxSurfaces.channel(texture) : null;
            if (channel != null) {
                drawLayer(model, GeoLayer.CHANNEL, consumers.getBuffer(channel), Lighting.FLOW, full, overlay, color);
            } else {
                drawLayer(model, GeoLayer.CHANNEL, consumers.getBuffer(plainGlow),
                        glow ? Lighting.FULL : Lighting.WORLD, glow ? full : light, overlay, color);
            }
        }
        RenderLayer bloom = glow && detail.bloom() ? FxSurfaces.glow(texture, true) : null;
        if (bloom != null && (has(model, GeoLayer.EMISSIVE) || has(model, GeoLayer.CHANNEL))) {
            VertexConsumer buffer = consumers.getBuffer(bloom);
            drawLayer(model, GeoLayer.EMISSIVE, buffer, Lighting.STEADY, full, overlay, color);
            drawLayer(model, GeoLayer.CHANNEL, buffer, Lighting.FLOW, full, overlay, color);
        }
        drawSpheres(model, consumers, light);
        if (VisualConfig.get().debugGeoBones()) {
            drawBones(model, consumers.getBuffer(RenderLayer.getLines()));
        }
    }

    /** Places a bone and the bones under it, depth first, storing each one's matrices. */
    private static void place(GeoModel model, @Nullable GeoPose pose, @Nullable Attachment attachment, int index,
                              MatrixStack matrices, float distance) {
        GeoBone bone = model.bone(index);
        boolean visible = (pose == null || pose.visible(index)) && distance <= bone.lodDistance();
        if (bone.isRoot() && attachment != null && !attachment.draws(bone)) {
            visible = false;
        }
        if (visible && pose != null && (Math.abs(pose.scaleX(index)) < MIN_SCALE
                || Math.abs(pose.scaleY(index)) < MIN_SCALE || Math.abs(pose.scaleZ(index)) < MIN_SCALE)) {
            // Scaled to nothing: not drawn (and its normals would not be numbers).
            visible = false;
        }
        if (!visible) {
            hide(model, index);
            return;
        }
        matrices.push();
        boolean attached = bone.isRoot() && attachment != null && attachment.attach(bone, matrices);
        float offsetX = pose == null ? 0.0f : pose.positionX(index);
        float offsetY = pose == null ? 0.0f : pose.positionY(index);
        float offsetZ = pose == null ? 0.0f : pose.positionZ(index);
        if (attached) {
            matrices.translate(offsetX * PIXEL, offsetY * PIXEL, offsetZ * PIXEL);
        } else {
            GeoBone parent = bone.isRoot() ? null : model.bone(bone.parent());
            float pivotX = bone.pivotX() - (parent == null ? 0.0f : parent.pivotX());
            float pivotY = bone.pivotY() - (parent == null ? 0.0f : parent.pivotY());
            float pivotZ = bone.pivotZ() - (parent == null ? 0.0f : parent.pivotZ());
            matrices.translate((pivotX + offsetX) * PIXEL, (pivotY + offsetY) * PIXEL, (pivotZ + offsetZ) * PIXEL);
        }
        float rotX = bone.rotX() + (pose == null ? 0.0f : pose.rotationX(index));
        float rotY = bone.rotY() + (pose == null ? 0.0f : pose.rotationY(index));
        float rotZ = bone.rotZ() + (pose == null ? 0.0f : pose.rotationZ(index));
        if (rotX != 0.0f || rotY != 0.0f || rotZ != 0.0f) {
            matrices.multiply(TURN.rotationZYX(rotZ, rotY, rotX));
        }
        if (pose != null && (pose.scaleX(index) != 1.0f || pose.scaleY(index) != 1.0f
                || pose.scaleZ(index) != 1.0f)) {
            matrices.scale(pose.scaleX(index), pose.scaleY(index), pose.scaleZ(index));
        }
        MatrixStack.Entry entry = matrices.peek();
        positions[index].set(entry.getPositionMatrix());
        normals[index].set(entry.getNormalMatrix());
        shown[index] = true;
        for (int which = 0; which < model.childCount(index); which++) {
            place(model, pose, null, model.child(index, which), matrices, distance);
        }
        matrices.pop();
    }

    /** Marks a bone and every bone under it as not drawn. */
    private static void hide(GeoModel model, int index) {
        shown[index] = false;
        for (int which = 0; which < model.childCount(index); which++) {
            hide(model, model.child(index, which));
        }
    }

    /** Whether any shown bone is in the layer (so its buffer is fetched only when needed). */
    private static boolean has(GeoModel model, GeoLayer layer) {
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
            if (shown[index] && bone.layer() == layer && bone.sphere() == null && (!bone.quads().isEmpty() || !bone.meshes().isEmpty())) {
                return true;
            }
        }
        return false;
    }

    /** Reports where wanted bones were drawn. */
    private static void report(GeoModel model, Anchors anchors) {
        for (int index = 0; index < model.boneCount(); index++) {
            String name = model.bone(index).name();
            if (shown[index] && anchors.wants(name)) {
                positions[index].transformPosition(0.0f, 0.0f, 0.0f, POSITION);
                anchors.anchor(name, POSITION.x(), POSITION.y(), POSITION.z());
            }
        }
    }

    private static void drawLayer(GeoModel model, GeoLayer layer, VertexConsumer buffer, Lighting lighting,
                                  int light, int overlay, int color) {
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
            if (!shown[index] || bone.layer() != layer || bone.sphere() != null) {
                continue;
            }
            Matrix4f position = positions[index];
            Matrix3f normal = normals[index];
            for (GeoQuad quad : bone.quads()) {
                normal.transform(quad.normalX(), quad.normalY(), quad.normalZ(), NORMAL);
                if (NORMAL.lengthSquared() > 1.0e-12f) {
                    NORMAL.normalize();
                }
                for (int corner = 0; corner < 4; corner++) {
                    float x = quad.position(corner, 0);
                    float y = quad.position(corner, 1);
                    float z = quad.position(corner, 2);
                    if (bone.radialNormals() && x * x + y * y + z * z > 1.0e-8f) {
                        // Lit as a sphere round the pivot: the normal points out from it.
                        normal.transform(x, y, z, NORMAL);
                        NORMAL.normalize();
                    }
                    position.transformPosition(x * PIXEL, y * PIXEL, z * PIXEL, POSITION);
                    int vertexLight = light;
                    int vertexOverlay = overlay;
                    if (lighting == Lighting.FLOW || lighting == Lighting.STEADY) {
                        int phase = Math.max(0, Math.round(FLOW_ORIGIN - (bone.pivotY() + y) * FLOW_PER_PIXEL));
                        vertexLight = phase;
                        vertexOverlay = lighting == Lighting.FLOW ? 1 : 0;
                    }
                    buffer.vertex(POSITION.x(), POSITION.y(), POSITION.z(), color, quad.u(corner), quad.v(corner),
                            vertexOverlay, vertexLight, NORMAL.x(), NORMAL.y(), NORMAL.z());
                }
            }

            // Indexed meshes retain per-vertex normals and UV seams, unlike the legacy flat cube quads.
            for (GeoMesh mesh : bone.meshes()) {
                for (int triangle = 0; triangle < mesh.triangleCount(); triangle++) {
                    for (int corner = 0; corner < 3; corner++) {
                        GeoMesh.Vertex vertex = mesh.vertices().get(mesh.index(triangle * 3 + corner));
                        normal.transform(vertex.normalX(), vertex.normalY(), vertex.normalZ(), NORMAL);
                        if (NORMAL.lengthSquared() > 1.0e-12f) NORMAL.normalize();
                        position.transformPosition(vertex.x() * PIXEL, vertex.y() * PIXEL, vertex.z() * PIXEL, POSITION);
                        int vertexLight = light;
                        int vertexOverlay = overlay;
                        if (lighting == Lighting.FLOW || lighting == Lighting.STEADY) {
                            int phase = Math.max(0, Math.round(FLOW_ORIGIN
                                    - (bone.pivotY() + vertex.y()) * FLOW_PER_PIXEL));
                            vertexLight = phase;
                            vertexOverlay = lighting == Lighting.FLOW ? 1 : 0;
                        }
                        buffer.vertex(POSITION.x(), POSITION.y(), POSITION.z(), color, vertex.u(), vertex.v(),
                                vertexOverlay, vertexLight, NORMAL.x(), NORMAL.y(), NORMAL.z());
                    }
                }
            }
        }
    }

    /**
     * Draws sphere bones as discs facing the camera, shaded as spheres by the bubble material (or a pre-drawn
     * bubble when the material cannot be used). The camera's directions come from the model-view matrix, so this
     * works in the world and in menus alike.
     */
    private static void drawSpheres(GeoModel model, VertexConsumerProvider consumers, int light) {
        VertexConsumer buffer = null;
        boolean material = false;
        for (int index = 0; index < model.boneCount(); index++) {
            GeoSphere sphere = model.bone(index).sphere();
            if (!shown[index] || sphere == null) {
                continue;
            }
            if (buffer == null) {
                RenderLayer layer = FxSurfaces.sphere();
                material = layer != null;
                buffer = consumers.getBuffer(layer != null ? layer : RenderLayer.getEntityTranslucent(FALLBACK_BUBBLE));
                VIEW.set(RenderSystem.getModelViewMatrix()).invert();
                VIEW.transformDirection(SIDE.set(1.0f, 0.0f, 0.0f)).normalize();
                VIEW.transformDirection(UPWARD.set(0.0f, 1.0f, 0.0f)).normalize();
                VIEW.transformDirection(FACING.set(0.0f, 0.0f, 1.0f)).normalize();
            }
            Matrix4f position = positions[index];
            position.transformPosition(0.0f, 0.0f, 0.0f, POSITION);
            position.getScale(SCALE);
            float radius = sphere.radius() * PIXEL * Math.max(SCALE.x(), Math.max(SCALE.y(), SCALE.z()));
            if (!(radius > 0.0f) || !Float.isFinite(radius)) {
                continue;
            }
            int film = Math.round(Math.min(32767.0f, sphere.film()));
            int tint = material ? sphere.tint() : 0xFFFFFFFF;
            int sphereOverlay = material ? film : OverlayTexture.DEFAULT_UV;
            corner(buffer, -1.0f, -1.0f, radius, tint, 0.0f, 1.0f, sphereOverlay, light);
            corner(buffer, 1.0f, -1.0f, radius, tint, 1.0f, 1.0f, sphereOverlay, light);
            corner(buffer, 1.0f, 1.0f, radius, tint, 1.0f, 0.0f, sphereOverlay, light);
            corner(buffer, -1.0f, 1.0f, radius, tint, 0.0f, 0.0f, sphereOverlay, light);
        }
    }

    private static void corner(VertexConsumer buffer, float across, float upward, float radius, int tint, float u,
                               float v, int overlay, int light) {
        buffer.vertex(POSITION.x() + (SIDE.x() * across + UPWARD.x() * upward) * radius,
                POSITION.y() + (SIDE.y() * across + UPWARD.y() * upward) * radius,
                POSITION.z() + (SIDE.z() * across + UPWARD.z() * upward) * radius,
                tint, u, v, overlay, light, FACING.x(), FACING.y(), FACING.z());
    }

    /** Each drawn bone's axes (red x, green y, blue z) and a small white cross at its pivot. */
    private static void drawBones(GeoModel model, VertexConsumer lines) {
        for (int index = 0; index < model.boneCount(); index++) {
            if (!shown[index]) {
                continue;
            }
            Matrix4f position = positions[index];
            Matrix3f normal = normals[index];
            line(lines, position, normal, AXIS_LENGTH, 0.0f, 0.0f, 0xFFFF3030);
            line(lines, position, normal, 0.0f, -AXIS_LENGTH, 0.0f, 0xFF30FF30);
            line(lines, position, normal, 0.0f, 0.0f, AXIS_LENGTH, 0xFF3080FF);
            cross(lines, position, normal);
        }
    }

    private static void line(VertexConsumer lines, Matrix4f position, Matrix3f normal, float x, float y, float z,
                             int color) {
        normal.transform(x, y, z, NORMAL);
        if (NORMAL.lengthSquared() > 1.0e-12f) {
            NORMAL.normalize();
        }
        position.transformPosition(0.0f, 0.0f, 0.0f, POSITION);
        lines.vertex(POSITION.x(), POSITION.y(), POSITION.z()).color(color)
                .normal(NORMAL.x(), NORMAL.y(), NORMAL.z());
        position.transformPosition(x, y, z, POSITION);
        lines.vertex(POSITION.x(), POSITION.y(), POSITION.z()).color(color)
                .normal(NORMAL.x(), NORMAL.y(), NORMAL.z());
    }

    private static void cross(VertexConsumer lines, Matrix4f position, Matrix3f normal) {
        float[][] arms = {{PIVOT_SIZE, 0, 0}, {0, PIVOT_SIZE, 0}, {0, 0, PIVOT_SIZE}};
        for (float[] arm : arms) {
            normal.transform(arm[0], arm[1], arm[2], NORMAL);
            if (NORMAL.lengthSquared() > 1.0e-12f) {
                NORMAL.normalize();
            }
            position.transformPosition(-arm[0], -arm[1], -arm[2], POSITION);
            lines.vertex(POSITION.x(), POSITION.y(), POSITION.z()).color(0xFFFFFFFF)
                    .normal(NORMAL.x(), NORMAL.y(), NORMAL.z());
            position.transformPosition(arm[0], arm[1], arm[2], POSITION);
            lines.vertex(POSITION.x(), POSITION.y(), POSITION.z()).color(0xFFFFFFFF)
                    .normal(NORMAL.x(), NORMAL.y(), NORMAL.z());
        }
    }

    private static void ensureCapacity(int count) {
        if (positions.length >= count) {
            return;
        }
        Matrix4f[] grownPositions = new Matrix4f[count];
        Matrix3f[] grownNormals = new Matrix3f[count];
        for (int index = 0; index < count; index++) {
            grownPositions[index] = index < positions.length ? positions[index] : new Matrix4f();
            grownNormals[index] = index < normals.length ? normals[index] : new Matrix3f();
        }
        positions = grownPositions;
        normals = grownNormals;
        shown = new boolean[count];
    }
}
