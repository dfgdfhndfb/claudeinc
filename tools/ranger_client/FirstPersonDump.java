import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.AnimationParameters;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoAnimationParser;
import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoLayerConfig;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoModelParser;
import com.example.bubblegun.client.geo.GeoParameter;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoQuad;
import com.example.bubblegun.client.ranger.logic.ArmReach;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.Placement;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Rotation;
import com.example.bubblegun.client.ranger.logic.Vec3;
import com.example.bubblegun.client.ranger.logic.WeaponPoseSolver;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Builds one first person frame of a ranger weapon the way {@code RangerFirstPerson} does, with the mod's own pure
 * code: the model baked by {@code GeoModelParser}, its pose from an {@code AnimationController} (a bow's
 * {@code draw} scrubbed by the draw, as {@code RangerWeaponAnimator} binds it), the weapon placed by
 * {@code WeaponPoseSolver} and turned into the model's space as {@code RangerModels.toWeaponSpace} does, the bones
 * placed as {@code GeoRenderer} places them, and the arms reaching with {@code ArmReach} for the grips.
 *
 * <p>The game's hand pass starts its matrix stack with the inverse camera rotation; the anchors read out of it are
 * brought back with the inverse of that base (the fix) or, with {@code --old}, taken as they are (the bug), so both
 * can be drawn. Output: the frame's quads in view space (x right, y up, the camera looking along -z), as JSON.
 *
 * <p>Arguments: {@code resourcesDir out.json weaponId aim draw yawDegrees pitchDegrees mirrored(0|1) old(0|1)}.
 * Development tool for the client; not shipped.
 */
public final class FirstPersonDump {

    private static final float PIXEL = 1.0f / 16.0f;
    private static final float GROUND = 24.0f;
    private static final Vec3 MAIN_SHOULDER = new Vec3(0.44f, -0.72f, 0.14f);
    private static final Vec3 OFF_SHOULDER = new Vec3(-0.46f, -0.74f, 0.12f);
    private static final Vec3 OFF_REST = new Vec3(-0.5f, -1.1f, -0.25f);
    private static final Vec3 RIGHT_HAND = new Vec3(-1.0f, 10.0f, -2.0f);
    private static final Vec3 LEFT_HAND = new Vec3(1.0f, 10.0f, -2.0f);
    private static final float ARM_SIZE = 0.8f;

    private FirstPersonDump() {
    }

    public static void main(String[] args) throws IOException {
        Path resources = Path.of(args[0]);
        String id = args[2];
        float aim = Float.parseFloat(args[3]);
        float draw = Float.parseFloat(args[4]);
        float yaw = Float.parseFloat(args[5]);
        float pitch = Float.parseFloat(args[6]);
        boolean mirrored = args[7].equals("1");
        boolean old = args[8].equals("1");
        WeaponCategory category = RangerRoster.find(id).orElseThrow().category();
        HoldStyle style = HoldStyle.of(category);

        GeoModel model = load(resources, id);
        Map<String, GeoAnimation> animations = animations(resources, id);
        GeoPose pose = pose(model, animations, id, category, draw);

        // The weapon's placement (RangerFirstPerson): eye and centre from the model's rest anchors.
        Vec3 muzzle = rest(model, "muzzle", new Vec3(0, 0, -0.75f));
        Vec3 eye = rest(model, "scope_eye", style.defaultEye().scale(PIXEL));
        Vec3 restLeft = rest(model, "grip_l", null);
        Placement placement = WeaponPoseSolver.solve(new WeaponPoseSolver.Input(style, eye,
                Vec3.ZERO.lerp(muzzle, 0.5f), mirrored, aim, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                RecoilSprings.Offset.NONE, -1.0f));

        // The hand pass's base: inverse camera rotation plus the view bob.
        Rotation camera = Rotation.aboutY((float) Math.toRadians(yaw))
                .then(Rotation.aboutX((float) Math.toRadians(pitch)));
        Placement base = new Placement(new Vec3(0.004f, -0.01f, 0.0f),
                new Rotation(-camera.x(), -camera.y(), -camera.z(), camera.w()), 1.0f);

        JsonArray quads = new JsonArray();
        Map<String, Vec3> recorded = new HashMap<>();
        float[][] matrices = bones(model, pose);
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
            float[] origin = apply(matrices[index], 0, 0, 0, 1);
            Vec3 local = weaponPoint(placement, origin);
            if (bone.name().equals("grip_r") || bone.name().equals("grip_l")) {
                recorded.put(bone.name(), base.apply(local));
            }
            if (!pose.visible(index) || bone.sphere() != null) {
                continue;
            }
            for (GeoQuad quad : bone.quads()) {
                JsonArray polygon = new JsonArray();
                for (int corner = 0; corner < 4; corner++) {
                    float[] point = apply(matrices[index], quad.position(corner, 0), quad.position(corner, 1),
                            quad.position(corner, 2), 1);
                    add(polygon, weaponPoint(placement, point));
                }
                quads.add(quad(polygon, bone.layer().name().toLowerCase()));
            }
        }

        // Arms (RangerArms): the anchors read back with the base's inverse (fixed) or as they are (old).
        float side = mirrored ? -1.0f : 1.0f;
        Vec3 mainGrip = read(base, recorded.getOrDefault("grip_r", base.apply(placement.apply(Vec3.ZERO))), old);
        armBox(quads, mirror(MAIN_SHOULDER, side), mainGrip, !mirrored, "arm");
        Vec3 offGrip = restLeft == null ? null : read(base, recorded.get("grip_l"), old);
        float offAmount = style.twoHanded() ? 1.0f : aim;
        if (offGrip != null && offAmount > 0.05f) {
            Vec3 grip = mirror(OFF_REST, side).lerp(offGrip, Math.min(1.0f, offAmount));
            armBox(quads, mirror(OFF_SHOULDER, side), grip, mirrored, "arm_off");
        }
        // Markers: where the grips really are on screen (base cancels against the model-view in the game).
        for (Map.Entry<String, Vec3> entry : recorded.entrySet()) {
            marker(quads, base.inverseApply(entry.getValue()), "grip");
        }

        JsonObject out = new JsonObject();
        out.add("quads", quads);
        out.addProperty("title", id + "  aim " + aim + "  draw " + draw + (old ? "  OLD" : "  FIXED"));
        Files.writeString(Path.of(args[1]), out.toString());
    }

    private static Vec3 read(Placement base, Vec3 recorded, boolean old) {
        return old ? recorded : base.inverseApply(recorded);
    }

    /** A model point (model space, pixels) drawn through toWeaponSpace and the placement, in view space. */
    private static Vec3 weaponPoint(Placement placement, float[] model) {
        // translate(0, 24/16, 0); scale(-1, -1, 1) with points in pixels.
        Vec3 weapon = new Vec3(-model[0] * PIXEL, (GROUND - model[1]) * PIXEL, model[2] * PIXEL);
        return placement.apply(weapon);
    }

    private static Vec3 rest(GeoModel model, String name, Vec3 fallback) {
        int index = model.boneIndex(name);
        if (index < 0) {
            return fallback;
        }
        GeoBone bone = model.bone(index);
        return new Vec3(-bone.pivotX() * PIXEL, (GROUND - bone.pivotY()) * PIXEL, bone.pivotZ() * PIXEL);
    }

    private static GeoPose pose(GeoModel model, Map<String, GeoAnimation> animations, String id,
                                WeaponCategory category, float draw) {
        AnimationController controller = new AnimationController(model);
        AnimationParameters parameters = new AnimationParameters();
        parameters.set(GeoParameter.DRAW, draw);
        GeoAnimation pull = animations.get("animation.ranger." + id + "." + (category == WeaponCategory.BOW
                ? "draw" : "charge"));
        if (pull != null && (category == WeaponCategory.BOW || draw > 0.0f)) {
            parameters.set(GeoParameter.CHARGE, draw);
            controller.layer("pull").play(pull).timeFrom(category == WeaponCategory.BOW ? GeoParameter.DRAW
                    : GeoParameter.CHARGE, pull.length());
        }
        GeoPose pose = new GeoPose(model.boneCount());
        controller.pose(0.0f, parameters, pose);
        return pose;
    }

    /** Bone matrices in model space, as GeoRenderer places them (pixels; turned Z, Y, X; scaled). */
    private static float[][] bones(GeoModel model, GeoPose pose) {
        float[][] matrices = new float[model.boneCount()][];
        for (int index = 0; index < model.boneCount(); index++) {
            GeoBone bone = model.bone(index);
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
            matrix = multiply(matrix, rotation(bone.rotX() + pose.rotationX(index),
                    bone.rotY() + pose.rotationY(index), bone.rotZ() + pose.rotationZ(index)));
            matrix = multiply(matrix, scale(pose.scaleX(index), pose.scaleY(index), pose.scaleZ(index)));
            matrices[index] = matrix;
        }
        return matrices;
    }

    /** The game's arm cuboid (and its sleeve, 0.25 larger) placed by ArmReach. */
    private static void armBox(JsonArray quads, Vec3 shoulder, Vec3 grip, boolean right, String kind) {
        ArmReach.Arm arm = ArmReach.reach(shoulder, grip, right ? RIGHT_HAND : LEFT_HAND, ARM_SIZE, Vec3.UP);
        float x0 = right ? -3.0f : -1.0f;
        box(quads, arm, x0, -2.0f, -2.0f, x0 + 4.0f, 10.0f, 2.0f, kind);
        marker(quads, arm.apply(right ? RIGHT_HAND : LEFT_HAND), "hand");
    }

    private static void box(JsonArray quads, ArmReach.Arm arm, float x0, float y0, float z0, float x1, float y1,
                            float z1, String kind) {
        float[][] corners = new float[8][];
        for (int i = 0; i < 8; i++) {
            corners[i] = new float[] {(i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1};
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        for (int[] face : faces) {
            JsonArray polygon = new JsonArray();
            for (int corner : face) {
                add(polygon, arm.apply(new Vec3(corners[corner][0], corners[corner][1], corners[corner][2])));
            }
            quads.add(quad(polygon, kind));
        }
    }

    private static void marker(JsonArray quads, Vec3 at, String kind) {
        float size = 0.012f;
        float[][] square = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        JsonArray polygon = new JsonArray();
        for (float[] corner : square) {
            add(polygon, at.add(new Vec3(corner[0] * size, corner[1] * size, 0.0f)));
        }
        quads.add(quad(polygon, kind));
    }

    private static JsonObject quad(JsonArray polygon, String kind) {
        JsonObject quad = new JsonObject();
        quad.add("p", polygon);
        quad.addProperty("kind", kind);
        return quad;
    }

    private static void add(JsonArray polygon, Vec3 point) {
        JsonArray coordinates = new JsonArray();
        coordinates.add(point.x());
        coordinates.add(point.y());
        coordinates.add(point.z());
        polygon.add(coordinates);
    }

    private static Vec3 mirror(Vec3 point, float side) {
        return new Vec3(point.x() * side, point.y(), point.z());
    }

    private static GeoModel load(Path resources, String id) throws IOException {
        Path geo = resources.resolve("assets/bubblegun/geo/ranger/" + id + ".geo.json");
        Path layers = resources.resolve("assets/bubblegun/geo/ranger/" + id + ".layers.json");
        GeoLayerConfig config = GeoLayerConfig.NONE;
        if (Files.exists(layers)) {
            try (Reader reader = Files.newBufferedReader(layers, StandardCharsets.UTF_8)) {
                config = GeoLayerConfig.parse(layers.toString(), JsonParser.parseReader(reader), warning -> { });
            }
        }
        try (Reader reader = Files.newBufferedReader(geo, StandardCharsets.UTF_8)) {
            return GeoModelParser.parse(geo.toString(), reader, config, warning -> { });
        }
    }

    private static Map<String, GeoAnimation> animations(Path resources, String id) throws IOException {
        Path file = resources.resolve("assets/bubblegun/animations/ranger/" + id + ".animation.json");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return GeoAnimationParser.parse(file.toString(), reader, warning -> { });
        }
    }

    private static float[] translation(float x, float y, float z) {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1};
    }

    private static float[] scale(float x, float y, float z) {
        return new float[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1};
    }

    /** Rotation applied Z, then Y, then X to the matrices (as {@code rotationZYX}). */
    private static float[] rotation(float x, float y, float z) {
        return multiply(multiply(axis(2, z), axis(1, y)), axis(0, x));
    }

    private static float[] axis(int which, float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        return switch (which) {
            case 0 -> new float[] {1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1};
            case 1 -> new float[] {c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1};
            default -> new float[] {c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        };
    }

    /** Column-major a * b. */
    private static float[] multiply(float[] a, float[] b) {
        float[] out = new float[16];
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0;
                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[column * 4 + k];
                }
                out[column * 4 + row] = sum;
            }
        }
        return out;
    }

    /** The matrix's units are model pixels; positions come out in pixels. */
    private static float[] apply(float[] m, float x, float y, float z, float w) {
        return new float[] {
            m[0] * x + m[4] * y + m[8] * z + m[12] * w,
            m[1] * x + m[5] * y + m[9] * z + m[13] * w,
            m[2] * x + m[6] * y + m[10] * z + m[14] * w};
    }
}
