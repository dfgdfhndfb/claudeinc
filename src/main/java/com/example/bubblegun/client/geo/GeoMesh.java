package com.example.bubblegun.client.geo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable indexed polygon mesh in bone-local model pixels (Minecraft model convention: y down).
 *
 * <p>The legacy Bedrock cube path still bakes to {@link GeoQuad}. New authoring paths can bake arbitrary
 * triangles and convex n-gons into this representation without turning every surface into a pile of boxes.
 * UVs are per vertex, so a UV seam is allowed to duplicate a position while retaining a different texture
 * coordinate. Normals are also per vertex: duplicate vertices can deliberately retain a hard edge.
 *
 * <p>All indices address {@link #vertices()}; triangles are stored as triples in {@link #indices()}.
 * This class is CPU-side immutable model data and performs no rendering or GL work.
 */
public final class GeoMesh {
    /** A vertex in bone-local model pixels, with normalized normal and 0..1 UV coordinates. */
    public record Vertex(float x, float y, float z, float u, float v,
                         float normalX, float normalY, float normalZ) {
        public Vertex {
            if (!finite(x) || !finite(y) || !finite(z) || !finite(u) || !finite(v)
                    || !finite(normalX) || !finite(normalY) || !finite(normalZ)) {
                throw new IllegalArgumentException("mesh vertex values must be finite");
            }
            float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
            if (length > 1.0e-8f) {
                normalX /= length;
                normalY /= length;
                normalZ /= length;
            }
        }
    }

    private final List<Vertex> vertices;
    private final int[] indices;

    public GeoMesh(List<Vertex> vertices, int[] triangleIndices) {
        if (vertices == null || triangleIndices == null || triangleIndices.length % 3 != 0) {
            throw new IllegalArgumentException("a mesh needs vertices and an index count divisible by three");
        }
        if (vertices.isEmpty() && triangleIndices.length != 0) {
            throw new IllegalArgumentException("an indexed mesh cannot have no vertices");
        }
        for (int index : triangleIndices) {
            if (index < 0 || index >= vertices.size()) {
                throw new IllegalArgumentException("mesh index " + index + " is outside the vertex list");
            }
        }
        this.vertices = List.copyOf(vertices);
        this.indices = triangleIndices.clone();
    }

    /** Builds a mesh from convex polygon loops; each loop is triangulated as a fan. */
    public static GeoMesh fromConvexPolygons(List<List<Vertex>> polygons) {
        List<Vertex> vertices = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        for (List<Vertex> polygon : polygons) {
            if (polygon == null || polygon.size() < 3) {
                throw new IllegalArgumentException("each polygon needs at least three vertices");
            }
            int base = vertices.size();
            vertices.addAll(polygon);
            for (int corner = 1; corner + 1 < polygon.size(); corner++) {
                indices.add(base);
                indices.add(base + corner);
                indices.add(base + corner + 1);
            }
        }
        int[] packed = new int[indices.size()];
        for (int i = 0; i < packed.length; i++) packed[i] = indices.get(i);
        return new GeoMesh(vertices, packed);
    }

    /**
     * Returns a copy with coincident vertices welded and their normals averaged.
     * Position and UV both participate in the weld key, preserving texture seams. Use a small positive epsilon
     * in model-pixel units; vertices on intentionally sharp edges should be authored with separate UVs or left
     * unwelded by using {@link #withoutWelding()}.
     */
    public GeoMesh welded(float epsilon) {
        if (!(epsilon > 0.0f) || !Float.isFinite(epsilon)) {
            throw new IllegalArgumentException("weld epsilon must be finite and positive");
        }
        Map<Key, Integer> remap = new LinkedHashMap<>();
        List<Vertex> representatives = new ArrayList<>();
        List<float[]> normalSums = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        int[] vertexRemap = new int[vertices.size()];
        for (int i = 0; i < vertices.size(); i++) {
            Vertex vertex = vertices.get(i);
            Key key = new Key(q(vertex.x(), epsilon), q(vertex.y(), epsilon), q(vertex.z(), epsilon),
                    q(vertex.u(), epsilon), q(vertex.v(), epsilon));
            Integer target = remap.get(key);
            if (target == null) {
                target = remap.size();
                remap.put(key, target);
                representatives.add(vertex);
                normalSums.add(new float[] {vertex.normalX(), vertex.normalY(), vertex.normalZ()});
                counts.add(1);
            } else {
                float[] sum = normalSums.get(target);
                sum[0] += vertex.normalX();
                sum[1] += vertex.normalY();
                sum[2] += vertex.normalZ();
                counts.set(target, counts.get(target) + 1);
            }
            vertexRemap[i] = target;
        }
        List<Vertex> merged = new ArrayList<>(remap.size());
        for (int i = 0; i < representatives.size(); i++) {
            Vertex source = representatives.get(i);
            float[] normal = normalSums.get(i);
            merged.add(new Vertex(source.x(), source.y(), source.z(), source.u(), source.v(),
                    normal[0], normal[1], normal[2]));
        }
        int[] weldedIndices = new int[indices.length];
        for (int i = 0; i < indices.length; i++) weldedIndices[i] = vertexRemap[indices[i]];
        return new GeoMesh(merged, weldedIndices);
    }

    /** Returns this mesh unchanged; useful to make a deliberate hard-edge choice explicit in builders. */
    public GeoMesh withoutWelding() {
        return this;
    }

    public List<Vertex> vertices() { return vertices; }
    public int triangleCount() { return indices.length / 3; }
    public int indexCount() { return indices.length; }
    public int index(int offset) { return indices[offset]; }
    public int[] indices() { return indices.clone(); }

    private static long q(float value, float epsilon) { return Math.round(value / epsilon); }
    private record Key(long x, long y, long z, long u, long v) { }
    private static boolean finite(float value) { return Float.isFinite(value); }
}
