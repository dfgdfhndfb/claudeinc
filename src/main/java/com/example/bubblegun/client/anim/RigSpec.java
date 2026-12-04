package com.example.bubblegun.client.anim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Geometry of a box model, in Minecraft's model conventions (model pixels, y pointing down, 24 = the ground):
 * parts with a parent, a pivot and boxes with their texture offsets. One description serves both the game
 * ({@code RigModels} turns it into a textured model) and the animation preview, so they always match, and its
 * part names form the {@link Rig} the model's poses use.
 */
public final class RigSpec {

    /** One box: texture offset, corner relative to the part's pivot, size, and how much it is grown. */
    public record Cuboid(int u, int v, float x, float y, float z, int sizeX, int sizeY, int sizeZ, float inflate) {
    }

    /**
     * One part.
     *
     * @param parent name of the parent part, or {@code null} for a part on the model's root
     */
    public record Part(String name, String parent, float pivotX, float pivotY, float pivotZ, List<Cuboid> cuboids) {
    }

    private final int textureWidth;
    private final int textureHeight;
    private final List<Part> parts;
    private final Rig rig;

    private RigSpec(int textureWidth, int textureHeight, List<Part> parts) {
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.parts = List.copyOf(parts);
        this.rig = Rig.of(this.parts.stream().map(Part::name).toList());
    }

    /**
     * A new builder.
     *
     * @throws IllegalArgumentException if a texture size is not positive
     */
    public static Builder builder(int textureWidth, int textureHeight) {
        if (textureWidth <= 0 || textureHeight <= 0) {
            throw new IllegalArgumentException("Texture size must be positive");
        }
        return new Builder(textureWidth, textureHeight);
    }

    /** Texture width in model pixels. */
    public int textureWidth() {
        return textureWidth;
    }

    /** Texture height in model pixels. */
    public int textureHeight() {
        return textureHeight;
    }

    /** Parts, every parent before its children. */
    public List<Part> parts() {
        return parts;
    }

    /** The rig of the parts, in the same order. */
    public Rig rig() {
        return rig;
    }

    /** Collects parts. */
    public static final class Builder {

        private final int textureWidth;
        private final int textureHeight;
        private final List<Part> parts = new ArrayList<>();
        private final Set<String> names = new HashSet<>();

        private Builder(int textureWidth, int textureHeight) {
            this.textureWidth = textureWidth;
            this.textureHeight = textureHeight;
        }

        /**
         * Adds a part.
         *
         * @param parent name of an earlier part, or {@code null} for the root
         * @throws IllegalArgumentException if the name is taken or the parent was not added before
         */
        public Builder part(String name, String parent, float pivotX, float pivotY, float pivotZ, Cuboid... cuboids) {
            if (!names.add(name)) {
                throw new IllegalArgumentException("Duplicate part: " + name);
            }
            if (parent != null && !names.contains(parent)) {
                throw new IllegalArgumentException("Parent '" + parent + "' of '" + name + "' must come first");
            }
            parts.add(new Part(name, parent, pivotX, pivotY, pivotZ, List.of(cuboids)));
            return this;
        }

        /** The specification. */
        public RigSpec build() {
            return new RigSpec(textureWidth, textureHeight, parts);
        }
    }

    /** A box that is not grown. */
    public static Cuboid box(int u, int v, float x, float y, float z, int sizeX, int sizeY, int sizeZ) {
        return new Cuboid(u, v, x, y, z, sizeX, sizeY, sizeZ, 0.0f);
    }
}
