package com.example.bubblegun.client.slash;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The anchors of every warrior weapon model ({@link WeaponAnchors}), read once from
 * {@code item_models/blade_anchors.json} in the mod's jar (written by {@code tools/generate_warrior_assets.py}).
 */
@Environment(EnvType.CLIENT)
public final class BladeAnchors {

    private static final String PATH = "/assets/" + BubbleGunMod.MOD_ID + "/item_models/blade_anchors.json";

    @Nullable
    private static Map<String, WeaponAnchors> loaded;

    private BladeAnchors() {
    }

    /** The anchors of a weapon model, or {@code null} if it has none (or the file could not be read). */
    @Nullable
    public static WeaponAnchors of(String modelId) {
        if (loaded == null) {
            loaded = load();
        }
        return loaded.get(modelId);
    }

    private static Map<String, WeaponAnchors> load() {
        Map<String, WeaponAnchors> anchors = new HashMap<>();
        try (InputStream stream = BladeAnchors.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                BubbleGunMod.LOGGER.error("Missing {}: warrior weapons will have no swing trails", PATH);
                return anchors;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                anchors.put(entry.getKey(), parse(entry.getValue().getAsJsonObject()));
            }
        } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException exception) {
            BubbleGunMod.LOGGER.error("Could not read {}: warrior weapons will have no swing trails", PATH,
                    exception);
            anchors.clear();
        }
        return anchors;
    }

    private static WeaponAnchors parse(JsonObject json) {
        JsonElement support = json.get("support");
        List<WeaponAnchors.Blade> blades = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("blades")) {
            JsonObject blade = element.getAsJsonObject();
            List<WeaponAnchors.Edge> edges = new ArrayList<>();
            for (JsonElement edge : blade.getAsJsonArray("edges")) {
                JsonObject edgeJson = edge.getAsJsonObject();
                edges.add(new WeaponAnchors.Edge(points(edgeJson.getAsJsonArray("points")),
                        points(edgeJson.getAsJsonArray("normals"))));
            }
            blades.add(new WeaponAnchors.Blade(points(blade.getAsJsonArray("trail")), edges,
                    "edge".equals(blade.get("mode").getAsString())));
        }
        return new WeaponAnchors(point(json.getAsJsonArray("pivot")),
                support == null || support.isJsonNull() ? null : point(support.getAsJsonArray()),
                point(json.getAsJsonArray("forward")), blades);
    }

    private static List<WeaponAnchors.Point> points(JsonArray array) {
        List<WeaponAnchors.Point> points = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            points.add(point(element.getAsJsonArray()));
        }
        return points;
    }

    private static WeaponAnchors.Point point(JsonArray array) {
        if (array.size() != 3) {
            throw new IllegalArgumentException("a point needs three coordinates, got " + array.size());
        }
        return new WeaponAnchors.Point(array.get(0).getAsFloat(), array.get(1).getAsFloat(),
                array.get(2).getAsFloat());
    }
}
