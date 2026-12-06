package com.example.bubblegun.client.geo;

import java.util.Arrays;

/**
 * How a model's bones are moved this frame, on top of their rest pose: a rotation (radians, added to the bone's
 * own), an offset (model pixels) and a scale (factors) per bone, and whether each bone is drawn. Sized once for a
 * model and reused every frame, so posing allocates nothing.
 */
public final class GeoPose {

    private final int bones;
    private final float[] rotation;
    private final float[] position;
    private final float[] scale;
    private final boolean[] hidden;

    /**
     * @param bones how many bones the model has
     * @throws IllegalArgumentException if negative
     */
    public GeoPose(int bones) {
        if (bones < 0) {
            throw new IllegalArgumentException("a pose cannot have a negative number of bones");
        }
        this.bones = bones;
        this.rotation = new float[bones * 3];
        this.position = new float[bones * 3];
        this.scale = new float[bones * 3];
        this.hidden = new boolean[bones];
        reset();
    }

    /** How many bones it poses. */
    public int size() {
        return bones;
    }

    /** Back to the rest pose: nothing turned or moved, everything its own size and drawn. */
    public void reset() {
        Arrays.fill(rotation, 0.0f);
        Arrays.fill(position, 0.0f);
        Arrays.fill(scale, 1.0f);
        Arrays.fill(hidden, false);
    }

    /** Copies another pose of the same size. */
    public void copy(GeoPose other) {
        check(other);
        System.arraycopy(other.rotation, 0, rotation, 0, rotation.length);
        System.arraycopy(other.position, 0, position, 0, position.length);
        System.arraycopy(other.scale, 0, scale, 0, scale.length);
        System.arraycopy(other.hidden, 0, hidden, 0, hidden.length);
    }

    /**
     * Becomes the blend of two poses: {@code from} at {@code weight} 0, {@code to} at 1 (in between, rotations and
     * offsets and scales are mixed in proportion; a bone is hidden only if it is hidden in the pose that weighs
     * more).
     */
    public void blend(GeoPose from, GeoPose to, float weight) {
        check(from);
        check(to);
        float w = clamp01(weight);
        for (int index = 0; index < rotation.length; index++) {
            rotation[index] = from.rotation[index] + (to.rotation[index] - from.rotation[index]) * w;
            position[index] = from.position[index] + (to.position[index] - from.position[index]) * w;
            scale[index] = from.scale[index] + (to.scale[index] - from.scale[index]) * w;
        }
        for (int bone = 0; bone < bones; bone++) {
            hidden[bone] = w < 0.5f ? from.hidden[bone] : to.hidden[bone];
        }
    }

    /** Adds to a bone's rotation (radians). Ignored for a bone index out of range or values not finite. */
    public void rotate(int bone, float x, float y, float z) {
        if (valid(bone, x, y, z)) {
            rotation[bone * 3] += x;
            rotation[bone * 3 + 1] += y;
            rotation[bone * 3 + 2] += z;
        }
    }

    /** Adds to a bone's offset (model pixels). Ignored for a bone index out of range or values not finite. */
    public void move(int bone, float x, float y, float z) {
        if (valid(bone, x, y, z)) {
            position[bone * 3] += x;
            position[bone * 3 + 1] += y;
            position[bone * 3 + 2] += z;
        }
    }

    /** Multiplies a bone's scale. Ignored for a bone index out of range or values not finite. */
    public void scale(int bone, float x, float y, float z) {
        if (valid(bone, x, y, z)) {
            scale[bone * 3] *= x;
            scale[bone * 3 + 1] *= y;
            scale[bone * 3 + 2] *= z;
        }
    }

    /** Shows or hides a bone (and so its children). Ignored for a bone index out of range. */
    public void setVisible(int bone, boolean visible) {
        if (bone >= 0 && bone < bones) {
            hidden[bone] = !visible;
        }
    }

    public float rotationX(int bone) {
        return rotation[bone * 3];
    }

    public float rotationY(int bone) {
        return rotation[bone * 3 + 1];
    }

    public float rotationZ(int bone) {
        return rotation[bone * 3 + 2];
    }

    public float positionX(int bone) {
        return position[bone * 3];
    }

    public float positionY(int bone) {
        return position[bone * 3 + 1];
    }

    public float positionZ(int bone) {
        return position[bone * 3 + 2];
    }

    public float scaleX(int bone) {
        return scale[bone * 3];
    }

    public float scaleY(int bone) {
        return scale[bone * 3 + 1];
    }

    public float scaleZ(int bone) {
        return scale[bone * 3 + 2];
    }

    /** Whether the bone is drawn. */
    public boolean visible(int bone) {
        return !hidden[bone];
    }

    private boolean valid(int bone, float x, float y, float z) {
        return bone >= 0 && bone < bones && Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
    }

    private void check(GeoPose other) {
        if (other.bones != bones) {
            throw new IllegalArgumentException("poses of different models cannot be mixed");
        }
    }

    static float clamp01(float value) {
        return Float.isNaN(value) ? 0.0f : Math.max(0.0f, Math.min(1.0f, value));
    }
}
