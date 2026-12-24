package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.ranger.logic.WeaponShape;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The ranger weapons' Bedrock models (DESIGN.md section 6): model {@code bubblegun:ranger/<id>}, texture
 * {@code textures/item/ranger/<id>.png}, animations {@code animation.ranger.<id>.<name>}, and their shape at rest
 * ({@link WeaponShape}).
 *
 * <p>First person draws a weapon in its <i>weapon space</i>: the model file's space in blocks (grip at the origin,
 * y up, the muzzle along -z) seen as in Blockbench, which shows the file's x mirrored. {@link #toWeaponSpace} puts
 * matrices from weapon space into the model space {@code GeoRenderer} draws in (y down, ground at 24 pixels).
 */
@Environment(EnvType.CLIENT)
public final class RangerModels {

    private static final float PIXEL = 1.0f / 16.0f;
    /** The ground of model space: 24 pixels below the file's origin. */
    private static final float GROUND = 24.0f;

    private static final Map<GeoModel, WeaponShape> SHAPES = new WeakHashMap<>();

    private RangerModels() {
    }

    /** A weapon's model id. */
    public static Identifier model(String weaponId) {
        return Identifier.of(BubbleGunMod.MOD_ID, "ranger/" + weaponId);
    }

    /** A weapon's texture. */
    public static Identifier texture(String weaponId) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/item/ranger/" + weaponId + ".png");
    }

    /** The full name of one of a weapon's animations ({@code idle}, {@code fire}...). */
    public static String animation(String weaponId, String name) {
        return "animation.ranger." + weaponId + "." + name;
    }

    /** A weapon's shape at rest (anchors, reach behind the grip, sight line), read once per loaded model. */
    public static WeaponShape shape(String weaponId) {
        Identifier id = model(weaponId);
        if (!GeoResources.loaded(id)) {
            return WeaponShape.FALLBACK;
        }
        return SHAPES.computeIfAbsent(GeoResources.model(id), WeaponShape::of);
    }

    /** Turns matrices placed in weapon space into the model space the model is drawn in. */
    public static void toWeaponSpace(MatrixStack matrices) {
        matrices.translate(0.0f, GROUND * PIXEL, 0.0f);
        matrices.scale(-1.0f, -1.0f, 1.0f);
    }
}
