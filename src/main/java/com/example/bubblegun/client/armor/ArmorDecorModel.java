package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The big 3D armour parts ("decor") of the class armour, built from {@code assets/bubblegun/armor_decor/
 * <style>.json}, which {@code tools/generate_armor_decor.py} writes together with the textures, so geometry and
 * texture layout always match.
 *
 * <p>One model is baked per set: boxes whose {@code min_tier} is above the set's rank are left out. Each group
 * (named like {@code chest_right_arm}: armour slot and body part) holds its boxes as children; cape boxes are
 * named {@code cape_<n>} so the renderer can swing them.
 */
@Environment(EnvType.CLIENT)
public final class ArmorDecorModel {

    /** The groups and which armour slot / body part they belong to; see ArmorDecorFeatureRenderer. */
    public static final String HEAD = "head";
    public static final String CHEST_BODY = "chest_body";
    public static final String CHEST_RIGHT_ARM = "chest_right_arm";
    public static final String CHEST_LEFT_ARM = "chest_left_arm";
    public static final String LEGS_BODY = "legs_body";
    public static final String LEGS_RIGHT_LEG = "legs_right_leg";
    public static final String LEGS_LEFT_LEG = "legs_left_leg";
    public static final String FEET_RIGHT_LEG = "feet_right_leg";
    public static final String FEET_LEFT_LEG = "feet_left_leg";
    private static final List<String> GROUPS = List.of(HEAD, CHEST_BODY, CHEST_RIGHT_ARM, CHEST_LEFT_ARM, LEGS_BODY,
            LEGS_RIGHT_LEG, LEGS_LEFT_LEG, FEET_RIGHT_LEG, FEET_LEFT_LEG);

    private static final Map<String, JsonObject> DEFINITIONS = new ConcurrentHashMap<>();

    private ArmorDecorModel() {
    }

    /** Model layer of one set's decor. */
    public static EntityModelLayer layer(String setId) {
        return new EntityModelLayer(Identifier.of(BubbleGunMod.MOD_ID, "armor_decor_" + setId), "main");
    }

    /** Texture of one set's decor. */
    public static Identifier texture(String setId) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/models/armor/" + setId + "_decor.png");
    }

    /** Names of all groups, each present (possibly empty) in every baked model. */
    public static List<String> groups() {
        return GROUPS;
    }

    /**
     * The decor of one set of a style.
     *
     * @throws IllegalStateException if the style's geometry file is missing or broken (a packaging error)
     */
    public static TexturedModelData getTexturedModelData(String style, int tier) {
        JsonObject definition = definition(style);
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();
        JsonObject groups = definition.getAsJsonObject("groups");
        for (String group : GROUPS) {
            ModelPartData groupData = root.addChild(group, ModelPartBuilder.create(), ModelTransform.NONE);
            if (groups == null || !groups.has(group)) {
                continue;
            }
            int index = 0;
            int capes = 0;
            for (JsonElement element : groups.getAsJsonArray(group)) {
                JsonObject box = element.getAsJsonObject();
                if (box.get("min_tier").getAsInt() > tier) {
                    continue;
                }
                String name = box.get("cape").getAsBoolean() ? "cape_" + capes++ : "box_" + index++;
                addBox(groupData, name, box);
            }
        }
        return TexturedModelData.of(data, definition.get("texture_width").getAsInt(),
                definition.get("texture_height").getAsInt());
    }

    private static void addBox(ModelPartData group, String name, JsonObject box) {
        float[] uv = floats(box.getAsJsonArray("uv"));
        float[] pivot = floats(box.getAsJsonArray("pivot"));
        float[] rotation = floats(box.getAsJsonArray("rotation"));
        float[] from = floats(box.getAsJsonArray("from"));
        float[] size = floats(box.getAsJsonArray("size"));
        float inflate = box.get("inflate").getAsFloat();
        group.addChild(name,
                ModelPartBuilder.create().uv((int) uv[0], (int) uv[1])
                        .cuboid(from[0], from[1], from[2], size[0], size[1], size[2], new Dilation(inflate)),
                ModelTransform.of(pivot[0], pivot[1], pivot[2], rotation[0], rotation[1], rotation[2]));
    }

    /** The cape boxes of a baked group, in order. */
    public static List<ModelPart> capes(ModelPart group) {
        List<ModelPart> capes = new ArrayList<>();
        for (int i = 0; group.hasChild("cape_" + i); i++) {
            capes.add(group.getChild("cape_" + i));
        }
        return capes;
    }

    private static float[] floats(JsonArray array) {
        float[] values = new float[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsFloat();
        }
        return values;
    }

    private static JsonObject definition(String style) {
        return DEFINITIONS.computeIfAbsent(style, ArmorDecorModel::read);
    }

    private static JsonObject read(String style) {
        String path = "/assets/" + BubbleGunMod.MOD_ID + "/armor_decor/" + style + ".json";
        try (InputStream stream = ArmorDecorModel.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing armour decor geometry " + path);
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException | JsonParseException | IllegalStateException exception) {
            throw new IllegalStateException("Could not read armour decor geometry " + path, exception);
        }
    }
}
