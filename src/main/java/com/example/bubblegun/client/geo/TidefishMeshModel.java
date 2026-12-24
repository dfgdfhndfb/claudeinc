package com.example.bubblegun.client.geo;

import java.util.ArrayList;
import java.util.List;

/**
 * Hand-authored Tidefish mesh. The fish is built from smooth indexed ring surfaces rather than cuboids:
 * body, articulated tail and anatomically oriented fins each live on their own animation bone.
 */
public final class TidefishMeshModel {
    private static final float BODY_V_MAX = 0.82f;
    private static final float FIN_V_MIN = 0.86f;
    private static final float FIN_V_MAX = 0.985f;

    public static final GeoModel MODEL = build();

    public static final int BODY = 0;
    public static final int TAIL = 1;
    public static final int TAIL_FIN = 2;
    public static final int DORSAL_FIN = 3;
    public static final int LEFT_FIN = 4;
    public static final int RIGHT_FIN = 5;

    private TidefishMeshModel() { }

    private static GeoModel build() {
        List<GeoBone> bones = new ArrayList<>();
        bones.add(bone("body", 0, -1, 0, 16, 0,
                ellipsoid(0, 0, 0, 5.1f, 4.0f, 9.2f, 20)));
        bones.add(bone("tail", 1, 0, 0, 16, 8.0f,
                ellipsoid(0, 0, 1.6f, 1.7f, 1.8f, 4.0f, 14)));
        bones.add(bone("tail_fin", 2, 1, 0, 16, 12.7f,
                flatFin(new float[][] {{0,0},{-4.2f,-2.6f},{-3.28f,0},
                        {-4.2f,2.6f},{0,0}}, 0.75f)));
        bones.add(bone("dorsal_fin", 3, 0, 0, 13.0f, 0.5f,
                dorsalFin(3.2f, 4.6f, 0.45f)));
        bones.add(bone("left_fin", 4, 0, -4.1f, 16.0f, -1.0f,
                pectoralFin(-1.0f, 3.5f, 4.0f, 0.35f)));
        bones.add(bone("right_fin", 5, 0, 4.1f, 16.0f, -1.0f,
                pectoralFin(1.0f, 3.5f, 4.0f, 0.35f)));
        return new GeoModel("geometry.tidefish_mesh", 128, 64, bones);
    }

    private static GeoBone bone(String name, int index, int parent, float px, float py, float pz, GeoMesh mesh) {
        return new GeoBone(name, index, parent, px, py, pz, 0, 0, 0, List.of(), GeoLayer.CUTOUT,
                false, Float.POSITIVE_INFINITY, null, List.of(mesh));
    }

    /** A closed, smooth fish-body surface, sampled around the longitudinal axis. */
    private static GeoMesh ellipsoid(float cx, float cy, float cz, float rx, float ry, float halfLength, int sides) {
        List<GeoMesh.Vertex> vertices = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        int rings = 13;
        for (int ring = 0; ring <= rings; ring++) {
            float along = -1.0f + 2.0f * ring / rings;
            float z = cz + along * halfLength;
            float profile = (float) Math.sqrt(Math.max(0.0f, 1.0f - along * along));
            float fullness = along > 0.35f ? 1.0f - 0.32f * (along - 0.35f) / 0.65f
                    : 0.88f + 0.12f * (along + 1.0f) / 1.35f;
            for (int side = 0; side <= sides; side++) {
                float a = (float) (Math.PI * 2.0 * side / sides);
                float nx = (float) Math.cos(a) * profile;
                float ny = (float) Math.sin(a) * profile;
                float x = cx + nx * rx * fullness;
                float y = cy + ny * ry * fullness;
                float nz = along * 0.42f;
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                vertices.add(new GeoMesh.Vertex(x, y, z, side / (float) sides,
                        BODY_V_MAX * ring / (float) rings, nx / len, ny / len, nz / len));
            }
        }
        for (int ring = 0; ring < rings; ring++) {
            for (int side = 0; side < sides; side++) {
                int a = ring * (sides + 1) + side;
                int b = a + sides + 1;
                indices.add(a); indices.add(b); indices.add(a + 1);
                indices.add(a + 1); indices.add(b); indices.add(b + 1);
            }
        }
        return new GeoMesh(vertices, indices.stream().mapToInt(Integer::intValue).toArray());
    }

    /** Fan-shaped tail and dorsal fins in the X/Y plane, with thickness along Z. */
    private static GeoMesh flatFin(float[][] outline, float thickness) {
        List<GeoMesh.Vertex> vertices = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (float[] p : outline) {
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
        }
        for (int face = 0; face < 2; face++) {
            float sideZ = face == 0 ? thickness * 0.5f : -thickness * 0.5f;
            float nz = face == 0 ? 1.0f : -1.0f;
            int base = vertices.size();
            for (float[] p : outline) {
                vertices.add(new GeoMesh.Vertex(p[0], p[1], sideZ,
                        finU(p[0], minX, maxX), finV(p[1], minY, maxY), 0, 0, nz));
            }
            addFan(indices, base, outline.length);
        }
        return new GeoMesh(vertices, indices.stream().mapToInt(Integer::intValue).toArray());
    }

    private static GeoMesh dorsalFin(float width, float height, float thickness) {
        float[][] outline = {
                {-width * 0.55f, 0}, {-width * 0.42f, -height * 0.62f},
                {-width * 0.08f, -height}, {width * 0.40f, -height * 0.66f},
                {width * 0.55f, 0}
        };
        // Close the fan at its root without creating a second, disconnected fin.
        float[][] closed = {outline[0], outline[1], outline[2], outline[3], outline[4], outline[0]};
        return flatFin(closed, thickness);
    }

    /** Pectoral fin lies in the X/Z plane and extends out from the corresponding side of the body. */
    private static GeoMesh pectoralFin(float direction, float reach, float span, float thickness) {
        float[][] outline = {
                {0, 0}, {direction * reach * 0.42f, -span * 0.5f},
                {direction * reach, -span * 0.10f},
                {direction * reach * 0.70f, span * 0.5f}, {0, 0}
        };
        List<GeoMesh.Vertex> vertices = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        float minX = Math.min(0, direction * reach);
        float maxX = Math.max(0, direction * reach);
        float minZ = -span * 0.5f;
        float maxZ = span * 0.5f;
        for (int face = 0; face < 2; face++) {
            float sideY = face == 0 ? -thickness * 0.5f : thickness * 0.5f;
            float ny = face == 0 ? -1.0f : 1.0f;
            int base = vertices.size();
            for (float[] p : outline) {
                vertices.add(new GeoMesh.Vertex(p[0], sideY, p[1],
                        finU(p[0], minX, maxX), finV(p[1], minZ, maxZ), 0, ny, 0));
            }
            addFan(indices, base, outline.length);
        }
        return new GeoMesh(vertices, indices.stream().mapToInt(Integer::intValue).toArray());
    }

    private static void addFan(List<Integer> indices, int base, int vertexCount) {
        for (int i = 1; i < vertexCount - 2; i++) {
            indices.add(base); indices.add(base + i); indices.add(base + i + 1);
        }
    }

    private static float finU(float value, float min, float max) {
        return 0.035f + 0.93f * (value - min) / Math.max(0.001f, max - min);
    }

    private static float finV(float value, float min, float max) {
        return FIN_V_MIN + (FIN_V_MAX - FIN_V_MIN) * (value - min) / Math.max(0.001f, max - min);
    }
}
