package com.example.bubblegun.client.fx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The player's effect settings ({@code config/bubblegun-fx.json}): a quality preset and switches for each kind of
 * effect. Reading is forgiving: a missing or broken value keeps its default and is reported, the rest still apply.
 *
 * @param quality      the quality preset
 * @param bloom        whether emissive things glow (bloom)
 * @param distortion   whether the air bends around effects
 * @param particles    whether effect particles are drawn at all
 * @param shake        whether effects shake the camera
 * @param fov          whether effects kick the field of view
 * @param screenPulses whether effects flash the screen's edges (colour split, darkening)
 */
public record FxSettings(FxQuality quality, boolean bloom, boolean distortion, boolean particles, boolean shake,
                         boolean fov, boolean screenPulses) {

    /** Everything on, high quality. */
    public static final FxSettings DEFAULT = new FxSettings(FxQuality.HIGH, true, true, true, true, true, true);

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** These settings with another quality. */
    public FxSettings withQuality(FxQuality newQuality) {
        return new FxSettings(newQuality, bloom, distortion, particles, shake, fov, screenPulses);
    }

    /** Whether distortion is both switched on and allowed at this quality. */
    public boolean distortionActive() {
        return distortion && quality.distortion();
    }

    /**
     * Reads settings. Never fails: text that is not JSON gives the defaults, a bad value keeps its default.
     *
     * @param reader   the file's text
     * @param problems told about every value that could not be used, in words
     */
    public static FxSettings read(Reader reader, Consumer<String> problems) {
        JsonObject json;
        try {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                problems.accept("the settings are not a JSON object; using defaults");
                return DEFAULT;
            }
            json = root.getAsJsonObject();
        } catch (JsonParseException exception) {
            problems.accept("the settings are not valid JSON (" + exception.getMessage() + "); using defaults");
            return DEFAULT;
        }
        FxQuality quality = DEFAULT.quality;
        JsonElement qualityElement = json.get("quality");
        if (qualityElement != null) {
            quality = quality(qualityElement, problems);
        }
        return new FxSettings(quality, flag(json, "bloom", DEFAULT.bloom, problems),
                flag(json, "distortion", DEFAULT.distortion, problems),
                flag(json, "particles", DEFAULT.particles, problems), flag(json, "shake", DEFAULT.shake, problems),
                flag(json, "fov", DEFAULT.fov, problems), flag(json, "screen_pulses", DEFAULT.screenPulses, problems));
    }

    /** These settings as the JSON {@link #read} reads. */
    public String toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("quality", quality.name().toLowerCase(Locale.ROOT));
        json.addProperty("bloom", bloom);
        json.addProperty("distortion", distortion);
        json.addProperty("particles", particles);
        json.addProperty("shake", shake);
        json.addProperty("fov", fov);
        json.addProperty("screen_pulses", screenPulses);
        return GSON.toJson(json);
    }

    private static FxQuality quality(JsonElement element, Consumer<String> problems) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String name = element.getAsString().trim().toUpperCase(Locale.ROOT);
            for (FxQuality quality : FxQuality.values()) {
                if (quality.name().equals(name)) {
                    return quality;
                }
            }
        }
        List<String> names = new ArrayList<>();
        for (FxQuality quality : FxQuality.values()) {
            names.add(quality.name().toLowerCase(Locale.ROOT));
        }
        problems.accept("\"quality\" must be one of " + names + ", not " + element + "; using "
                + DEFAULT.quality.name().toLowerCase(Locale.ROOT));
        return DEFAULT.quality;
    }

    private static boolean flag(JsonObject json, String key, boolean fallback, Consumer<String> problems) {
        JsonElement element = json.get(key);
        if (element == null) {
            return fallback;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        problems.accept("\"" + key + "\" must be true or false, not " + element + "; using " + fallback);
        return fallback;
    }
}
