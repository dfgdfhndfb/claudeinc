package com.example.bubblegun.client.geo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A baked model: its bones, parents before children, and their faces, ready to draw. Immutable and shared by
 * every creature or item drawn with it; finding a bone by name is a single hash lookup, and drawing it parses and
 * allocates nothing.
 */
public final class GeoModel {

    private final String identifier;
    private final int textureWidth;
    private final int textureHeight;
    private final List<GeoBone> bones;
    private final Map<String, Integer> indexByName;
    private final int[][] children;

    /**
     * @param identifier    the geometry's identifier from the file ({@code geometry.bubble_hat})
     * @param textureWidth  texture width the UVs were laid out for, pixels
     * @param textureHeight texture height, pixels
     * @param bones         bones, parents before children, each bone's index its place in this list
     * @throws IllegalArgumentException if the bones are out of order or a name repeats
     */
    GeoModel(String identifier, int textureWidth, int textureHeight, List<GeoBone> bones) {
        this.identifier = identifier;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.bones = List.copyOf(bones);
        Map<String, Integer> names = new HashMap<>();
        for (int index = 0; index < this.bones.size(); index++) {
            GeoBone bone = this.bones.get(index);
            if (bone.index() != index || bone.parent() >= index) {
                throw new IllegalArgumentException("bone " + bone.name() + " is out of order");
            }
            if (names.put(bone.name(), index) != null) {
                throw new IllegalArgumentException("bone name " + bone.name() + " repeats");
            }
        }
        this.indexByName = Map.copyOf(names);
        int[] counts = new int[this.bones.size()];
        for (GeoBone bone : this.bones) {
            if (bone.parent() >= 0) {
                counts[bone.parent()]++;
            }
        }
        this.children = new int[this.bones.size()][];
        for (int index = 0; index < counts.length; index++) {
            children[index] = new int[counts[index]];
            counts[index] = 0;
        }
        for (GeoBone bone : this.bones) {
            if (bone.parent() >= 0) {
                children[bone.parent()][counts[bone.parent()]++] = bone.index();
            }
        }
    }

    /** The geometry's identifier. */
    public String identifier() {
        return identifier;
    }

    public int textureWidth() {
        return textureWidth;
    }

    public int textureHeight() {
        return textureHeight;
    }

    /** All bones, parents before children. */
    public List<GeoBone> bones() {
        return bones;
    }

    /** How many bones there are. */
    public int boneCount() {
        return bones.size();
    }

    /** The bone at {@code index}. */
    public GeoBone bone(int index) {
        return bones.get(index);
    }

    /** The index of the bone named {@code name}, or -1 if there is none. */
    public int boneIndex(String name) {
        Integer index = indexByName.get(name);
        return index == null ? -1 : index;
    }

    /** How many bones hang directly off the bone at {@code index}. */
    public int childCount(int index) {
        return children[index].length;
    }

    /** The {@code which}th bone hanging directly off the bone at {@code index}. */
    public int child(int index, int which) {
        return children[index][which];
    }

    /** Whether there is a bone named {@code name}. */
    public boolean hasBone(String name) {
        return indexByName.containsKey(name);
    }
}
