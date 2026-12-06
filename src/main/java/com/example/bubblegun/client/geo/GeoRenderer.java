package com.example.bubblegun.client.geo;

import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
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
 * X, scaled), its faces drawn in its layer: cut-out, then translucent (sorted, for bubbles), then emissive (full
 * bright whatever the light). With {@link VisualConfig#debugGeoBones()} on, each bone's axes and pivot are drawn
 * over it.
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

    private static Matrix4f[] positions = new Matrix4f[0];
    private static Matrix3f[] normals = new Matrix3f[0];
    private static boolean[] shown = new boolean[0];
    private static final Vector3f POSITION = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();
    private static final Quaternionf TURN = new Quaternionf();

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
                place(model, pose, attachment, index, matrices);
            }
        }
        boolean glow = VisualConfig.get().glow();
        drawLayer(model, GeoLayer.CUTOUT, consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(texture)), light,
                overlay, color);
        drawLayer(model, GeoLayer.TRANSLUCENT, consumers.getBuffer(RenderLayer.getEntityTranslucent(texture)), light,
                overlay, color);
        drawLayer(model, GeoLayer.EMISSIVE, consumers.getBuffer(glow ? RenderLayer.getEntityTranslucentEmissive(
                texture) : RenderLayer.getEntityTranslucent(texture)),
                glow ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light, overlay, color);
        if (VisualConfig.get().debugGeoBones()) {
            drawBones(model, consumers.getBuffer(RenderLayer.getLines()));
        }
    }

    /** Places a bone and the bones under it, depth first, storing each one's matrices. */
    private static void place(GeoModel model, @Nullable GeoPose pose, @Nullable Attachment attachment, int index,
                              MatrixStack matrices) {
        GeoBone bone = model.bone(index);
        boolean visible = pose == null || pose.visible(index);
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
            place(model, pose, null, model.child(index, which), matrices);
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

    private static void drawLayer(GeoModel model, GeoLayer layer, VertexConsumer buffer, int light, int overlay,
                                  int color) {
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
            if (!shown[index] || bone.layer() != layer) {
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
                    position.transformPosition(quad.position(corner, 0) * PIXEL, quad.position(corner, 1) * PIXEL,
                            quad.position(corner, 2) * PIXEL, POSITION);
                    buffer.vertex(POSITION.x(), POSITION.y(), POSITION.z(), color, quad.u(corner), quad.v(corner),
                            overlay, light, NORMAL.x(), NORMAL.y(), NORMAL.z());
                }
            }
        }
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
