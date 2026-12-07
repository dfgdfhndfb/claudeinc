package com.example.bubblegun.client.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads Blockbench's "Bedrock Model" files ({@code .geo.json}, format version 1.12.0 or later) and bakes them into
 * a {@link GeoModel} in Minecraft's model conventions, so the result lines up with the game's own models and
 * textures painted for them.
 *
 * <p>The conversion from the file's space (y up, the ground at 0) to the game's model space (y down, 24 = the
 * ground): positions keep x and z and become {@code y' = 24 - y}; rotations keep their signs (Bedrock's left-handed
 * angles turn the same way the game's model angles do once y points down) and are applied Z, then Y, then X.
 * Box UVs are laid out exactly as the game lays out a model part's box (the same strips in the same places, and a
 * mirrored box mirrors them the same way), so a texture painted for a game model fits the same cubes here.
 * Faces named in a per-face UV map to the game's faces: the file's {@code east} is the game's west strip and its
 * {@code west} the game's east one (the file's x is mirrored against Blockbench's view).
 *
 * <p>Anything wrong is a {@link GeoFormatException} naming the file and the place in it; things that can be
 * carried on past (a second geometry in the file, say) go to the warnings callback.
 */
public final class GeoModelParser {

    /** The ground in model space: a y of 0 in the file is 24 pixels down in the game's model. */
    private static final float GROUND = 24.0f;
    private static final int[] MIN_FORMAT = {1, 12, 0};
    private static final float DEGREES = (float) (Math.PI / 180.0);

    /** The faces of a cube in the order the game builds them, with the file's name for each. */
    private enum Face {
        // The game's DOWN face is the top one once y points down; its UP face the bottom one.
        TOP("up", new int[] {5, 4, 0, 1}, 0.0f, -1.0f, 0.0f),
        BOTTOM("down", new int[] {2, 3, 7, 6}, 0.0f, 1.0f, 0.0f),
        // The game's west strip (-x) is the file's "east".
        MINUS_X("east", new int[] {0, 4, 7, 3}, -1.0f, 0.0f, 0.0f),
        NORTH("north", new int[] {1, 0, 3, 2}, 0.0f, 0.0f, -1.0f),
        PLUS_X("west", new int[] {5, 1, 2, 6}, 1.0f, 0.0f, 0.0f),
        SOUTH("south", new int[] {4, 5, 6, 7}, 0.0f, 0.0f, 1.0f);

        private final String fileName;
        private final int[] corners;
        private final float[] normal;

        Face(String fileName, int[] corners, float normalX, float normalY, float normalZ) {
            this.fileName = fileName;
            this.corners = corners;
            this.normal = new float[] {normalX, normalY, normalZ};
        }
    }

    private GeoModelParser() {
    }

    /**
     * Reads and bakes a model.
     *
     * @param source    the file's resource path, for messages
     * @param reader    the file's text
     * @param overrides layers for bones named in the model's layer config (may be empty)
     * @param warnings  receives problems that do not stop the model from loading
     * @throws GeoFormatException if the file cannot be read or is not a usable model
     */
    public static GeoModel parse(String source, Reader reader, Map<String, GeoLayer> overrides,
                                 Consumer<String> warnings) {
        return parse(source, reader, GeoLayerConfig.ofLayers(overrides), warnings);
    }

    /**
     * Reads and bakes a model with its surface config.
     *
     * @param source   the file's resource path, for messages
     * @param reader   the file's text
     * @param config   the model's layer config ({@link GeoLayerConfig#NONE} if it has none)
     * @param warnings receives problems that do not stop the model from loading
     * @throws GeoFormatException if the file cannot be read or is not a usable model
     */
    public static GeoModel parse(String source, Reader reader, GeoLayerConfig config, Consumer<String> warnings) {
        JsonElement root;
        try {
            root = JsonParser.parseReader(reader);
        } catch (JsonParseException exception) {
            throw new GeoFormatException(source, "not valid JSON: " + exception.getMessage(), exception);
        }
        return parse(source, root, config, warnings);
    }

    /** Reads a model from a reader, closing it. */
    public static GeoModel read(String source, Reader reader, Map<String, GeoLayer> overrides,
                                Consumer<String> warnings) throws IOException {
        try (reader) {
            return parse(source, reader, overrides, warnings);
        }
    }

    /**
     * Bakes a model from parsed JSON.
     *
     * @see #parse(String, Reader, Map, Consumer)
     */
    public static GeoModel parse(String source, JsonElement root, Map<String, GeoLayer> overrides,
                                 Consumer<String> warnings) {
        return parse(source, root, GeoLayerConfig.ofLayers(overrides), warnings);
    }

    /**
     * Bakes a model from parsed JSON with its surface config.
     *
     * @see #parse(String, Reader, GeoLayerConfig, Consumer)
     */
    public static GeoModel parse(String source, JsonElement root, GeoLayerConfig config, Consumer<String> warnings) {
        Json json = new Json(source);
        JsonObject file = json.object(root, "the file");
        String version = json.string(file, "format_version", "the file");
        if (!atLeast(version, MIN_FORMAT)) {
            throw new GeoFormatException(source, "format_version " + version
                    + " is not supported: export it from Blockbench as Bedrock Model 1.12.0 or later");
        }
        JsonArray geometries = json.array(file, "minecraft:geometry", "the file");
        if (geometries.isEmpty()) {
            throw new GeoFormatException(source, "minecraft:geometry is empty");
        }
        if (geometries.size() > 1) {
            warnings.accept(source + ": has " + geometries.size() + " geometries, only the first is used");
        }
        JsonObject geometry = json.object(geometries.get(0), "minecraft:geometry[0]");
        JsonObject description = json.object(json.required(geometry, "description", "geometry"), "description");
        String identifier = json.string(description, "identifier", "description");
        int textureWidth = json.positiveInt(description, "texture_width", "description");
        int textureHeight = json.positiveInt(description, "texture_height", "description");
        JsonArray boneArray = geometry.has("bones") ? json.array(geometry, "bones", "geometry") : new JsonArray();
        List<RawBone> raw = new ArrayList<>();
        Map<String, RawBone> byName = new HashMap<>();
        for (int index = 0; index < boneArray.size(); index++) {
            RawBone bone = readBone(json, boneArray.get(index), "bones[" + index + "]");
            if (byName.put(bone.name, bone) != null) {
                throw new GeoFormatException(source, "two bones are named \"" + bone.name + "\"");
            }
            raw.add(bone);
        }
        for (String overridden : config.exactNames()) {
            if (!byName.containsKey(overridden)) {
                warnings.accept(source + ": the layer config names a bone \"" + overridden + "\" the model lacks");
            }
        }
        List<RawBone> ordered = order(source, raw, byName);
        Map<String, Integer> indexOf = new HashMap<>();
        List<GeoBone> bones = new ArrayList<>(ordered.size());
        for (RawBone bone : ordered) {
            int parent = bone.parent == null ? -1 : indexOf.get(bone.parent);
            GeoLayer inherited = parent < 0 ? GeoLayer.CUTOUT : bones.get(parent).layer();
            GeoLayer layer = config.layer(bone.name).orElse(GeoLayer.fromSuffix(bone.name).orElse(inherited));
            List<GeoQuad> quads = new ArrayList<>();
            for (RawCube cube : bone.cubes) {
                bake(cube, bone, textureWidth, textureHeight, quads);
            }
            int index = bones.size();
            indexOf.put(bone.name, index);
            GeoSphere sphere = null;
            GeoLayerConfig.SphereStyle style = config.sphere(bone.name);
            if (style != null) {
                float reach = 0.0f;
                for (GeoQuad quad : quads) {
                    for (int corner = 0; corner < 4; corner++) {
                        for (int axis = 0; axis < 3; axis++) {
                            reach = Math.max(reach, Math.abs(quad.position(corner, axis)));
                        }
                    }
                }
                if (reach > 0.0f) {
                    sphere = new GeoSphere(reach, style.tint(), style.film());
                } else {
                    warnings.accept(source + ": bone \"" + bone.name + "\" should be a sphere but has no cubes to "
                            + "size it; it is left out");
                }
            }
            bones.add(new GeoBone(bone.name, index, parent, bone.pivot[0], GROUND - bone.pivot[1], bone.pivot[2],
                    bone.rotation[0] * DEGREES, bone.rotation[1] * DEGREES, bone.rotation[2] * DEGREES, quads,
                    layer, config.radialNormals(bone.name), config.lodDistance(bone.name), sphere));
        }
        return new GeoModel(identifier, textureWidth, textureHeight, bones);
    }

    /** A bone as written in the file (file space, degrees). */
    private record RawBone(String name, String parent, float[] pivot, float[] rotation, List<RawCube> cubes) {
    }

    /**
     * A cube as written in the file.
     *
     * @param faces per-face UVs by the file's face name ({u, v, width, height}), or null for a box UV
     */
    private record RawCube(float[] origin, float[] size, float inflate, boolean mirror, float[] boxUv,
                           Map<String, float[]> faces, float[] pivot, float[] rotation) {
    }

    private static RawBone readBone(Json json, JsonElement element, String where) {
        JsonObject bone = json.object(element, where);
        String name = json.string(bone, "name", where);
        String place = "bone \"" + name + "\"";
        String parent = bone.has("parent") ? json.string(bone, "parent", place) : null;
        float[] pivot = json.vector(bone, "pivot", 3, place, 0.0f);
        float[] rotation = json.vector(bone, "rotation", 3, place, 0.0f);
        boolean mirror = json.bool(bone, "mirror", place, false);
        float inflate = json.number(bone, "inflate", place, 0.0f);
        List<RawCube> cubes = new ArrayList<>();
        if (bone.has("cubes")) {
            JsonArray array = json.array(bone, "cubes", place);
            for (int index = 0; index < array.size(); index++) {
                cubes.add(readCube(json, array.get(index), place + " cubes[" + index + "]", mirror, inflate, pivot));
            }
        }
        return new RawBone(name, parent, pivot, rotation, cubes);
    }

    private static RawCube readCube(Json json, JsonElement element, String where, boolean boneMirror,
                                    float boneInflate, float[] bonePivot) {
        JsonObject cube = json.object(element, where);
        float[] origin = json.vector(cube, "origin", 3, where, Float.NaN);
        float[] size = json.vector(cube, "size", 3, where, Float.NaN);
        if (Float.isNaN(origin[0]) || Float.isNaN(size[0])) {
            throw new GeoFormatException(json.source, where + " needs an origin and a size");
        }
        float inflate = json.number(cube, "inflate", where, boneInflate);
        boolean mirror = json.bool(cube, "mirror", where, boneMirror);
        float[] pivot = cube.has("pivot") ? json.vector(cube, "pivot", 3, where, 0.0f) : bonePivot.clone();
        float[] rotation = json.vector(cube, "rotation", 3, where, 0.0f);
        JsonElement uv = cube.get("uv");
        if (uv == null || uv.isJsonArray()) {
            float[] box = uv == null ? new float[] {0.0f, 0.0f} : json.vector(cube, "uv", 2, where, 0.0f);
            return new RawCube(origin, size, inflate, mirror, box, null, pivot, rotation);
        }
        JsonObject faces = json.object(uv, where + " uv");
        Map<String, float[]> perFace = new HashMap<>();
        for (Face face : Face.values()) {
            if (!faces.has(face.fileName)) {
                continue;
            }
            String place = where + " uv." + face.fileName;
            JsonObject faceUv = json.object(faces.get(face.fileName), place);
            float[] at = json.vector(faceUv, "uv", 2, place, Float.NaN);
            if (Float.isNaN(at[0])) {
                throw new GeoFormatException(json.source, place + " needs a uv");
            }
            float[] extent = json.vector(faceUv, "uv_size", 2, place, 0.0f);
            perFace.put(face.fileName, new float[] {at[0], at[1], extent[0], extent[1]});
        }
        return new RawCube(origin, size, inflate, mirror, null, perFace, pivot, rotation);
    }

    /** The bones, parents before children; every parent must exist and no bone may be its own ancestor. */
    private static List<RawBone> order(String source, List<RawBone> bones, Map<String, RawBone> byName) {
        List<RawBone> ordered = new ArrayList<>(bones.size());
        Map<String, Boolean> placed = new HashMap<>();
        for (RawBone bone : bones) {
            place(source, bone, byName, placed, ordered, 0);
        }
        return ordered;
    }

    private static void place(String source, RawBone bone, Map<String, RawBone> byName, Map<String, Boolean> placed,
                              List<RawBone> ordered, int depth) {
        Boolean state = placed.get(bone.name);
        if (Boolean.TRUE.equals(state)) {
            return;
        }
        if (Boolean.FALSE.equals(state) || depth > byName.size()) {
            throw new GeoFormatException(source, "bone \"" + bone.name + "\" is its own ancestor");
        }
        placed.put(bone.name, false);
        if (bone.parent != null) {
            RawBone parent = byName.get(bone.parent);
            if (parent == null) {
                throw new GeoFormatException(source, "bone \"" + bone.name + "\" names a parent \"" + bone.parent
                        + "\" that does not exist");
            }
            place(source, parent, byName, placed, ordered, depth + 1);
        }
        placed.put(bone.name, true);
        ordered.add(bone);
    }

    /**
     * Bakes one cube into faces relative to its bone's pivot, in the game's model space, the way the game builds a
     * model part's box: the same corners, the same face order and the same UV strips.
     */
    private static void bake(RawCube cube, RawBone bone, int textureWidth, int textureHeight, List<GeoQuad> out) {
        float pivotX = bone.pivot[0];
        float pivotY = GROUND - bone.pivot[1];
        float pivotZ = bone.pivot[2];
        float sizeX = cube.size[0];
        float sizeY = cube.size[1];
        float sizeZ = cube.size[2];
        // The box's corner nearest the origin, in model space and relative to the bone's pivot.
        float minX = cube.origin[0] - pivotX;
        float minY = GROUND - (cube.origin[1] + sizeY) - pivotY;
        float minZ = cube.origin[2] - pivotZ;
        float x = minX - cube.inflate;
        float y = minY - cube.inflate;
        float z = minZ - cube.inflate;
        float f = minX + sizeX + cube.inflate;
        float g = minY + sizeY + cube.inflate;
        float h = minZ + sizeZ + cube.inflate;
        boolean mirror = cube.faces == null && cube.mirror;
        if (mirror) {
            float swap = f;
            f = x;
            x = swap;
        }
        float[][] corners = {
            {x, y, z}, {f, y, z}, {f, g, z}, {x, g, z},
            {x, y, h}, {f, y, h}, {f, g, h}, {x, g, h}
        };
        float[] rotation = cube.rotation;
        boolean rotated = rotation[0] != 0.0f || rotation[1] != 0.0f || rotation[2] != 0.0f;
        float[] center = {cube.pivot[0] - pivotX, GROUND - cube.pivot[1] - pivotY, cube.pivot[2] - pivotZ};
        for (Face face : Face.values()) {
            float[] uv = faceUv(cube, face, sizeX, sizeY, sizeZ);
            if (uv == null) {
                continue;
            }
            float u1 = uv[0] / textureWidth;
            float v1 = uv[1] / textureHeight;
            float u2 = uv[2] / textureWidth;
            float v2 = uv[3] / textureHeight;
            float[] corner = new float[12];
            float[] coords = {u2, v1, u1, v1, u1, v2, u2, v2};
            for (int index = 0; index < 4; index++) {
                // A mirrored box draws its faces' corners the other way round (the game reverses them).
                int from = mirror ? 3 - index : index;
                float[] point = corners[face.corners[from]];
                float[] placed = rotated ? GeoMath.rotateAbout(point, center, rotation[0] * DEGREES,
                        rotation[1] * DEGREES, rotation[2] * DEGREES) : point;
                corner[index * 3] = placed[0];
                corner[index * 3 + 1] = placed[1];
                corner[index * 3 + 2] = placed[2];
            }
            float[] uvs = new float[8];
            for (int index = 0; index < 4; index++) {
                int from = mirror ? 3 - index : index;
                uvs[index * 2] = coords[from * 2];
                uvs[index * 2 + 1] = coords[from * 2 + 1];
            }
            float[] normal = face.normal.clone();
            if (mirror) {
                normal[0] = -normal[0];
            }
            if (rotated) {
                normal = GeoMath.rotate(normal, rotation[0] * DEGREES, rotation[1] * DEGREES, rotation[2] * DEGREES);
            }
            out.add(new GeoQuad(corner, uvs, normal));
        }
    }

    /**
     * The UV rectangle of a face as the game's quad takes it ({u1, v1, u2, v2}, texture pixels), or null for a
     * face the cube leaves out. Box UVs use the game's strips; the bottom face's v runs upwards, as the game's
     * does.
     */
    private static float[] faceUv(RawCube cube, Face face, float sizeX, float sizeY, float sizeZ) {
        if (cube.faces != null) {
            float[] rect = cube.faces.get(face.fileName);
            if (rect == null) {
                return null;
            }
            float u = rect[0];
            float v = rect[1];
            return face == Face.BOTTOM ? new float[] {u, v + rect[3], u + rect[2], v}
                    : new float[] {u, v, u + rect[2], v + rect[3]};
        }
        float u = cube.boxUv[0];
        float v = cube.boxUv[1];
        float j = u;
        float k = u + sizeZ;
        float l = u + sizeZ + sizeX;
        float m = u + sizeZ + sizeX + sizeX;
        float n = u + sizeZ + sizeX + sizeZ;
        float o = u + sizeZ + sizeX + sizeZ + sizeX;
        float p = v;
        float q = v + sizeZ;
        float r = v + sizeZ + sizeY;
        return switch (face) {
            case TOP -> new float[] {k, p, l, q};
            case BOTTOM -> new float[] {l, q, m, p};
            case MINUS_X -> new float[] {j, q, k, r};
            case NORTH -> new float[] {k, q, l, r};
            case PLUS_X -> new float[] {l, q, n, r};
            case SOUTH -> new float[] {n, q, o, r};
        };
    }

    /**
     * Whether a version string ({@code 1.12.0}) is at least {@code minimum}.
     *
     * @return false for a version that is not dotted numbers
     */
    static boolean atLeast(String version, int[] minimum) {
        String[] parts = version.trim().split("\\.");
        for (int index = 0; index < minimum.length; index++) {
            int part;
            try {
                part = index < parts.length ? Integer.parseInt(parts[index]) : 0;
            } catch (NumberFormatException exception) {
                return false;
            }
            if (part != minimum[index]) {
                return part > minimum[index];
            }
        }
        return true;
    }

    /** Reading values out of the JSON, each failure a {@link GeoFormatException} saying where. */
    static final class Json {

        final String source;

        Json(String source) {
            this.source = source;
        }

        JsonObject object(JsonElement element, String where) {
            if (element == null || !element.isJsonObject()) {
                throw new GeoFormatException(source, where + " must be an object");
            }
            return element.getAsJsonObject();
        }

        JsonElement required(JsonObject object, String key, String where) {
            JsonElement value = object.get(key);
            if (value == null || value.isJsonNull()) {
                throw new GeoFormatException(source, where + " lacks \"" + key + "\"");
            }
            return value;
        }

        JsonArray array(JsonObject object, String key, String where) {
            JsonElement value = required(object, key, where);
            if (!value.isJsonArray()) {
                throw new GeoFormatException(source, where + "." + key + " must be an array");
            }
            return value.getAsJsonArray();
        }

        String string(JsonObject object, String key, String where) {
            JsonElement value = required(object, key, where);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                throw new GeoFormatException(source, where + "." + key + " must be a string");
            }
            return value.getAsString();
        }

        int positiveInt(JsonObject object, String key, String where) {
            float value = number(object, key, where, Float.NaN);
            if (Float.isNaN(value)) {
                throw new GeoFormatException(source, where + " lacks \"" + key + "\"");
            }
            if (value < 1.0f || value != Math.rint(value)) {
                throw new GeoFormatException(source, where + "." + key + " must be a positive whole number");
            }
            return (int) value;
        }

        float number(JsonObject object, String key, String where, float fallback) {
            JsonElement value = object.get(key);
            if (value == null || value.isJsonNull()) {
                return fallback;
            }
            return finite(value, where + "." + key);
        }

        boolean bool(JsonObject object, String key, String where, boolean fallback) {
            JsonElement value = object.get(key);
            if (value == null || value.isJsonNull()) {
                return fallback;
            }
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                throw new GeoFormatException(source, where + "." + key + " must be true or false");
            }
            return value.getAsBoolean();
        }

        /** An array of {@code length} numbers; every value {@code fallback} if the key is missing. */
        float[] vector(JsonObject object, String key, int length, String where, float fallback) {
            JsonElement value = object.get(key);
            float[] result = new float[length];
            if (value == null || value.isJsonNull()) {
                Arrays.fill(result, fallback);
                return result;
            }
            if (!value.isJsonArray() || value.getAsJsonArray().size() != length) {
                throw new GeoFormatException(source, where + "." + key + " must be an array of " + length
                        + " numbers");
            }
            JsonArray array = value.getAsJsonArray();
            for (int index = 0; index < length; index++) {
                result[index] = finite(array.get(index), where + "." + key + "[" + index + "]");
            }
            return result;
        }

        float finite(JsonElement value, String where) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                throw new GeoFormatException(source, where + " must be a number");
            }
            float number = value.getAsFloat();
            if (!Float.isFinite(number)) {
                throw new GeoFormatException(source, where + " must be a finite number");
            }
            return number;
        }
    }
}
