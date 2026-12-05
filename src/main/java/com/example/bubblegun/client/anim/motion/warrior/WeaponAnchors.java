package com.example.bubblegun.client.anim.motion.warrior;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Where a warrior weapon is held and where it cuts, in its model's space: pixels, the grip at the origin, the
 * weapon along -z. Generated from the very boxes of its model by {@code tools/generate_warrior_assets.py}
 * ({@code item_models/blade_anchors.json}), so the swing trails, the blade-orientation checks of the animation
 * preview and the two-handed grips all follow the real shape of the weapon.
 *
 * <p>Plain Java, shared by the game and the animation preview.
 *
 * @param pivot   the weapon's balance point, which spinning moves turn it around
 * @param support where the second hand holds a two-handed weapon, or {@code null} for a one-handed one
 * @param forward the way the weapon points (unit)
 * @param blades  its striking parts; the first one's trail runs from the blade root to the blade tip
 */
public record WeaponAnchors(Point pivot, @Nullable Point support, Point forward, List<Blade> blades) {

    /** A point or direction in model pixels. */
    public record Point(float x, float y, float z) {
    }

    /**
     * One striking part.
     *
     * @param trail  the line its trail sweeps, from the inner end to the outer end (two or more points)
     * @param edges  its cutting edges (or striking faces), each from root to tip
     * @param evenly whether its trail is lit evenly along the line (a broad edge, a fist) rather than brightest
     *               at the outer end (a blade's tip)
     */
    public record Blade(List<Point> trail, List<Edge> edges, boolean evenly) {

        public Blade {
            if (trail.size() < 2) {
                throw new IllegalArgumentException("a trail line needs two or more points, got " + trail.size());
            }
            trail = List.copyOf(trail);
            edges = List.copyOf(edges);
        }

        /** The inner end of the trail line (the blade's root). */
        public Point root() {
            return trail.get(0);
        }

        /** The outer end of the trail line (the blade's tip). */
        public Point tip() {
            return trail.get(trail.size() - 1);
        }
    }

    /**
     * A cutting edge.
     *
     * @param points  points along it, from root to tip
     * @param normals at every point, the unit direction it cuts towards (out of the edge, in the blade's plane)
     */
    public record Edge(List<Point> points, List<Point> normals) {

        public Edge {
            if (points.size() < 2 || points.size() != normals.size()) {
                throw new IllegalArgumentException("an edge needs two or more points, each with a normal");
            }
            points = List.copyOf(points);
            normals = List.copyOf(normals);
        }
    }

    public WeaponAnchors {
        if (blades.isEmpty()) {
            throw new IllegalArgumentException("a weapon needs at least one blade");
        }
        blades = List.copyOf(blades);
    }

    /** The main blade's root (the inner end of its trail line). */
    public Point bladeRoot() {
        return blades.get(0).root();
    }

    /** The main blade's tip (the outer end of its trail line). */
    public Point bladeTip() {
        return blades.get(0).tip();
    }
}
