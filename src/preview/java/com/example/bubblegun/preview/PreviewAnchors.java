package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The blade anchors of the warrior weapons ({@code item_models/blade_anchors.json}) for the preview. */
final class PreviewAnchors {

    private PreviewAnchors() {
    }

    /**
     * The anchors of one weapon model, or {@code null} if it has none.
     *
     * @param assets the mod's asset folder ({@code assets/bubblegun})
     * @throws IOException if the file cannot be read or is malformed
     */
    @Nullable
    static WeaponAnchors load(Path assets, String modelId) throws IOException {
        Path file = assets.resolve("item_models/blade_anchors.json");
        if (!Files.exists(file)) {
            return null;
        }
        Map<String, Object> root = MiniJson.object(MiniJson.read(file), "root");
        Object entry = root.get(modelId);
        if (entry == null) {
            return null;
        }
        Map<String, Object> json = MiniJson.object(entry, modelId);
        List<WeaponAnchors.Blade> blades = new ArrayList<>();
        for (Object bladeValue : MiniJson.array(json.get("blades"), "blades")) {
            Map<String, Object> blade = MiniJson.object(bladeValue, "blade");
            List<WeaponAnchors.Edge> edges = new ArrayList<>();
            for (Object edgeValue : MiniJson.array(blade.get("edges"), "edges")) {
                Map<String, Object> edge = MiniJson.object(edgeValue, "edge");
                edges.add(new WeaponAnchors.Edge(points(edge.get("points")), points(edge.get("normals"))));
            }
            blades.add(new WeaponAnchors.Blade(points(blade.get("trail")), edges, "edge".equals(blade.get("mode"))));
        }
        Object support = json.get("support");
        return new WeaponAnchors(point(json.get("pivot")), support == null ? null : point(support),
                point(json.get("forward")), blades);
    }

    private static List<WeaponAnchors.Point> points(Object value) throws IOException {
        List<WeaponAnchors.Point> list = new ArrayList<>();
        for (Object point : MiniJson.array(value, "points")) {
            list.add(point(point));
        }
        return list;
    }

    private static WeaponAnchors.Point point(Object value) throws IOException {
        List<Object> coordinates = MiniJson.array(value, "point");
        if (coordinates.size() != 3) {
            throw new IOException("a point needs 3 coordinates, got " + coordinates.size());
        }
        return new WeaponAnchors.Point((float) MiniJson.number(coordinates.get(0), "x"),
                (float) MiniJson.number(coordinates.get(1), "y"), (float) MiniJson.number(coordinates.get(2), "z"));
    }
}
