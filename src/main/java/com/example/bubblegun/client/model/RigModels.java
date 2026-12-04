package com.example.bubblegun.client.model;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.RigSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Bridges {@link RigSpec} geometry and {@link Pose}s to Minecraft model parts: builds the textured model of a
 * specification and puts poses on the built parts.
 */
@Environment(EnvType.CLIENT)
public final class RigModels {

    private RigModels() {
    }

    /** The textured model of a specification, for registering its model layer. */
    public static TexturedModelData texturedModelData(RigSpec spec) {
        ModelData data = new ModelData();
        Map<String, ModelPartData> built = new HashMap<>();
        for (RigSpec.Part part : spec.parts()) {
            ModelPartBuilder boxes = ModelPartBuilder.create();
            for (RigSpec.Cuboid cuboid : part.cuboids()) {
                boxes.uv(cuboid.u(), cuboid.v()).cuboid(cuboid.x(), cuboid.y(), cuboid.z(),
                        cuboid.sizeX(), cuboid.sizeY(), cuboid.sizeZ(), new Dilation(cuboid.inflate()));
            }
            ModelPartData parent = part.parent() == null ? data.getRoot() : built.get(part.parent());
            built.put(part.name(), parent.addChild(part.name(), boxes,
                    ModelTransform.pivot(part.pivotX(), part.pivotY(), part.pivotZ())));
        }
        return TexturedModelData.of(data, spec.textureWidth(), spec.textureHeight());
    }

    /**
     * The built model's parts in the order of the specification's rig.
     *
     * @param root the root part baked from {@link #texturedModelData}
     * @throws IllegalArgumentException if the model does not match the specification
     */
    public static ModelPart[] bind(ModelPart root, RigSpec spec) {
        List<RigSpec.Part> parts = spec.parts();
        ModelPart[] bound = new ModelPart[parts.size()];
        Map<String, ModelPart> byName = new HashMap<>();
        for (int i = 0; i < parts.size(); i++) {
            RigSpec.Part part = parts.get(i);
            ModelPart parent = part.parent() == null ? root : byName.get(part.parent());
            try {
                bound[i] = parent.getChild(part.name());
            } catch (NoSuchElementException missing) {
                throw new IllegalArgumentException("Model has no part " + part.name(), missing);
            }
            byName.put(part.name(), bound[i]);
        }
        return bound;
    }

    /**
     * Puts a pose on bound parts: rotations and scales as given, offsets added to the parts' pivots at rest.
     *
     * @param parts parts from {@link #bind} with the same specification as the pose's rig
     */
    public static void apply(Pose pose, ModelPart[] parts, RigSpec spec) {
        List<RigSpec.Part> specParts = spec.parts();
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            RigSpec.Part rest = specParts.get(i);
            part.pitch = pose.get(i, Channel.PITCH);
            part.yaw = pose.get(i, Channel.YAW);
            part.roll = pose.get(i, Channel.ROLL);
            part.pivotX = rest.pivotX() + pose.get(i, Channel.X);
            part.pivotY = rest.pivotY() + pose.get(i, Channel.Y);
            part.pivotZ = rest.pivotZ() + pose.get(i, Channel.Z);
            part.xScale = pose.get(i, Channel.SCALE_X);
            part.yScale = pose.get(i, Channel.SCALE_Y);
            part.zScale = pose.get(i, Channel.SCALE_Z);
        }
    }
}
