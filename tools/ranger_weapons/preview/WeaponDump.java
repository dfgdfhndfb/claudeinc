import com.example.bubblegun.client.geo.BoneAnimation;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoAnimationParser;
import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoLayerConfig;
import com.example.bubblegun.client.geo.GeoMath;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoModelParser;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoQuad;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bakes ranger weapon models with the mod's own parsers (geo, layer config, animations) and writes their quads,
 * spheres and anchors as JSON for the WebGL preview (tools/summoner_armor/preview/armor.html, run by render.js).
 * Development tool for tools/ranger_weapons.
 *
 * <p>Output space is the item's block space the game draws (GeoItemRenderer): x and y as in the file, z turned
 * over, so the barrel (the file's -z) points to +z; units are blocks, the grip at the origin.
 *
 * <p>Arguments: {@code resourcesDir out.json} then one or more
 * {@code model|animation@time[,animation@time...]|dx,dy,dz[,scale[,zScale]]} specs ({@code -} for no animation).
 * Animations are sampled straight from their tracks at the given time, so a scrolled animation (a bow's draw) can be
 * posed at any progress. Warnings from the parsers go to stderr prefixed with WARN, so the caller can fail on them.
 */
public final class WeaponDump {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final float GROUND = 24.0f;
    private static final Set<String> ANCHORS = Set.of("grip_r", "grip_l", "muzzle", "eject", "scope_eye");

    private WeaponDump() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 3) {
            throw new IllegalArgumentException("usage: WeaponDump resourcesDir out.json model|anims|offset ...");
        }
        Path resources = Path.of(args[0]);
        // The ranger's weapons and projectiles, the ultimates' and the warriors' geo models (../ultimate/<name>).
        Map<String, GeoAnimation> animations = loadAnimations(resources.resolve("assets/bubblegun/animations/ranger"));
        animations.putAll(loadAnimations(resources.resolve("assets/bubblegun/animations/ultimate")));
        animations.putAll(loadAnimations(resources.resolve("assets/bubblegun/animations/warrior")));
        JsonArray quads = new JsonArray();
        JsonArray spheres = new JsonArray();
        JsonArray anchors = new JsonArray();
        for (int index = 2; index < args.length; index++) {
            String[] spec = args[index].split("\\|", -1);
            if (spec.length != 3) {
                throw new IllegalArgumentException("a model spec is model|animations|dx,dy,dz: " + args[index]);
            }
            String[] offsetText = spec[2].split(",");
            // dx,dy,dz and, optionally, a scale about the file's origin (a part drawn larger or smaller), and a
            // scale of its own along z (a part stretched or squashed along its length; the first scale by default).
            float scale = offsetText.length > 3 ? Float.parseFloat(offsetText[3]) : 1.0f;
            float[] offset = {Float.parseFloat(offsetText[0]), Float.parseFloat(offsetText[1]),
                Float.parseFloat(offsetText[2]), scale,
                offsetText.length > 4 ? Float.parseFloat(offsetText[4]) : scale};
            dump(resources, spec[0], spec[1], offset, animations, quads, spheres, anchors);
        }
        JsonObject out = new JsonObject();
        out.add("quads", quads);
        out.add("spheres", spheres);
        out.add("anchors", anchors);
        Files.writeString(Path.of(args[1]), out.toString());
    }

    private static Map<String, GeoAnimation> loadAnimations(Path directory) throws IOException {
        Map<String, GeoAnimation> result = new HashMap<>();
        if (!Files.isDirectory(directory)) {
            return result;
        }
        List<Path> files;
        try (var stream = Files.walk(directory)) {
            files = stream.filter(path -> path.toString().endsWith(".animation.json")).toList();
        }
        for (Path file : files) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                result.putAll(GeoAnimationParser.parse(file.toString(), reader,
                        warning -> System.err.println("WARN anim " + warning)));
            }
        }
        return result;
    }

    private static void dump(Path resources, String name, String animationSpec, float[] offset,
                             Map<String, GeoAnimation> animations, JsonArray quads, JsonArray spheres,
                             JsonArray anchors) throws IOException {
        Path geo = resources.resolve("assets/bubblegun/geo/ranger/" + name + ".geo.json");
        Path layers = resources.resolve("assets/bubblegun/geo/ranger/" + name + ".layers.json");
        GeoLayerConfig config;
        try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
            config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader),
                    warning -> System.err.println("WARN layers " + warning));
        }
        GeoModel model;
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            model = GeoModelParser.parse(geo.toString(), reader, config,
                    warning -> System.err.println("WARN geo " + warning));
        }
        GeoPose pose = new GeoPose(model.boneCount());
        if (!animationSpec.equals("-")) {
            float[] sample = new float[3];
            for (String one : animationSpec.split(",")) {
                String[] parts = one.split("@");
                GeoAnimation animation = animations.get(parts[0]);
                if (animation == null) {
                    System.err.println("WARN missing animation " + parts[0]);
                    continue;
                }
                float time = parts.length > 1 ? Float.parseFloat(parts[1]) : 0.0f;
                for (BoneAnimation track : animation.bones()) {
                    if (!model.hasBone(track.bone())) {
                        System.err.println("WARN " + parts[0] + " moves a bone the model lacks: " + track.bone());
                        continue;
                    }
                    int bone = model.boneIndex(track.bone());
                    if (track.rotation() != null) {
                        track.rotation().sample(time, sample);
                        pose.rotate(bone, sample[0], sample[1], sample[2]);
                    }
                    if (track.position() != null) {
                        track.position().sample(time, sample);
                        pose.move(bone, sample[0], sample[1], sample[2]);
                    }
                    if (track.scale() != null) {
                        track.scale().sample(time, sample);
                        pose.scale(bone, sample[0], sample[1], sample[2]);
                    }
                }
            }
        }
        float[][] matrices = new float[model.boneCount()][];
        boolean[] hidden = new boolean[model.boneCount()];
        // The parser lists parents before their children.
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
            hidden[index] = !pose.visible(index) || (!bone.isRoot() && hidden[bone.parent()]);
            float[] matrix;
            if (bone.isRoot()) {
                matrix = translation(bone.pivotX() + pose.positionX(index), bone.pivotY() + pose.positionY(index),
                        bone.pivotZ() + pose.positionZ(index));
            } else {
                GeoBone parent = model.bone(bone.parent());
                matrix = multiply(matrices[bone.parent()], translation(
                        bone.pivotX() - parent.pivotX() + pose.positionX(index),
                        bone.pivotY() - parent.pivotY() + pose.positionY(index),
                        bone.pivotZ() - parent.pivotZ() + pose.positionZ(index)));
            }
            matrix = multiply(matrix, rotation(bone.rotX() + pose.rotationX(index), bone.rotY() + pose.rotationY(index),
                    bone.rotZ() + pose.rotationZ(index)));
            matrix = multiply(matrix, scale(pose.scaleX(index), pose.scaleY(index), pose.scaleZ(index)));
            matrices[index] = matrix;
            if (hidden[index]) {
                continue;
            }
            float[] origin = apply(matrix, 0, 0, 0, 1);
            if (ANCHORS.contains(bone.name())) {
                JsonObject anchor = new JsonObject();
                anchor.addProperty("name", bone.name());
                anchor.addProperty("model", name);
                anchor.add("p", world(origin, offset));
                anchors.add(anchor);
            }
            if (bone.sphere() != null) {
                float factor = (float) Math.sqrt(matrix[0] * matrix[0] + matrix[4] * matrix[4] + matrix[8] * matrix[8]);
                if (factor < 1e-4f) {
                    continue;
                }
                JsonObject sphere = new JsonObject();
                sphere.add("c", world(origin, offset));
                sphere.addProperty("r", bone.sphere().radius() * PIXEL * factor * Math.max(offset[3], offset[4]));
                sphere.addProperty("tint", Integer.toUnsignedString(bone.sphere().tint()));
                sphere.addProperty("film", bone.sphere().film());
                sphere.addProperty("bone", bone.name());
                spheres.add(sphere);
                continue;
            }
            for (GeoQuad quad : bone.quads()) {
                JsonObject out = new JsonObject();
                out.addProperty("layer", bone.layer().name());
                out.addProperty("bone", bone.name());
                JsonArray positions = new JsonArray();
                JsonArray uvs = new JsonArray();
                JsonArray normals = new JsonArray();
                JsonArray phases = new JsonArray();
                float[] normal = apply(matrix, quad.normalX(), quad.normalY(), quad.normalZ(), 0);
                float length = (float) Math.sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]);
                if (length < 1e-6f) {
                    continue;
                }
                for (int corner = 0; corner < 4; corner++) {
                    float[] point = apply(matrix, quad.position(corner, 0), quad.position(corner, 1),
                            quad.position(corner, 2), 1);
                    positions.addAll(world(point, offset));
                    uvs.add(quad.u(corner));
                    uvs.add(quad.v(corner));
                    normals.add(normal[0] / length);
                    normals.add(-normal[1] / length);
                    normals.add(-normal[2] / length);
                    phases.add(Math.max(0, Math.round(4096 - (GROUND - point[1]) * 4f)));
                }
                out.add("p", positions);
                out.add("uv", uvs);
                out.add("n", normals);
                out.add("ph", phases);
                out.addProperty("tex", name);
                quads.add(out);
            }
        }
    }

    /**
     * A model-space point (pixels, y down, ground 24) in the item's block space (blocks), scaled about the file's
     * origin ({@code offset[3]} across, {@code offset[4]} along z) and moved by {@code offset[0..2]}.
     */
    private static JsonArray world(float[] point, float[] offset) {
        JsonArray array = new JsonArray();
        array.add(point[0] * PIXEL * offset[3] + offset[0]);
        array.add((GROUND - point[1]) * PIXEL * offset[3] + offset[1]);
        array.add(-point[2] * PIXEL * offset[4] + offset[2]);
        return array;
    }

    private static float[] multiply(float[] a, float[] b) {
        float[] result = new float[16];
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 4; column++) {
                float sum = 0;
                for (int k = 0; k < 4; k++) {
                    sum += a[row * 4 + k] * b[k * 4 + column];
                }
                result[row * 4 + column] = sum;
            }
        }
        return result;
    }

    private static float[] identity() {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    private static float[] translation(float x, float y, float z) {
        float[] matrix = identity();
        matrix[3] = x;
        matrix[7] = y;
        matrix[11] = z;
        return matrix;
    }

    private static float[] scale(float x, float y, float z) {
        float[] matrix = identity();
        matrix[0] = x;
        matrix[5] = y;
        matrix[10] = z;
        return matrix;
    }

    private static float[] rotation(float x, float y, float z) {
        float[] ex = GeoMath.rotate(new float[] {1, 0, 0}, x, y, z);
        float[] ey = GeoMath.rotate(new float[] {0, 1, 0}, x, y, z);
        float[] ez = GeoMath.rotate(new float[] {0, 0, 1}, x, y, z);
        return new float[] {ex[0], ey[0], ez[0], 0, ex[1], ey[1], ez[1], 0, ex[2], ey[2], ez[2], 0, 0, 0, 0, 1};
    }

    private static float[] apply(float[] m, float x, float y, float z, float w) {
        return new float[] {m[0] * x + m[1] * y + m[2] * z + m[3] * w, m[4] * x + m[5] * y + m[6] * z + m[7] * w,
            m[8] * x + m[9] * y + m[10] * z + m[11] * w};
    }
}
