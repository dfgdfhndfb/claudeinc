package com.example.bubblegun.client.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads effect files ({@code assets/<namespace>/fx/<name>.json}) into {@link FxEffect}s. Every mistake is an
 * {@link FxFormatException} naming the file and the place in it ({@code emitters[1].particle.size: ...}).
 *
 * <p>The format, with defaults:
 * <pre>{@code
 * {
 *   "emitters": [{
 *     "shape": "point" | {"type": "sphere|ring|cone|entity|point", "radius": 0, "surface": false,
 *                         "angle": 30 (degrees, cone), "axis": [0, 1, 0]},
 *     "mode": "burst" | "stream",  "count": 1 or [min, max],  "rate": per second,  "duration": 0,  "delay": 0,
 *     "particle": {
 *       "type": "sprite" | "bubble" | "ribbon" | "shell",   "lifetime": seconds or [min, max] (required),
 *       "texture": "spark" (textures/fx/spark.png of the file's namespace) or "namespace:path.png",
 *       "material": "additive" | "emissive" | "iridescent" | "translucent" (bubbles: iridescent),
 *       "size": curve (0.2),  "color": colour curve (white),  "alpha": curve (1),
 *       "glow": 1,  "shimmer": 1,  "thickness": 380 (nanometres),  "pattern": "plain" | "hex" (shells),
 *       "speed": [min, max] (0),  "direction": "outward" | "random" | "aim" | [x, y, z],  "spread": 0 (degrees),
 *       "inherit": 0,  "gravity": 0,  "drag": 0,  "turbulence": 0,  "bounce": 0,  "collide": false,
 *       "spin": [min, max] (degrees per second),  "speed_over_life": curve (1),
 *       "orbit": {"radius": blocks, "speed": degrees per second},  "follow": false,
 *       "ribbon": {"length": 12, "width": 0.15},  "on_death": "effect id"
 *     }
 *   }],
 *   "distortions": [{"shape": "sphere|cylinder|ring|ring_wave", "radius": curve (required), "strength": curve
 *                    (0.1, a share of its own radius), "width": 0.5, "duration": 1, "noise": 0,
 *                    "follow": false, "loop": false, "offset": [0, 0, 0]}],
 *   "flash": {"color": colour curve, "size": curve (required), "glow": 2, "duration": 0.3, "follow": false,
 *             "loop": false},
 *   "shake": {"strength": 0..1, "radius": 16, "duration": 0.4},
 *   "fov": {"amount": degrees, "radius": 16, "duration": 0.3},
 *   "pulse": {"aberration": 0..1, "vignette": 0..1, "radius": 16, "duration": 0.4}
 * }
 * }</pre>
 * {@code "aim"} sends particles along the direction the effect was played with ({@code FxParams#withDirection}: a
 * muzzle's line of fire, the way a shot struck), outward when it was played without one.
 * A curve is a number, an array of numbers spread evenly over the life, an array of {@code [t, value]} keys, or
 * {@code {"keys": [...], "smooth": true}}. A colour curve is the same with colours ({@code "#RRGGBB"} or
 * {@code "#AARRGGBB"}) in place of numbers.
 */
public final class FxEffectParser {

    private static final float DEGREES = (float) (Math.PI / 180.0);
    private static final int MAX_RIBBON = 32;

    private final String source;
    private final String namespace;

    private FxEffectParser(String source, String namespace) {
        this.source = source;
        this.namespace = namespace;
    }

    /**
     * Reads an effect.
     *
     * @param source the file's resource path, for messages
     * @param id     the effect's id ({@code namespace:name}); its namespace completes short names in the file
     * @param reader the file's text
     * @throws FxFormatException if the file is not valid JSON or not a usable effect
     */
    public static FxEffect parse(String source, String id, Reader reader) {
        JsonElement root;
        try {
            root = JsonParser.parseReader(reader);
        } catch (JsonParseException exception) {
            throw new FxFormatException(source, "not valid JSON: " + exception.getMessage(), exception);
        }
        int colon = id.indexOf(':');
        return new FxEffectParser(source, colon < 0 ? "minecraft" : id.substring(0, colon)).effect(id, root);
    }

    private FxEffect effect(String id, JsonElement root) {
        JsonObject json = object(root, "the file");
        List<FxEffect.Emitter> emitters = new ArrayList<>();
        JsonArray emitterArray = optionalArray(json, "emitters", "the file");
        for (int index = 0; index < emitterArray.size(); index++) {
            emitters.add(emitter(emitterArray.get(index), "emitters[" + index + "]"));
        }
        List<FxEffect.Distortion> distortions = new ArrayList<>();
        JsonArray distortionArray = optionalArray(json, "distortions", "the file");
        for (int index = 0; index < distortionArray.size(); index++) {
            distortions.add(distortion(distortionArray.get(index), "distortions[" + index + "]"));
        }
        FxEffect.Flash flash = json.has("flash") ? flash(json.get("flash"), "flash") : null;
        FxEffect.Shake shake = null;
        if (json.has("shake")) {
            JsonObject object = object(json.get("shake"), "shake");
            shake = new FxEffect.Shake(fraction(object, "strength", "shake", 0.3f),
                    positive(object, "radius", "shake", 16.0f), positive(object, "duration", "shake", 0.4f));
        }
        FxEffect.Fov fov = null;
        if (json.has("fov")) {
            JsonObject object = object(json.get("fov"), "fov");
            fov = new FxEffect.Fov(number(object, "amount", "fov", 0.0f), positive(object, "radius", "fov", 16.0f),
                    positive(object, "duration", "fov", 0.3f));
        }
        FxEffect.Pulse pulse = null;
        if (json.has("pulse")) {
            JsonObject object = object(json.get("pulse"), "pulse");
            pulse = new FxEffect.Pulse(fraction(object, "aberration", "pulse", 0.0f),
                    fraction(object, "vignette", "pulse", 0.0f), positive(object, "radius", "pulse", 16.0f),
                    positive(object, "duration", "pulse", 0.4f));
        }
        return new FxEffect(id, emitters, distortions, flash, shake, fov, pulse);
    }

    private FxEffect.Emitter emitter(JsonElement element, String where) {
        JsonObject json = object(element, where);
        FxEffect.Origin origin = origin(json.get("shape"), where + ".shape");
        FxEffect.Mode mode = choice(json, "mode", where, FxEffect.Mode.class, FxEffect.Mode.BURST);
        FxRange count = range(json, "count", where, FxRange.fixed(1.0f), 0.0f);
        float rate = nonNegative(json, "rate", where, 0.0f);
        if (mode == FxEffect.Mode.STREAM && rate <= 0.0f) {
            throw new FxFormatException(source, where + ": a stream needs a rate above 0");
        }
        float duration = nonNegative(json, "duration", where, 0.0f);
        float delay = nonNegative(json, "delay", where, 0.0f);
        if (!json.has("particle")) {
            throw new FxFormatException(source, where + " lacks a \"particle\"");
        }
        return new FxEffect.Emitter(origin, mode, count, rate, duration, delay,
                particle(json.get("particle"), where + ".particle"));
    }

    private FxEffect.Origin origin(@Nullable JsonElement element, String where) {
        if (element == null || element.isJsonNull()) {
            return new FxEffect.Origin(FxEffect.Shape.POINT, 0.0f, false, 0.0f, new float[] {0, 1, 0});
        }
        if (element.isJsonPrimitive()) {
            return new FxEffect.Origin(name(element, where, FxEffect.Shape.class), 0.0f, false, 0.0f,
                    new float[] {0, 1, 0});
        }
        JsonObject json = object(element, where);
        FxEffect.Shape shape = choice(json, "type", where, FxEffect.Shape.class, FxEffect.Shape.POINT);
        return new FxEffect.Origin(shape, nonNegative(json, "radius", where, 0.0f),
                bool(json, "surface", where, false), nonNegative(json, "angle", where, 30.0f) * DEGREES,
                unit(json, "axis", where, new float[] {0, 1, 0}));
    }

    private FxEffect.Particle particle(JsonElement element, String where) {
        JsonObject json = object(element, where);
        FxEffect.Kind kind = choice(json, "type", where, FxEffect.Kind.class, FxEffect.Kind.SPRITE);
        if (!json.has("lifetime")) {
            throw new FxFormatException(source, where + " lacks a \"lifetime\"");
        }
        FxRange lifetime = range(json, "lifetime", where, FxRange.fixed(1.0f), 0.0f);
        if (lifetime.min() <= 0.0f) {
            throw new FxFormatException(source, where + ".lifetime must be above 0");
        }
        FxEffect.Material material = choice(json, "material", where, FxEffect.Material.class,
                kind == FxEffect.Kind.BUBBLE || kind == FxEffect.Kind.SHELL ? FxEffect.Material.IRIDESCENT
                        : FxEffect.Material.ADDITIVE);
        FxEffect.Look look = new FxEffect.Look(texture(json, where), material,
                curve(json, "size", where, FxCurve.constant(0.2f)), colors(json, "color", where),
                curve(json, "alpha", where, FxCurve.ONE), positive(json, "glow", where, 1.0f),
                nonNegative(json, "shimmer", where, 1.0f), positive(json, "thickness", where, 380.0f),
                choice(json, "pattern", where, FxEffect.Pattern.class, FxEffect.Pattern.PLAIN));
        FxEffect.Direction direction = FxEffect.Direction.OUTWARD;
        float[] vector = {0, 1, 0};
        JsonElement directionElement = json.get("direction");
        if (directionElement != null && directionElement.isJsonArray()) {
            direction = FxEffect.Direction.VECTOR;
            vector = unit(json, "direction", where, vector);
        } else if (directionElement != null) {
            direction = name(directionElement, where + ".direction", FxEffect.Direction.class);
            if (direction == FxEffect.Direction.VECTOR) {
                throw new FxFormatException(source, where + ".direction: give the vector itself, [x, y, z]");
            }
        }
        FxRange spin = range(json, "spin", where, FxRange.ZERO, -Float.MAX_VALUE);
        FxEffect.Motion motion = new FxEffect.Motion(range(json, "speed", where, FxRange.ZERO, 0.0f), direction,
                vector, nonNegative(json, "spread", where, 0.0f) * DEGREES, fraction(json, "inherit", where, 0.0f),
                number(json, "gravity", where, 0.0f), nonNegative(json, "drag", where, 0.0f),
                nonNegative(json, "turbulence", where, 0.0f), fraction(json, "bounce", where, 0.0f),
                bool(json, "collide", where, false), new FxRange(spin.min() * DEGREES, spin.max() * DEGREES));
        float orbitRadius = 0.0f;
        float orbitSpeed = 0.0f;
        if (json.has("orbit")) {
            JsonObject orbit = object(json.get("orbit"), where + ".orbit");
            orbitRadius = positive(orbit, "radius", where + ".orbit", 1.0f);
            orbitSpeed = number(orbit, "speed", where + ".orbit", 90.0f) * DEGREES;
        }
        int ribbonLength = 12;
        float ribbonWidth = 0.15f;
        if (json.has("ribbon")) {
            JsonObject ribbon = object(json.get("ribbon"), where + ".ribbon");
            float length = number(ribbon, "length", where + ".ribbon", 12.0f);
            if (length < 2 || length > MAX_RIBBON || length != Math.rint(length)) {
                throw new FxFormatException(source, where + ".ribbon.length must be a whole number 2.." + MAX_RIBBON);
            }
            ribbonLength = (int) length;
            ribbonWidth = positive(ribbon, "width", where + ".ribbon", 0.15f);
        }
        String onDeath = json.has("on_death") ? id(string(json, "on_death", where)) : null;
        return new FxEffect.Particle(kind, lifetime, look, motion, curve(json, "speed_over_life", where, FxCurve.ONE),
                orbitRadius, orbitSpeed, bool(json, "follow", where, false), ribbonLength, ribbonWidth, onDeath);
    }

    private FxEffect.Distortion distortion(JsonElement element, String where) {
        JsonObject json = object(element, where);
        if (!json.has("shape")) {
            throw new FxFormatException(source, where + " lacks a \"shape\"");
        }
        FxEffect.DistortionShape shape = choice(json, "shape", where, FxEffect.DistortionShape.class,
                FxEffect.DistortionShape.SPHERE);
        if (!json.has("radius")) {
            throw new FxFormatException(source, where + " lacks a \"radius\"");
        }
        float[] offset = vector(json, "offset", where, new float[3]);
        return new FxEffect.Distortion(shape, curve(json, "radius", where, FxCurve.ONE),
                curve(json, "strength", where, FxCurve.constant(0.1f)), positive(json, "width", where, 0.5f),
                positive(json, "duration", where, 1.0f), fraction(json, "noise", where, 0.0f),
                bool(json, "follow", where, false), bool(json, "loop", where, false), offset);
    }

    private FxEffect.Flash flash(JsonElement element, String where) {
        JsonObject json = object(element, where);
        if (!json.has("size")) {
            throw new FxFormatException(source, where + " lacks a \"size\"");
        }
        return new FxEffect.Flash(colors(json, "color", where), curve(json, "size", where, FxCurve.ONE),
                positive(json, "glow", where, 2.0f), positive(json, "duration", where, 0.3f),
                bool(json, "follow", where, false), bool(json, "loop", where, false));
    }

    // ---------------------------------------------------------------------------------------------------------
    // Values
    // ---------------------------------------------------------------------------------------------------------

    private String texture(JsonObject json, String where) {
        String texture = json.has("texture") ? string(json, "texture", where) : "soft";
        if (texture.contains(":")) {
            return texture;
        }
        return namespace + ":textures/fx/" + texture + ".png";
    }

    private String id(String value) {
        return value.contains(":") ? value : namespace + ":" + value;
    }

    /** A curve: a number, numbers spread evenly, {@code [t, v]} keys, or {@code {"keys": ..., "smooth": ...}}. */
    FxCurve curve(JsonObject json, String key, String where, FxCurve fallback) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        String place = where + "." + key;
        boolean smooth = false;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            smooth = bool(object, "smooth", place, false);
            if (!object.has("keys")) {
                throw new FxFormatException(source, place + " lacks \"keys\"");
            }
            element = object.get("keys");
        }
        if (element.isJsonPrimitive()) {
            return FxCurve.constant(finite(element, place));
        }
        JsonArray array = array(element, place);
        if (array.isEmpty()) {
            throw new FxFormatException(source, place + " has no keys");
        }
        float[] times = new float[array.size()];
        float[] values = new float[array.size()];
        for (int index = 0; index < array.size(); index++) {
            JsonElement entry = array.get(index);
            String at = place + "[" + index + "]";
            if (entry.isJsonArray()) {
                JsonArray pair = entry.getAsJsonArray();
                if (pair.size() != 2) {
                    throw new FxFormatException(source, at + " must be [time, value]");
                }
                times[index] = finite(pair.get(0), at + " time");
                values[index] = finite(pair.get(1), at + " value");
            } else {
                times[index] = array.size() == 1 ? 0.0f : index / (float) (array.size() - 1);
                values[index] = finite(entry, at);
            }
        }
        try {
            return new FxCurve(times, values, smooth);
        } catch (IllegalArgumentException exception) {
            throw new FxFormatException(source, place + ": " + exception.getMessage());
        }
    }

    /** A colour curve: like {@link #curve}, with colours ({@code "#RRGGBB"}, {@code "#AARRGGBB"}). */
    FxColorCurve colors(JsonObject json, String key, String where) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return FxColorCurve.WHITE;
        }
        String place = where + "." + key;
        boolean smooth = false;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            smooth = bool(object, "smooth", place, false);
            if (!object.has("keys")) {
                throw new FxFormatException(source, place + " lacks \"keys\"");
            }
            element = object.get("keys");
        }
        if (element.isJsonPrimitive()) {
            return FxColorCurve.constant(color(element, place));
        }
        JsonArray array = array(element, place);
        if (array.isEmpty()) {
            throw new FxFormatException(source, place + " has no keys");
        }
        int count = array.size();
        float[] times = new float[count];
        float[][] channels = new float[4][count];
        for (int index = 0; index < count; index++) {
            JsonElement entry = array.get(index);
            String at = place + "[" + index + "]";
            int argb;
            if (entry.isJsonArray()) {
                JsonArray pair = entry.getAsJsonArray();
                if (pair.size() != 2) {
                    throw new FxFormatException(source, at + " must be [time, colour]");
                }
                times[index] = finite(pair.get(0), at + " time");
                argb = color(pair.get(1), at + " colour");
            } else {
                times[index] = count == 1 ? 0.0f : index / (float) (count - 1);
                argb = color(entry, at);
            }
            channels[0][index] = ((argb >> 16) & 0xFF) / 255.0f;
            channels[1][index] = ((argb >> 8) & 0xFF) / 255.0f;
            channels[2][index] = (argb & 0xFF) / 255.0f;
            channels[3][index] = ((argb >>> 24) & 0xFF) / 255.0f;
        }
        try {
            return new FxColorCurve(new FxCurve(times, channels[0], smooth), new FxCurve(times, channels[1], smooth),
                    new FxCurve(times, channels[2], smooth), new FxCurve(times, channels[3], smooth));
        } catch (IllegalArgumentException exception) {
            throw new FxFormatException(source, place + ": " + exception.getMessage());
        }
    }

    /** A colour: {@code "#RRGGBB"} (opaque) or {@code "#AARRGGBB"}. */
    private int color(JsonElement element, String where) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new FxFormatException(source, where + " must be a colour like \"#88DDFF\"");
        }
        String text = element.getAsString().trim();
        if (!text.startsWith("#") || (text.length() != 7 && text.length() != 9)) {
            throw new FxFormatException(source, where + " must be a colour like \"#88DDFF\" or \"#CC88DDFF\"");
        }
        try {
            long value = Long.parseLong(text.substring(1), 16);
            return text.length() == 7 ? (int) (0xFF000000L | value) : (int) value;
        } catch (NumberFormatException exception) {
            throw new FxFormatException(source, where + " is not a colour: " + text);
        }
    }

    private FxRange range(JsonObject json, String key, String where, FxRange fallback, float minimum) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        String place = where + "." + key;
        float low;
        float high;
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.size() != 2) {
                throw new FxFormatException(source, place + " must be a number or [min, max]");
            }
            low = finite(array.get(0), place + "[0]");
            high = finite(array.get(1), place + "[1]");
        } else {
            low = finite(element, place);
            high = low;
        }
        if (high < low) {
            throw new FxFormatException(source, place + ": max is below min");
        }
        if (low < minimum) {
            throw new FxFormatException(source, place + " must not be below " + minimum);
        }
        return new FxRange(low, high);
    }

    private <E extends Enum<E>> E choice(JsonObject json, String key, String where, Class<E> type, E fallback) {
        JsonElement element = json.get(key);
        return element == null || element.isJsonNull() ? fallback : name(element, where + "." + key, type);
    }

    private <E extends Enum<E>> E name(JsonElement element, String where, Class<E> type) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new FxFormatException(source, where + " must be a name");
        }
        String text = element.getAsString().trim().toUpperCase(Locale.ROOT);
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(text)) {
                return constant;
            }
        }
        List<String> names = new ArrayList<>();
        for (E constant : type.getEnumConstants()) {
            names.add(constant.name().toLowerCase(Locale.ROOT));
        }
        throw new FxFormatException(source, where + ": \"" + element.getAsString() + "\" is not one of " + names);
    }

    private float[] vector(JsonObject json, String key, String where, float[] fallback) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback.clone();
        }
        JsonArray array = array(element, where + "." + key);
        if (array.size() != 3) {
            throw new FxFormatException(source, where + "." + key + " must be [x, y, z]");
        }
        return new float[] {finite(array.get(0), where + "." + key), finite(array.get(1), where + "." + key),
            finite(array.get(2), where + "." + key)};
    }

    private float[] unit(JsonObject json, String key, String where, float[] fallback) {
        float[] vector = vector(json, key, where, fallback);
        float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
        if (length < 1.0e-6f) {
            throw new FxFormatException(source, where + "." + key + " must not be [0, 0, 0]");
        }
        return new float[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    private float number(JsonObject json, String key, String where, float fallback) {
        JsonElement element = json.get(key);
        return element == null || element.isJsonNull() ? fallback : finite(element, where + "." + key);
    }

    private float nonNegative(JsonObject json, String key, String where, float fallback) {
        float value = number(json, key, where, fallback);
        if (value < 0.0f) {
            throw new FxFormatException(source, where + "." + key + " must not be negative");
        }
        return value;
    }

    private float positive(JsonObject json, String key, String where, float fallback) {
        float value = number(json, key, where, fallback);
        if (value <= 0.0f) {
            throw new FxFormatException(source, where + "." + key + " must be above 0");
        }
        return value;
    }

    private float fraction(JsonObject json, String key, String where, float fallback) {
        float value = number(json, key, where, fallback);
        if (value < 0.0f || value > 1.0f) {
            throw new FxFormatException(source, where + "." + key + " must be within 0..1");
        }
        return value;
    }

    private boolean bool(JsonObject json, String key, String where, boolean fallback) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new FxFormatException(source, where + "." + key + " must be true or false");
        }
        return element.getAsBoolean();
    }

    private String string(JsonObject json, String key, String where) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new FxFormatException(source, where + "." + key + " must be a string");
        }
        return element.getAsString();
    }

    private float finite(JsonElement element, String where) {
        if (!element.isJsonPrimitive() || !((JsonPrimitive) element).isNumber()) {
            throw new FxFormatException(source, where + " must be a number");
        }
        float value = element.getAsFloat();
        if (!Float.isFinite(value)) {
            throw new FxFormatException(source, where + " must be a finite number");
        }
        return value;
    }

    private JsonObject object(JsonElement element, String where) {
        if (element == null || !element.isJsonObject()) {
            throw new FxFormatException(source, where + " must be an object");
        }
        return element.getAsJsonObject();
    }

    private JsonArray array(JsonElement element, String where) {
        if (!element.isJsonArray()) {
            throw new FxFormatException(source, where + " must be an array");
        }
        return element.getAsJsonArray();
    }

    private JsonArray optionalArray(JsonObject json, String key, String where) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return new JsonArray();
        }
        return array(element, where + "." + key);
    }
}
