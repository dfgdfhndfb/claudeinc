package com.example.bubblegun.client.geo;

/**
 * One face of a cube, ready to draw: four corners in the bone's space (model pixels relative to the bone's pivot,
 * Minecraft's model conventions: y down), their texture coordinates (0..1) and the face's normal. Immutable; the
 * arrays are never handed out, so nothing can change a baked model.
 */
public final class GeoQuad {

    private final float[] positions;
    private final float[] uvs;
    private final float normalX;
    private final float normalY;
    private final float normalZ;

    /**
     * @param positions x, y, z of the four corners in drawing order (12 values)
     * @param uvs       u, v of the four corners (8 values)
     * @param normal    the face's normal (3 values, unit length)
     * @throws IllegalArgumentException if an array has the wrong length
     */
    GeoQuad(float[] positions, float[] uvs, float[] normal) {
        if (positions.length != 12 || uvs.length != 8 || normal.length != 3) {
            throw new IllegalArgumentException("a quad needs 4 corners, 4 texture points and a normal");
        }
        this.positions = positions.clone();
        this.uvs = uvs.clone();
        this.normalX = normal[0];
        this.normalY = normal[1];
        this.normalZ = normal[2];
    }

    /** Corner {@code corner}'s (0..3) coordinate {@code axis} (0 x, 1 y, 2 z), model pixels. */
    public float position(int corner, int axis) {
        return positions[corner * 3 + axis];
    }

    /** Corner {@code corner}'s u (0..1). */
    public float u(int corner) {
        return uvs[corner * 2];
    }

    /** Corner {@code corner}'s v (0..1). */
    public float v(int corner) {
        return uvs[corner * 2 + 1];
    }

    public float normalX() {
        return normalX;
    }

    public float normalY() {
        return normalY;
    }

    public float normalZ() {
        return normalZ;
    }
}
