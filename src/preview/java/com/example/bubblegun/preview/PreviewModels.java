package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.RigSpec;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Models the preview needs besides the mod's own rigs: a stand-in player (the vanilla biped proportions, flat
 * colours), the mop handle read from its generated geometry file, and plain item models read from their JSON.
 */
final class PreviewModels {

    /** The vanilla player model's boxes and pivots; texture size is irrelevant (drawn in flat colours). */
    static final RigSpec BIPED = RigSpec.builder(64, 64)
            .part("body", null, 0.0f, 0.0f, 0.0f, RigSpec.box(0, 0, -4, 0, -2, 8, 12, 4))
            .part("head", null, 0.0f, 0.0f, 0.0f, RigSpec.box(0, 0, -4, -8, -4, 8, 8, 8))
            .part("right_arm", null, -5.0f, 2.0f, 0.0f, RigSpec.box(0, 0, -3, -2, -2, 4, 12, 4))
            .part("left_arm", null, 5.0f, 2.0f, 0.0f, RigSpec.box(0, 0, -1, -2, -2, 4, 12, 4))
            .part("right_leg", null, -1.9f, 12.0f, 0.0f, RigSpec.box(0, 0, -2, 0, -2, 4, 12, 4))
            .part("left_leg", null, 1.9f, 12.0f, 0.0f, RigSpec.box(0, 0, -2, 0, -2, 4, 12, 4))
            .build();

    /** Flat colours of the stand-in player. */
    static int bipedColor(String part) {
        return switch (part) {
            case "head" -> 0xFFE2B48C;
            case "body" -> 0xFF3F8FCC;
            case "right_arm", "left_arm" -> 0xFFD6A27A;
            default -> 0xFF2E3A6B;
        };
    }

    /** A box model loaded from the mod's generated geometry, with its rest rotations and texture. */
    record LoadedRig(RigSpec spec, Pose rest, SoftRenderer.Texture texture) {
    }

    /** One element of a JSON item model: a box in 0..16 coordinates and a colour per face. */
    record Element(double[] from, double[] to, int[] faceColors) {
    }

    private PreviewModels() {
    }

    /**
     * Loads the mop handle ({@code item_models/bubble_mop.json}, groups handle and glass) and its texture.
     *
     * @throws IOException if a file is missing or broken
     */
    static LoadedRig mopHandle(Path assets) throws IOException {
        Map<String, Object> root = MiniJson.object(MiniJson.read(assets.resolve("item_models/bubble_mop.json")),
                "mop geometry");
        int width = (int) MiniJson.number(root.get("texture_width"), "texture_width");
        int height = (int) MiniJson.number(root.get("texture_height"), "texture_height");
        Map<String, Object> groups = MiniJson.object(root.get("groups"), "groups");
        RigSpec.Builder spec = RigSpec.builder(width, height);
        List<double[]> rotations = new ArrayList<>();
        int index = 0;
        for (String group : List.of("handle", "glass", "glow")) {
            if (!groups.containsKey(group)) {
                continue;
            }
            for (Object entry : MiniJson.array(groups.get(group), group)) {
                Map<String, Object> box = MiniJson.object(entry, "box");
                double[] uv = numbers(box.get("uv"), 2);
                double[] pivot = numbers(box.get("pivot"), 3);
                double[] from = numbers(box.get("from"), 3);
                double[] size = numbers(box.get("size"), 3);
                double inflate = box.containsKey("inflate") ? MiniJson.number(box.get("inflate"), "inflate") : 0.0;
                spec.part("box_" + index++, null, (float) pivot[0], (float) pivot[1], (float) pivot[2],
                        new RigSpec.Cuboid((int) uv[0], (int) uv[1], (float) from[0], (float) from[1], (float) from[2],
                                (int) size[0], (int) size[1], (int) size[2], (float) inflate));
                rotations.add(numbers(box.get("rotation"), 3));
            }
        }
        RigSpec built = spec.build();
        Pose rest = new Pose(built.rig());
        for (int i = 0; i < rotations.size(); i++) {
            rest.set(i, Channel.PITCH, (float) rotations.get(i)[0]);
            rest.set(i, Channel.YAW, (float) rotations.get(i)[1]);
            rest.set(i, Channel.ROLL, (float) rotations.get(i)[2]);
        }
        SoftRenderer.Texture texture = SoftRenderer.Texture.load(assets.resolve("textures/item/bubble_mop_model.png"));
        return new LoadedRig(built, rest, texture);
    }

    /**
     * Loads the boxes of a JSON item model, each face coloured by the average of its texture area.
     *
     * @throws IOException if a file is missing or broken
     */
    static List<Element> itemElements(Path assets, String model, String texture) throws IOException {
        Map<String, Object> root = MiniJson.object(MiniJson.read(assets.resolve("models/item/" + model + ".json")),
                model);
        SoftRenderer.Texture image = SoftRenderer.Texture.load(assets.resolve("textures/item/" + texture + ".png"));
        List<Element> elements = new ArrayList<>();
        for (Object entry : MiniJson.array(root.get("elements"), "elements")) {
            Map<String, Object> element = MiniJson.object(entry, "element");
            Map<String, Object> faces = MiniJson.object(element.get("faces"), "faces");
            int[] colors = new int[6];
            String[] directions = {"down", "up", "west", "north", "east", "south"};
            int fallback = 0xFFB0C4DE;
            for (int i = 0; i < directions.length; i++) {
                colors[i] = faces.containsKey(directions[i])
                        ? averageColor(image, numbers(MiniJson.object(faces.get(directions[i]), "face").get("uv"), 4))
                        : fallback;
            }
            elements.add(new Element(numbers(element.get("from"), 3), numbers(element.get("to"), 3), colors));
        }
        return elements;
    }

    /** Draws item model elements (0..16 coordinates, centred like the game's item renderer). */
    static void drawElements(SoftRenderer renderer, List<Element> elements, Mat4 transform) {
        double unit = 1.0 / 16.0;
        for (Element element : elements) {
            double x0 = element.from()[0] * unit - 0.5;
            double y0 = element.from()[1] * unit - 0.5;
            double z0 = element.from()[2] * unit - 0.5;
            double x1 = element.to()[0] * unit - 0.5;
            double y1 = element.to()[1] * unit - 0.5;
            double z1 = element.to()[2] * unit - 0.5;
            double[] a = transform.apply(x0, y0, z0);
            double[] b = transform.apply(x1, y0, z0);
            double[] c = transform.apply(x1, y1, z0);
            double[] d = transform.apply(x0, y1, z0);
            double[] e = transform.apply(x0, y0, z1);
            double[] f = transform.apply(x1, y0, z1);
            double[] g = transform.apply(x1, y1, z1);
            double[] h = transform.apply(x0, y1, z1);
            int[] colors = element.faceColors();
            renderer.quad(new double[][] {a, b, f, e}, null, null, colors[0], SoftRenderer.Material.OPAQUE);
            renderer.quad(new double[][] {d, h, g, c}, null, null, colors[1], SoftRenderer.Material.OPAQUE);
            renderer.quad(new double[][] {a, e, h, d}, null, null, colors[2], SoftRenderer.Material.OPAQUE);
            renderer.quad(new double[][] {a, d, c, b}, null, null, colors[3], SoftRenderer.Material.OPAQUE);
            renderer.quad(new double[][] {b, c, g, f}, null, null, colors[4], SoftRenderer.Material.OPAQUE);
            renderer.quad(new double[][] {e, f, g, h}, null, null, colors[5], SoftRenderer.Material.OPAQUE);
        }
    }

    /** Draws the mop: the textured handle and a translucent stand-in for the simulated fiber head. */
    static void drawMop(SoftRenderer renderer, LoadedRig handle, Mat4 transform) {
        BoxMesh.draw(renderer, handle.spec(), handle.rest(), transform, handle.texture(), part -> 0xFFFFFFFF,
                SoftRenderer.Material.TRANSLUCENT, Set.of());
        double[][] head = {{-3.5, 3.5}, {-3.5, 3.5}, {-46.0, -35.0}};
        double unit = 1.0 / 16.0;
        double[] lo = {head[0][0] * unit, head[1][0] * unit, head[2][0] * unit};
        double[] hi = {head[0][1] * unit, head[1][1] * unit, head[2][1] * unit};
        double[][] corners = new double[8][];
        for (int i = 0; i < 8; i++) {
            corners[i] = transform.apply((i & 1) == 0 ? lo[0] : hi[0], (i & 2) == 0 ? lo[1] : hi[1],
                    (i & 4) == 0 ? lo[2] : hi[2]);
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}};
        for (int[] face : faces) {
            renderer.quad(new double[][] {corners[face[0]], corners[face[1]], corners[face[2]], corners[face[3]]},
                    null, null, 0xB4C8F0FA, SoftRenderer.Material.TRANSLUCENT);
        }
    }

    private static int averageColor(SoftRenderer.Texture texture, double[] uv) {
        int x0 = (int) Math.floor(Math.min(uv[0], uv[2]) / 16.0 * texture.width());
        int x1 = (int) Math.ceil(Math.max(uv[0], uv[2]) / 16.0 * texture.width());
        int y0 = (int) Math.floor(Math.min(uv[1], uv[3]) / 16.0 * texture.height());
        int y1 = (int) Math.ceil(Math.max(uv[1], uv[3]) / 16.0 * texture.height());
        long r = 0;
        long g = 0;
        long b = 0;
        long count = 0;
        for (int y = Math.max(0, y0); y < Math.min(texture.height(), Math.max(y1, y0 + 1)); y++) {
            for (int x = Math.max(0, x0); x < Math.min(texture.width(), Math.max(x1, x0 + 1)); x++) {
                int color = texture.argb()[y * texture.width() + x];
                if ((color >>> 24) < 16) {
                    continue;
                }
                r += (color >> 16) & 0xFF;
                g += (color >> 8) & 0xFF;
                b += color & 0xFF;
                count++;
            }
        }
        if (count == 0) {
            return 0xFFB0C4DE;
        }
        return 0xFF000000 | (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
    }

    private static double[] numbers(Object value, int count) throws IOException {
        List<Object> list = MiniJson.array(value, "numbers");
        if (list.size() < count) {
            throw new IOException("Expected " + count + " numbers, got " + list.size());
        }
        double[] result = new double[count];
        for (int i = 0; i < count; i++) {
            result[i] = MiniJson.number(list.get(i), "number");
        }
        return result;
    }
}
