package com.example.bubblegun.client.geo;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One bone of a baked model, in Minecraft's model conventions (model pixels, y down, rotations in radians applied
 * Z, then Y, then X, like a {@code ModelPart}): where it pivots, how it is turned at rest, its faces (relative to
 * the pivot) and the layer they are drawn in.
 *
 * @param name     the bone's name in the file
 * @param index    its place in {@link GeoModel#bones()} (parents come before their children)
 * @param parent   the parent's index, or -1 for a bone of the root
 * @param pivotX   pivot, model pixels
 * @param pivotY   pivot, model pixels
 * @param pivotZ   pivot, model pixels
 * @param rotX     rest rotation about x, radians
 * @param rotY     rest rotation about y, radians
 * @param rotZ     rest rotation about z, radians
 * @param quads    the faces of its cubes
 * @param layer         how its faces are drawn
 * @param radialNormals whether it is lit as a sphere round its pivot rather than by its faces' own normals
 * @param lodDistance   the furthest distance it is drawn from, blocks ({@link Float#POSITIVE_INFINITY}: always)
 * @param sphere        if not null, the bone is drawn as this sphere instead of its cubes
 */
public record GeoBone(String name, int index, int parent, float pivotX, float pivotY, float pivotZ, float rotX,
                      float rotY, float rotZ, List<GeoQuad> quads, GeoLayer layer, boolean radialNormals,
                      float lodDistance, @Nullable GeoSphere sphere, List<GeoMesh> meshes) {

    /** Copies the faces, so the bone cannot be changed through the list it was made with. */
    public GeoBone {
        quads = List.copyOf(quads);
        meshes = List.copyOf(meshes);
    }

    /** Legacy cube-only constructor; retained so existing model builders remain source-compatible. */
    public GeoBone(String name, int index, int parent, float pivotX, float pivotY, float pivotZ, float rotX,
                   float rotY, float rotZ, List<GeoQuad> quads, GeoLayer layer, boolean radialNormals,
                   float lodDistance, @Nullable GeoSphere sphere) {
        this(name, index, parent, pivotX, pivotY, pivotZ, rotX, rotY, rotZ, quads, layer, radialNormals,
                lodDistance, sphere, List.of());
    }

    /** Whether this bone hangs directly off the model's root. */
    public boolean isRoot() {
        return parent < 0;
    }
}
