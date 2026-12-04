package com.example.bubblegun.client.anim;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The named parts an animation moves, e.g. {@code main_arm}, {@code support_arm} and {@code body} of a creature
 * holding the mop. Poses and clips are made for one rig and address its parts by index.
 */
public final class Rig {

    private final List<String> parts;
    private final Map<String, Integer> indices = new HashMap<>();

    private Rig(List<String> parts) {
        this.parts = List.copyOf(parts);
        for (int i = 0; i < this.parts.size(); i++) {
            if (indices.put(this.parts.get(i), i) != null) {
                throw new IllegalArgumentException("Duplicate part in rig: " + this.parts.get(i));
            }
        }
    }

    /**
     * A rig of the given parts.
     *
     * @throws IllegalArgumentException if a name is repeated or there are no parts
     */
    public static Rig of(String... parts) {
        return of(List.of(parts));
    }

    /**
     * A rig of the given parts.
     *
     * @throws IllegalArgumentException if a name is repeated or there are no parts
     */
    public static Rig of(List<String> parts) {
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("A rig needs at least one part");
        }
        return new Rig(parts);
    }

    /**
     * Index of a part.
     *
     * @throws IllegalArgumentException if the rig has no such part (a programming error in a clip)
     */
    public int part(String name) {
        Integer index = indices.get(name);
        if (index == null) {
            throw new IllegalArgumentException("No part '" + name + "' in rig " + parts);
        }
        return index;
    }

    /** Number of parts. */
    public int size() {
        return parts.size();
    }

    /** Name of the part with this index. */
    public String name(int index) {
        return parts.get(index);
    }
}
