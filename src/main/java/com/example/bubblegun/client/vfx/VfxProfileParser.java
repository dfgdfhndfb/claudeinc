package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxCurve;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Reads projectile profiles (docs/ranger/VFX.md section 4). A profile may extend another ({@code "extends"}):
 * objects merge key by key, the profile's own values winning, and lists are replaced whole. Mistakes are reported
 * to a warning sink and replaced by safe values, never thrown: one broken file must not take the others down.
 */
public final class VfxProfileParser {

    /** The namespace of effect and sound ids written without one. */
    public static final String NAMESPACE = "bubblegun";
    /** How deep {@code extends} may chain. */
    public static final int MAX_EXTENDS = 4;

    private static final Set<String> PROFILE_KEYS = Set.of("extends", "archetype", "palette", "model", "shells",
            "trail", "phases", "stages");
    private static final Set<String> MODEL_KEYS = Set.of("scale", "wobble", "wobble_hertz", "spin");
    private static final Set<String> SHELL_KEYS = Set.of("radius", "material", "color", "alpha", "wobble", "hertz",
            "pulse", "spin");
    private static final Set<String> TRAIL_KEYS = Set.of("length", "layers", "emitters");
    private static final Set<String> LAYER_KEYS = Set.of("kind", "width", "color", "alpha", "fade", "material",
            "count", "radius", "twist", "every", "min_quality");
    private static final Set<String> CUE_KEYS = Set.of("at", "fx", "sound", "volume", "pitch", "scale", "strength",
            "tint", "follow", "repeat", "scale_by", "min_quality");
    private static final Set<String> IMPACT_KEYS = Set.of("entity", "boss", "block", "liquid");
    /** The longest trail, seconds of flight (it is a history the renderer keeps per projectile). */
    private static final float MAX_TRAIL_SECONDS = 3.0f;

    private VfxProfileParser() {
    }

    /**
     * Reads a profile.
     *
     * @param id       the profile's id (its path under {@code vfx/projectile}, without {@code .json})
     * @param json     its file
     * @param bases    finds another profile's file by id, or null if there is none
     * @param warnings where mistakes are reported
     */
    public static VfxProfile parse(String id, JsonObject json, Function<String, JsonObject> bases,
                                   Consumer<String> warnings) {
        Consumer<String> report = message -> warnings.accept(id + ": " + message);
        JsonObject resolved = resolve(json, bases, report, new LinkedHashSet<>(List.of(id)));
        unknown(resolved, PROFILE_KEYS, "profile", report);
        Map<String, Integer> palette = palette(resolved, report);
        String archetype = string(resolved, "archetype", "bubble");
        return new VfxProfile(id, archetype, palette, model(object(resolved, "model", report), report),
                shells(array(resolved, "shells", report), palette, report),
                trail(object(resolved, "trail", report), palette, report),
                phases(object(resolved, "phases", report), palette, report),
                stages(object(resolved, "stages", report), palette, report));
    }

    /** Deep-merges {@code overlay} onto {@code base}: objects key by key, anything else replaced. */
    public static JsonObject merge(JsonObject base, JsonObject overlay) {
        JsonObject merged = base.deepCopy();
        for (Map.Entry<String, JsonElement> entry : overlay.entrySet()) {
            JsonElement mine = entry.getValue();
            JsonElement theirs = merged.get(entry.getKey());
            if (mine.isJsonObject() && theirs != null && theirs.isJsonObject()) {
                merged.add(entry.getKey(), merge(theirs.getAsJsonObject(), mine.getAsJsonObject()));
            } else {
                merged.add(entry.getKey(), mine.deepCopy());
            }
        }
        return merged;
    }

    private static JsonObject resolve(JsonObject json, Function<String, JsonObject> bases, Consumer<String> report,
                                      Set<String> seen) {
        if (!json.has("extends")) {
            return json;
        }
        JsonObject own = json.deepCopy();
        JsonElement named = own.remove("extends");
        if (named == null || !named.isJsonPrimitive() || !named.getAsJsonPrimitive().isString()) {
            report.accept("'extends' must name a profile");
            return own;
        }
        String base = named.getAsString();
        if (seen.size() > MAX_EXTENDS || seen.contains(base)) {
            report.accept("'extends' chain too long or circular at " + String.join(" > ", seen) + " > " + base);
            return own;
        }
        JsonObject parent = bases.apply(base);
        if (parent == null) {
            report.accept("extends unknown profile " + base);
            return own;
        }
        Set<String> deeper = new LinkedHashSet<>(seen);
        deeper.add(base);
        return merge(resolve(parent, bases, report, deeper), own);
    }

    private static Map<String, Integer> palette(JsonObject json, Consumer<String> report) {
        Map<String, Integer> palette = new LinkedHashMap<>();
        JsonObject colours = object(json, "palette", report);
        for (Map.Entry<String, JsonElement> entry : colours.entrySet()) {
            Integer colour = colour(entry.getValue());
            if (colour == null) {
                report.accept("palette colour " + entry.getKey() + " is not #RRGGBB or #AARRGGBB");
            } else {
                palette.put(entry.getKey(), colour);
            }
        }
        return palette;
    }

    private static VfxProfile.ModelMotion model(JsonObject json, Consumer<String> report) {
        unknown(json, MODEL_KEYS, "model", report);
        return new VfxProfile.ModelMotion(number(json, "scale", 1.0f, 0.05f, 8.0f, report),
                number(json, "wobble", 0.0f, 0.0f, 0.6f, report),
                number(json, "wobble_hertz", 0.0f, 0.0f, 30.0f, report),
                number(json, "spin", 0.0f, -7200.0f, 7200.0f, report));
    }

    private static List<VfxProfile.Shell> shells(JsonArray array, Map<String, Integer> palette,
                                                 Consumer<String> report) {
        List<VfxProfile.Shell> shells = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                report.accept("a shell must be an object");
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            unknown(json, SHELL_KEYS, "shell", report);
            shells.add(new VfxProfile.Shell(number(json, "radius", 0.2f, 0.01f, 8.0f, report),
                    material(json, FxEffect.Material.IRIDESCENT, report), tint(json, "color", palette, report),
                    number(json, "alpha", 1.0f, 0.0f, 1.0f, report), number(json, "wobble", 0.0f, 0.0f, 0.6f, report),
                    number(json, "hertz", 0.0f, 0.0f, 30.0f, report), number(json, "pulse", 0.0f, 0.0f, 1.0f, report),
                    number(json, "spin", 0.0f, -7200.0f, 7200.0f, report)));
        }
        return shells;
    }

    private static VfxProfile.Trail trail(JsonObject json, Map<String, Integer> palette, Consumer<String> report) {
        if (json.size() == 0) {
            return VfxProfile.Trail.NONE;
        }
        unknown(json, TRAIL_KEYS, "trail", report);
        List<VfxProfile.TrailLayer> layers = new ArrayList<>();
        for (JsonElement element : array(json, "layers", report)) {
            if (!element.isJsonObject()) {
                report.accept("a trail layer must be an object");
                continue;
            }
            VfxProfile.TrailLayer layer = layer(element.getAsJsonObject(), palette, report);
            if (layer != null) {
                layers.add(layer);
            }
        }
        return new VfxProfile.Trail(number(json, "length", 0.4f, 0.0f, MAX_TRAIL_SECONDS, report), layers,
                cues(array(json, "emitters", report), palette, report, "trail emitter"));
    }

    @Nullable
    private static VfxProfile.TrailLayer layer(JsonObject json, Map<String, Integer> palette,
                                               Consumer<String> report) {
        unknown(json, LAYER_KEYS, "trail layer", report);
        VfxProfile.LayerKind kind = enumOf(VfxProfile.LayerKind.class, string(json, "kind", ""), null);
        if (kind == null) {
            report.accept("trail layer kind must be core, sheath, bands or afterimage");
            return null;
        }
        float defaultWidth = kind == VfxProfile.LayerKind.SHEATH ? 0.15f : 0.05f;
        FxEffect.Material fallback = kind == VfxProfile.LayerKind.SHEATH ? FxEffect.Material.TRANSLUCENT
                : FxEffect.Material.EMISSIVE;
        return new VfxProfile.TrailLayer(kind, curve(json.get("width"), defaultWidth, report),
                tint(json, "color", palette, report), number(json, "alpha", 1.0f, 0.0f, 1.0f, report),
                number(json, "fade", 0.25f, 0.02f, MAX_TRAIL_SECONDS, report), material(json, fallback, report),
                (int) number(json, "count", 2.0f, 1.0f, 8.0f, report),
                number(json, "radius", 0.08f, 0.0f, 2.0f, report),
                number(json, "twist", 360.0f, -7200.0f, 7200.0f, report),
                number(json, "every", 0.05f, 0.02f, 1.0f, report), quality(json, report));
    }

    private static Map<VfxPhase, List<VfxCue>> phases(JsonObject json, Map<String, Integer> palette,
                                                      Consumer<String> report) {
        Map<VfxPhase, List<VfxCue>> phases = new EnumMap<>(VfxPhase.class);
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().equals("impact")) {
                if (!entry.getValue().isJsonObject()) {
                    report.accept("impact must be an object of entity, boss, block and liquid");
                    continue;
                }
                JsonObject impact = entry.getValue().getAsJsonObject();
                unknown(impact, IMPACT_KEYS, "impact", report);
                for (String target : IMPACT_KEYS) {
                    if (impact.has(target)) {
                        phases.put(VfxPhase.byKey("impact." + target),
                                cues(asArray(impact.get(target), report), palette, report, "impact." + target));
                    }
                }
                continue;
            }
            VfxPhase phase = VfxPhase.byKey(entry.getKey());
            if (phase == null || phase.key().startsWith("impact.")) {
                report.accept("unknown phase " + entry.getKey());
                continue;
            }
            phases.put(phase, cues(asArray(entry.getValue(), report), palette, report, phase.key()));
        }
        return phases;
    }

    private static Map<String, List<VfxCue>> stages(JsonObject json, Map<String, Integer> palette,
                                                    Consumer<String> report) {
        Map<String, List<VfxCue>> stages = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            stages.put(entry.getKey(), cues(asArray(entry.getValue(), report), palette, report,
                    "stage " + entry.getKey()));
        }
        return stages;
    }

    private static List<VfxCue> cues(JsonArray array, Map<String, Integer> palette, Consumer<String> report,
                                     String where) {
        List<VfxCue> cues = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                report.accept(where + ": a cue must be an object");
                continue;
            }
            JsonObject json = element.getAsJsonObject();
            unknown(json, CUE_KEYS, where + " cue", report);
            String fx = id(json, "fx", report);
            String sound = id(json, "sound", report);
            if (fx == null && sound == null) {
                report.accept(where + ": a cue plays nothing (no fx and no sound)");
                continue;
            }
            JsonObject repeat = object(json, "repeat", report);
            VfxCue.Follow follow = enumOf(VfxCue.Follow.class, string(json, "follow", "none"), null);
            if (follow == null) {
                report.accept(where + ": follow must be none, projectile, muzzle or target");
                follow = VfxCue.Follow.NONE;
            }
            VfxCue.ScaleBy scaleBy = enumOf(VfxCue.ScaleBy.class, string(json, "scale_by", "none"), null);
            if (scaleBy == null) {
                report.accept(where + ": scale_by must be none, charge, power or target_size");
                scaleBy = VfxCue.ScaleBy.NONE;
            }
            cues.add(new VfxCue(number(json, "at", 0.0f, 0.0f, VfxTimeline.MAX_PHASE_SECONDS, report), fx, sound,
                    number(json, "volume", 1.0f, 0.0f, 4.0f, report), number(json, "pitch", 1.0f, 0.5f, 2.0f, report),
                    number(json, "scale", 1.0f, 0.0f, 16.0f, report),
                    number(json, "strength", 1.0f, 0.0f, 4.0f, report), tint(json, "tint", palette, report), follow,
                    number(repeat, "every", VfxTimeline.MIN_REPEAT, VfxTimeline.MIN_REPEAT,
                            VfxTimeline.MAX_PHASE_SECONDS, report),
                    (int) number(repeat, "times", 1.0f, 1.0f, VfxTimeline.MAX_REPEATS, report), scaleBy,
                    quality(json, report)));
        }
        return cues;
    }

    private static VfxTint tint(JsonObject json, String key, Map<String, Integer> palette, Consumer<String> report) {
        JsonElement element = json.get(key);
        if (element == null) {
            return VfxTint.WHITE;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            report.accept(key + " must be a palette key or #RRGGBB");
            return VfxTint.WHITE;
        }
        String text = element.getAsString();
        if (text.startsWith("#")) {
            Integer colour = colour(element);
            if (colour == null) {
                report.accept(key + " " + text + " is not #RRGGBB or #AARRGGBB");
                return VfxTint.WHITE;
            }
            return new VfxTint(null, colour);
        }
        if (!palette.containsKey(text) && !VfxTint.RAINBOW.equals(text)) {
            report.accept(key + " names " + text + ", which is not in the palette");
        }
        return new VfxTint(text, 0xFFFFFFFF);
    }

    @Nullable
    private static Integer colour(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        String text = element.getAsString();
        if (!text.startsWith("#") || (text.length() != 7 && text.length() != 9)) {
            return null;
        }
        try {
            long value = Long.parseLong(text.substring(1), 16);
            return text.length() == 7 ? (int) (0xFF000000L | value) : (int) value;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static FxCurve curve(@Nullable JsonElement element, float fallback, Consumer<String> report) {
        if (element == null) {
            return FxCurve.constant(fallback);
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            float value = element.getAsFloat();
            return FxCurve.constant(Float.isFinite(value) && value >= 0.0f ? value : fallback);
        }
        if (!element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            report.accept("a width is a number or [[t, value], ...]");
            return FxCurve.constant(fallback);
        }
        JsonArray points = element.getAsJsonArray();
        float[] times = new float[points.size()];
        float[] values = new float[points.size()];
        float last = -1.0f;
        for (int index = 0; index < points.size(); index++) {
            JsonElement point = points.get(index);
            if (!point.isJsonArray() || point.getAsJsonArray().size() != 2 || !isNumber(point.getAsJsonArray().get(0))
                    || !isNumber(point.getAsJsonArray().get(1))) {
                report.accept("a width point is [t, value]");
                return FxCurve.constant(fallback);
            }
            float time = point.getAsJsonArray().get(0).getAsFloat();
            float value = point.getAsJsonArray().get(1).getAsFloat();
            if (!Float.isFinite(time) || !Float.isFinite(value) || time < last || time < 0.0f || time > 1.0f
                    || value < 0.0f) {
                report.accept("width points need rising t in 0..1 and values of 0 or more");
                return FxCurve.constant(fallback);
            }
            times[index] = time;
            values[index] = value;
            last = time;
        }
        return new FxCurve(times, values, false);
    }

    private static FxEffect.Material material(JsonObject json, FxEffect.Material fallback, Consumer<String> report) {
        String name = string(json, "material", "");
        if (name.isEmpty()) {
            return fallback;
        }
        FxEffect.Material material = enumOf(FxEffect.Material.class, name, null);
        if (material == null) {
            report.accept("unknown material " + name);
            return fallback;
        }
        return material;
    }

    private static FxQuality quality(JsonObject json, Consumer<String> report) {
        String name = string(json, "min_quality", "low");
        FxQuality quality = enumOf(FxQuality.class, name, null);
        if (quality == null) {
            report.accept("min_quality must be low, medium, high or ultra");
            return FxQuality.LOW;
        }
        return quality;
    }

    @Nullable
    private static String id(JsonObject json, String key, Consumer<String> report) {
        JsonElement element = json.get(key);
        if (element == null) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString() || element.getAsString().isBlank()) {
            report.accept(key + " must name an id");
            return null;
        }
        String text = element.getAsString().toLowerCase(Locale.ROOT);
        return text.contains(":") ? text : NAMESPACE + ":" + text;
    }

    private static float number(JsonObject json, String key, float fallback, float min, float max,
                                Consumer<String> report) {
        JsonElement element = json.get(key);
        if (element == null) {
            return fallback;
        }
        if (!isNumber(element) || !Float.isFinite(element.getAsFloat())) {
            report.accept(key + " must be a number");
            return fallback;
        }
        float value = element.getAsFloat();
        if (value < min || value > max) {
            report.accept(key + " " + value + " is outside " + min + ".." + max);
            return Math.max(min, Math.min(max, value));
        }
        return value;
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : fallback;
    }

    private static JsonObject object(JsonObject json, String key, Consumer<String> report) {
        JsonElement element = json.get(key);
        if (element == null) {
            return new JsonObject();
        }
        if (!element.isJsonObject()) {
            report.accept(key + " must be an object");
            return new JsonObject();
        }
        return element.getAsJsonObject();
    }

    private static JsonArray array(JsonObject json, String key, Consumer<String> report) {
        JsonElement element = json.get(key);
        return element == null ? new JsonArray() : asArray(element, report);
    }

    private static JsonArray asArray(JsonElement element, Consumer<String> report) {
        if (!element.isJsonArray()) {
            report.accept("expected a list");
            return new JsonArray();
        }
        return element.getAsJsonArray();
    }

    private static boolean isNumber(JsonElement element) {
        return element.isJsonPrimitive() && ((JsonPrimitive) element).isNumber();
    }

    private static void unknown(JsonObject json, Set<String> known, String where, Consumer<String> report) {
        for (String key : json.keySet()) {
            if (!known.contains(key)) {
                report.accept("unknown key '" + key + "' in " + where);
            }
        }
    }

    @Nullable
    private static <E extends Enum<E>> E enumOf(Class<E> type, String name, @Nullable E fallback) {
        try {
            return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
