package com.example.bubblegun.client.armor;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.model.JsonBoxModels;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * The big 3D armour parts ("decor") of the class armour, built from {@code assets/bubblegun/armor_decor/
 * <style>.json}, which {@code tools/generate_armor_decor.py} writes together with the textures, so geometry and
 * texture layout always match.
 *
 * <p>One model is baked per set: boxes whose {@code min_tier} is above the set's rank are left out. Each group
 * (named like {@code chest_right_arm}: armour slot and body part) holds its boxes as children; cape boxes are
 * named {@code cape_<n>} so the renderer can swing them (see {@link JsonBoxModels}).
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
        return JsonBoxModels.build("/assets/" + BubbleGunMod.MOD_ID + "/armor_decor/" + style + ".json", GROUPS, tier);
    }

    /** The cape boxes of a baked group, in order. */
    public static List<ModelPart> capes(ModelPart group) {
        return JsonBoxModels.capes(group);
    }
}
