package com.example.bubblegun.client.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reads Blockbench's animation files ({@code .animation.json}) into {@link GeoAnimation}s, converting every value
 * into the game's model space the same way {@link GeoModelParser} converts models: rotations to radians with their
 * signs kept, positions with y turned over, scales as they are.
 *
 * <p>Molang is not supported: a value written as an expression is reported to the warnings callback with the file,
 * the animation, the bone and the channel, and that channel is left out (the rest of the animation still plays).
 * Values the code should drive go through {@link AnimationParameters} instead. A file that is not an animation
 * file at all is a {@link GeoFormatException}.
 */
public final class GeoAnimationParser {

    private static final float DEGREES = (float) (Math.PI / 180.0);

    private GeoAnimationParser() {
    }

    /**
     * Reads every animation of a file.
     *
     * @param source   the file's resource path, for messages
     * @param reader   the file's text
     * @param warnings receives problems that leave out a channel or a setting
     * @return the animations by name, in the file's order
     * @throws GeoFormatException if the file is not valid JSON or not an animation file
     */
    public static Map<String, GeoAnimation> parse(String source, Reader reader, Consumer<String> warnings) {
        JsonElement root;
        try {
            root = JsonParser.parseReader(reader);
        } catch (JsonParseException exception) {
            throw new GeoFormatException(source, "not valid JSON: " + exception.getMessage(), exception);
        }
        return parse(source, root, warnings);
    }

    /**
     * Reads every animation of parsed JSON.
     *
     * @see #parse(String, Reader, Consumer)
     */
    public static Map<String, GeoAnimation> parse(String source, JsonElement root, Consumer<String> warnings) {
        if (root == null || !root.isJsonObject()) {
            throw new GeoFormatException(source, "the file must be an object");
        }
        JsonElement animations = root.getAsJsonObject().get("animations");
        if (animations == null || !animations.isJsonObject()) {
            throw new GeoFormatException(source, "the file lacks an \"animations\" object");
        }
        Map<String, GeoAnimation> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : animations.getAsJsonObject().entrySet()) {
            String name = entry.getKey();
            if (!entry.getValue().isJsonObject()) {
                throw new GeoFormatException(source, "animation \"" + name + "\" must be an object");
            }
            result.put(name, readAnimation(source, name, entry.getValue().getAsJsonObject(), warnings));
        }
        return result;
    }

    private static GeoAnimation readAnimation(String source, String name, JsonObject json, Consumer<String> warnings) {
        String where = "animation \"" + name + "\"";
        LoopMode loop = readLoop(source, where, json.get("loop"));
        List<BoneAnimation> bones = new ArrayList<>();
        JsonElement boneElement = json.get("bones");
        if (boneElement != null && !boneElement.isJsonNull()) {
            if (!boneElement.isJsonObject()) {
                throw new GeoFormatException(source, where + ".bones must be an object");
            }
            for (Map.Entry<String, JsonElement> bone : boneElement.getAsJsonObject().entrySet()) {
                String boneWhere = where + " bone \"" + bone.getKey() + "\"";
                if (!bone.getValue().isJsonObject()) {
                    throw new GeoFormatException(source, boneWhere + " must be an object");
                }
                JsonObject channels = bone.getValue().getAsJsonObject();
                KeyframeTrack rotation = readChannel(source, boneWhere, channels, GeoChannel.ROTATION, warnings);
                KeyframeTrack position = readChannel(source, boneWhere, channels, GeoChannel.POSITION, warnings);
                KeyframeTrack scale = readChannel(source, boneWhere, channels, GeoChannel.SCALE, warnings);
                if (rotation != null || position != null || scale != null) {
                    bones.add(new BoneAnimation(bone.getKey(), rotation, position, scale));
                }
            }
        }
        float last = 0.0f;
        for (BoneAnimation bone : bones) {
            last = Math.max(last, bone.lastTime());
        }
        float length = last;
        JsonElement lengthElement = json.get("animation_length");
        if (lengthElement != null && !lengthElement.isJsonNull()) {
            Float value = constant(lengthElement);
            if (value == null) {
                warnings.accept(source + ": " + where + ".animation_length is not a number (Molang is not"
                        + " supported), using the last keyframe's time");
            } else if (value < 0.0f) {
                throw new GeoFormatException(source, where + ".animation_length must not be negative");
            } else {
                length = value;
            }
        }
        float weight = 1.0f;
        JsonElement weightElement = json.get("blend_weight");
        if (weightElement != null && !weightElement.isJsonNull()) {
            Float value = constant(weightElement);
            if (value == null || value < 0.0f) {
                warnings.accept(source + ": " + where + ".blend_weight is not a number (Molang is not supported),"
                        + " using 1; drive the weight from code with AnimationParameters");
            } else {
                weight = value;
            }
        }
        for (String molang : new String[] {"anim_time_update", "start_delay", "loop_delay"}) {
            if (json.has(molang)) {
                warnings.accept(source + ": " + where + "." + molang + " is not supported and is ignored");
            }
        }
        return new GeoAnimation(name, length, loop, weight, bones);
    }

    private static LoopMode readLoop(String source, String where, JsonElement loop) {
        if (loop == null || loop.isJsonNull()) {
            return LoopMode.ONCE;
        }
        if (loop.isJsonPrimitive() && loop.getAsJsonPrimitive().isBoolean()) {
            return loop.getAsBoolean() ? LoopMode.LOOP : LoopMode.ONCE;
        }
        if (loop.isJsonPrimitive() && "hold_on_last_frame".equals(loop.getAsString())) {
            return LoopMode.HOLD_ON_LAST_FRAME;
        }
        throw new GeoFormatException(source, where + ".loop must be true, false or \"hold_on_last_frame\"");
    }

    /** One channel's keyframes, or null if the bone has none or the channel uses Molang. */
    private static KeyframeTrack readChannel(String source, String boneWhere, JsonObject channels, GeoChannel channel,
                                             Consumer<String> warnings) {
        String key = channel.name().toLowerCase(Locale.ROOT);
        JsonElement element = channels.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        String where = boneWhere + " channel " + key;
        try {
            List<Keyframe> keyframes = new ArrayList<>();
            if (element.isJsonObject() && !isPrePost(element.getAsJsonObject())) {
                for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                    float time;
                    try {
                        time = Float.parseFloat(entry.getKey());
                    } catch (NumberFormatException exception) {
                        throw new GeoFormatException(source, where + " has a keyframe at \"" + entry.getKey()
                                + "\", which is not a time");
                    }
                    if (!Float.isFinite(time) || time < 0.0f) {
                        throw new GeoFormatException(source, where + " has a keyframe at a negative time");
                    }
                    keyframes.add(readKeyframe(source, where + " at " + entry.getKey(), time, entry.getValue(),
                            channel));
                }
                if (keyframes.isEmpty()) {
                    return null;
                }
            } else {
                keyframes.add(readKeyframe(source, where, 0.0f, element, channel));
            }
            return new KeyframeTrack(keyframes);
        } catch (MolangException exception) {
            warnings.accept(source + ": " + where + " uses Molang (\"" + exception.expression
                    + "\"), which is not supported: the channel is left out; drive it from code with"
                    + " AnimationParameters");
            return null;
        }
    }

    private static boolean isPrePost(JsonObject object) {
        return object.has("pre") || object.has("post") || object.has("vector");
    }

    private static Keyframe readKeyframe(String source, String where, float time, JsonElement value,
                                         GeoChannel channel) {
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            Interpolation interpolation = Interpolation.LINEAR;
            if (object.has("lerp_mode")) {
                try {
                    interpolation = Interpolation.byName(object.get("lerp_mode").getAsString());
                } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException exception) {
                    throw new GeoFormatException(source, where + ": " + exception.getMessage());
                }
            }
            JsonElement preElement = object.has("pre") ? object.get("pre") : object.get("vector");
            JsonElement postElement = object.has("post") ? object.get("post") : object.get("vector");
            if (preElement == null && postElement == null) {
                throw new GeoFormatException(source, where + " has no value");
            }
            float[] post = convert(vector(source, where, postElement != null ? postElement : preElement), channel);
            float[] pre = preElement != null ? convert(vector(source, where, preElement), channel) : post;
            return new Keyframe(time, pre, post, interpolation);
        }
        float[] converted = convert(vector(source, where, value), channel);
        return new Keyframe(time, converted, converted, Interpolation.LINEAR);
    }

    /**
     * Three numbers from a value: an array of three, a single number for all three, or a {@code vector} object.
     */
    private static float[] vector(String source, String where, JsonElement value) {
        if (value.isJsonObject() && value.getAsJsonObject().has("vector")) {
            return vector(source, where, value.getAsJsonObject().get("vector"));
        }
        if (value.isJsonArray()) {
            JsonArray array = value.getAsJsonArray();
            if (array.size() == 1) {
                float single = number(source, where, array.get(0));
                return new float[] {single, single, single};
            }
            if (array.size() != 3) {
                throw new GeoFormatException(source, where + " must have three values");
            }
            return new float[] {number(source, where, array.get(0)), number(source, where, array.get(1)),
                number(source, where, array.get(2))};
        }
        float single = number(source, where, value);
        return new float[] {single, single, single};
    }

    /** A number, written as one or as a numeric string; any other string is Molang. */
    private static float number(String source, String where, JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) {
            throw new GeoFormatException(source, where + " must be a number");
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            float number = primitive.getAsFloat();
            if (!Float.isFinite(number)) {
                throw new GeoFormatException(source, where + " must be a finite number");
            }
            return number;
        }
        if (primitive.isString()) {
            Float parsed = constant(primitive);
            if (parsed == null) {
                throw new MolangException(primitive.getAsString());
            }
            return parsed;
        }
        throw new GeoFormatException(source, where + " must be a number");
    }

    /** A value that is a plain number (or a string holding one), or null. */
    private static Float constant(JsonElement value) {
        if (!value.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            return primitive.getAsFloat();
        }
        if (primitive.isString()) {
            try {
                float parsed = Float.parseFloat(primitive.getAsString().trim());
                return Float.isFinite(parsed) ? parsed : null;
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return null;
    }

    /** A file's value in the game's model space. */
    private static float[] convert(float[] value, GeoChannel channel) {
        return switch (channel) {
            case ROTATION -> new float[] {value[0] * DEGREES, value[1] * DEGREES, value[2] * DEGREES};
            case POSITION -> new float[] {value[0], -value[1], value[2]};
            case SCALE -> value.clone();
        };
    }

    /** A Molang expression where a number was expected: the channel is reported and left out. */
    private static final class MolangException extends RuntimeException {

        private final String expression;

        MolangException(String expression) {
            super(expression, null, false, false);
            this.expression = expression;
        }
    }
}
