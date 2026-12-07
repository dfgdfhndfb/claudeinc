package com.example.bubblegun.client.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * A model's surface config, {@code geo/<name>.layers.json}: which layer bones are drawn in, which bones are shaded
 * as spheres, and how far away small bones stop being drawn.
 *
 * <pre>{@code
 * {
 *   "bones": {"bubble": "iridescent", "channel_*": "channel", "plate_*": "pearl"},
 *   "radial_normals": ["bubble", "bubble_*"],
 *   "lod": {"filigree_*": 16, "inclusion_*": 24},
 *   "spheres": {"bubble": {"tint": "#66FFB43C", "film": 420}}
 * }
 * }</pre>
 *
 * <ul>
 *   <li>{@code bones}: a layer per bone ({@link GeoLayer#byName}). A key is a bone's name, a prefix ending in
 *       {@code *}, a suffix starting with {@code *}, or {@code *} for every bone. An exact name wins over patterns,
 *       a longer pattern over a shorter one. Bones no rule names keep their name's suffix layer, or their
 *       parent's.</li>
 *   <li>{@code radial_normals}: bones lit as if their cubes were a sphere round the bone's pivot, so a bubble
 *       built of boxes shades and shimmers smoothly (put the pivot at the sphere's centre).</li>
 *   <li>{@code lod}: the furthest distance, blocks, a bone (and everything under it) is drawn from.</li>
 *   <li>{@code spheres}: bones drawn as perfect bubbles instead of their cubes ({@link GeoSphere}): the liquid's
 *       {@code tint} ({@code "#AARRGGBB"}, default faintly blue) and the {@code film}'s thickness in nanometres
 *       (default 400). The cubes give the size.</li>
 * </ul>
 * Every section is optional. A broken entry is reported and skipped; the rest still apply.
 */
public final class GeoLayerConfig {

    /** No rules: layers come from bone names only, no sphere shading, every bone drawn at any distance. */
    public static final GeoLayerConfig NONE = new GeoLayerConfig(List.of(), List.of(), List.of(), List.of());

    /** How a sphere bone looks, before its size is known. */
    public record SphereStyle(int tint, float film) {
    }

    private static final SphereStyle DEFAULT_SPHERE = new SphereStyle(0x3388CCFF, 400.0f);

    /** One rule: a pattern and what it gives. */
    private record Rule<T>(String pattern, T value) {

        boolean matches(String name) {
            if (pattern.equals("*")) {
                return true;
            }
            if (pattern.endsWith("*")) {
                return name.startsWith(pattern.substring(0, pattern.length() - 1));
            }
            if (pattern.startsWith("*")) {
                return name.endsWith(pattern.substring(1));
            }
            return name.equals(pattern);
        }

        boolean exact() {
            return !pattern.contains("*");
        }

        /** How specific the pattern is: exact names first, then by length of the fixed part. */
        int specificity() {
            return exact() ? Integer.MAX_VALUE : pattern.length() - 1;
        }
    }

    private final List<Rule<GeoLayer>> layers;
    private final List<Rule<Boolean>> radial;
    private final List<Rule<Float>> lod;
    private final List<Rule<SphereStyle>> spheres;

    private GeoLayerConfig(List<Rule<GeoLayer>> layers, List<Rule<Boolean>> radial, List<Rule<Float>> lod,
                           List<Rule<SphereStyle>> spheres) {
        this.layers = List.copyOf(layers);
        this.radial = List.copyOf(radial);
        this.lod = List.copyOf(lod);
        this.spheres = List.copyOf(spheres);
    }

    /** A config of layer rules only (keys are names or patterns as in the file). */
    public static GeoLayerConfig ofLayers(Map<String, GeoLayer> rules) {
        List<Rule<GeoLayer>> list = new ArrayList<>();
        for (Map.Entry<String, GeoLayer> rule : rules.entrySet()) {
            list.add(new Rule<>(rule.getKey(), rule.getValue()));
        }
        return new GeoLayerConfig(list, List.of(), List.of(), List.of());
    }

    /**
     * Reads a config.
     *
     * @param source   the file, for messages
     * @param root     its JSON
     * @param warnings told about every entry that could not be used
     * @return the config; {@link #NONE} if the file is not a JSON object
     */
    public static GeoLayerConfig parse(String source, JsonElement root, Consumer<String> warnings) {
        if (root == null || !root.isJsonObject()) {
            warnings.accept(source + ": a layer config must be a JSON object; it is ignored");
            return NONE;
        }
        JsonObject json = root.getAsJsonObject();
        List<Rule<GeoLayer>> layers = new ArrayList<>();
        JsonObject bones = section(json, "bones", source, warnings);
        if (bones != null) {
            for (Map.Entry<String, JsonElement> entry : bones.entrySet()) {
                String name = text(entry.getValue());
                if (name == null) {
                    warnings.accept(source + ": bones." + entry.getKey() + " must be a layer name");
                    continue;
                }
                try {
                    layers.add(new Rule<>(checked(entry.getKey()), GeoLayer.byName(name)));
                } catch (IllegalArgumentException exception) {
                    warnings.accept(source + ": bones." + entry.getKey() + ": " + exception.getMessage());
                }
            }
        }
        List<Rule<Boolean>> radial = new ArrayList<>();
        JsonElement radialElement = json.get("radial_normals");
        if (radialElement != null) {
            if (radialElement.isJsonArray()) {
                JsonArray array = radialElement.getAsJsonArray();
                for (int index = 0; index < array.size(); index++) {
                    String pattern = text(array.get(index));
                    if (pattern == null) {
                        warnings.accept(source + ": radial_normals[" + index + "] must be a bone name or pattern");
                    } else {
                        try {
                            radial.add(new Rule<>(checked(pattern), Boolean.TRUE));
                        } catch (IllegalArgumentException exception) {
                            warnings.accept(source + ": radial_normals[" + index + "]: " + exception.getMessage());
                        }
                    }
                }
            } else {
                warnings.accept(source + ": radial_normals must be an array of bone names; it is ignored");
            }
        }
        List<Rule<Float>> lod = new ArrayList<>();
        JsonObject lodSection = section(json, "lod", source, warnings);
        if (lodSection != null) {
            for (Map.Entry<String, JsonElement> entry : lodSection.entrySet()) {
                JsonElement value = entry.getValue();
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                        || !(value.getAsFloat() > 0.0f) || !Float.isFinite(value.getAsFloat())) {
                    warnings.accept(source + ": lod." + entry.getKey() + " must be a distance above 0, blocks");
                    continue;
                }
                try {
                    lod.add(new Rule<>(checked(entry.getKey()), value.getAsFloat()));
                } catch (IllegalArgumentException exception) {
                    warnings.accept(source + ": lod." + entry.getKey() + ": " + exception.getMessage());
                }
            }
        }
        List<Rule<SphereStyle>> spheres = new ArrayList<>();
        JsonObject sphereSection = section(json, "spheres", source, warnings);
        if (sphereSection != null) {
            for (Map.Entry<String, JsonElement> entry : sphereSection.entrySet()) {
                String where = source + ": spheres." + entry.getKey();
                try {
                    spheres.add(new Rule<>(checked(entry.getKey()), sphereStyle(entry.getValue(), where)));
                } catch (IllegalArgumentException exception) {
                    warnings.accept(where + ": " + exception.getMessage());
                }
            }
        }
        return new GeoLayerConfig(layers, radial, lod, spheres);
    }

    private static SphereStyle sphereStyle(JsonElement element, String where) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("must be an object like {\"tint\": \"#66FFB43C\", \"film\": 420}");
        }
        JsonObject json = element.getAsJsonObject();
        int tint = DEFAULT_SPHERE.tint();
        if (json.has("tint")) {
            String text = text(json.get("tint"));
            if (text == null || !text.startsWith("#") || (text.length() != 7 && text.length() != 9)) {
                throw new IllegalArgumentException("tint must be a colour like \"#66FFB43C\"");
            }
            try {
                long value = Long.parseLong(text.substring(1), 16);
                tint = text.length() == 7 ? (int) (0xFF000000L | value) : (int) value;
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("tint is not a colour: " + text, exception);
            }
        }
        float film = DEFAULT_SPHERE.film();
        if (json.has("film")) {
            JsonElement value = json.get("film");
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber() || !(value.getAsFloat() > 0.0f)
                    || !Float.isFinite(value.getAsFloat())) {
                throw new IllegalArgumentException("film must be a thickness above 0, nanometres");
            }
            film = value.getAsFloat();
        }
        return new SphereStyle(tint, film);
    }

    /** The layer a rule gives this bone, if any rule names it. */
    public Optional<GeoLayer> layer(String bone) {
        Rule<GeoLayer> rule = best(layers, bone);
        return rule == null ? Optional.empty() : Optional.of(rule.value());
    }

    /** Whether the bone is shaded as a sphere round its pivot. */
    public boolean radialNormals(String bone) {
        return best(radial, bone) != null;
    }

    /** The furthest distance the bone is drawn from, blocks ({@link Float#POSITIVE_INFINITY} if no limit). */
    public float lodDistance(String bone) {
        Rule<Float> rule = best(lod, bone);
        return rule == null ? Float.POSITIVE_INFINITY : rule.value();
    }

    /** How the bone looks as a sphere, or null if it is drawn as its cubes. */
    public @Nullable SphereStyle sphere(String bone) {
        Rule<SphereStyle> rule = best(spheres, bone);
        return rule == null ? null : rule.value();
    }

    /** The exact bone names (not patterns) the config mentions, to warn about names the model lacks. */
    public Set<String> exactNames() {
        Set<String> names = new TreeSet<>();
        for (Rule<GeoLayer> rule : layers) {
            if (rule.exact()) {
                names.add(rule.pattern());
            }
        }
        for (Rule<Boolean> rule : radial) {
            if (rule.exact()) {
                names.add(rule.pattern());
            }
        }
        for (Rule<Float> rule : lod) {
            if (rule.exact()) {
                names.add(rule.pattern());
            }
        }
        for (Rule<SphereStyle> rule : spheres) {
            if (rule.exact()) {
                names.add(rule.pattern());
            }
        }
        return names;
    }

    private static <T> @Nullable Rule<T> best(List<Rule<T>> rules, String bone) {
        Rule<T> best = null;
        for (Rule<T> rule : rules) {
            if (rule.matches(bone) && (best == null || rule.specificity() > best.specificity())) {
                best = rule;
            }
        }
        return best;
    }

    /** A pattern with at most one {@code *}, at its start or end. */
    private static String checked(String pattern) {
        int stars = pattern.length() - pattern.replace("*", "").length();
        boolean placed = pattern.equals("*") || pattern.indexOf('*') == pattern.length() - 1
                || pattern.indexOf('*') == 0;
        if (pattern.isEmpty() || stars > 1 || (stars == 1 && !placed)) {
            throw new IllegalArgumentException("\"" + pattern + "\" is not a bone name or a pattern like "
                    + "\"plate_*\" or \"*_glow\"");
        }
        return pattern;
    }

    private static @Nullable String text(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    private static @Nullable JsonObject section(JsonObject json, String key, String source, Consumer<String> warnings) {
        JsonElement element = json.get(key);
        if (element == null) {
            return null;
        }
        if (!element.isJsonObject()) {
            warnings.accept(source + ": " + key + " must be an object; it is ignored");
            return null;
        }
        return element.getAsJsonObject();
    }
}
