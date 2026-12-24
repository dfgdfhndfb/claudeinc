package com.example.bubblegun.client.geo;

import java.util.ArrayList;
import java.util.List;

/**
 * Hand-authored Tidefish mesh. The fish is built from smooth indexed ring surfaces rather than cuboids:
 * body, articulated tail and thin pectoral/dorsal fins each live on their own animation bone.
 */
public final class TidefishMeshModel {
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
        bones.add(bone("body", 0, -1, 0, 16, 0, ellipsoid(0, 0, 0, 5.1f, 4.0f, 9.2f, 20)));
        bones.add(bone("tail", 1, 0, 0, 16, 8.0f, ellipsoid(0, 0, 1.6f, 1.7f, 1.8f, 4.0f, 14)));
        bones.add(bone("tail_fin", 2, 1, 0, 16, 12.7f, fin(0, 0, 0, 4.2f, 5.2f, 0.75f, true)));
        bones.add(bone("dorsal_fin", 3, 0, 0, 13.0f, 0.5f, fin(0, 0, 0, 2.4f, 4.6f, 0.45f, false)));
        bones.add(bone("left_fin", 4, 0, -4.1f, 16.0f, -1.0f, fin(0, 0, 0, 3.5f, 4.0f, 0.35f, false)));
        bones.add(bone("right_fin", 5, 0, 4.1f, 16.0f, -1.0f, fin(0, 0, 0, 3.5f, 4.0f, 0.35f, false)));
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
            // Fuller shoulder and head, tapered peduncle at the tail.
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
                        ring / (float) rings, nx / len, ny / len, nz / len));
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

    /** A thin, softly swept fin made of a pair of triangulated surfaces. */
    private static GeoMesh fin(float cx, float cy, float cz, float reach, float span, float thickness,
                               boolean verticalTail) {
        List<GeoMesh.Vertex> v = new ArrayList<>();
        List<Integer> ix = new ArrayList<>();
        float[][] outline = verticalTail
                ? new float[][] {{0,0,0},{-reach, -span * 0.5f, 0},{-reach * 0.78f,0,0},
                    {-reach, span * 0.5f,0},{0,0,0}}
                : new float[][] {{0,0,0},{reach * 0.8f,-span * 0.5f,0},{reach,-span * 0.1f,0},
                    {reach * 0.72f,span * 0.5f,0},{0,0,0}};
        for (int face = 0; face < 2; face++) {
            float sideZ = face == 0 ? thickness * 0.5f : -thickness * 0.5f;
            float nz = face == 0 ? 1.0f : -1.0f;
            int base = v.size();
            for (int i = 0; i < outline.length; i++) {
                float[] p = outline[i];
                v.add(new GeoMesh.Vertex(cx + p[0], cy + p[1], cz + sideZ,
                        i / (float)(outline.length - 1), 0.5f, 0, 0, nz));
            }
            for (int i = 1; i < outline.length - 2; i++) {
                if (face == 0) {
                    ix.add(base); ix.add(base + i); ix.add(base + i + 1);
                } else {
                    ix.add(base); ix.add(base + i + 1); ix.add(base + i);
                }
            }
        }
        return new GeoMesh(v, ix.stream().mapToInt(Integer::intValue).toArray());
    }
}
