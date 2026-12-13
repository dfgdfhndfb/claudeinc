package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.ranger.logic.Vec3;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The ranger weapons' Bedrock models (DESIGN.md section 6): model {@code bubblegun:ranger/<id>}, texture
 * {@code textures/item/ranger/<id>.png}, animations {@code animation.ranger.<id>.<name>}, and where their anchor
 * bones sit at rest.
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

    /**
     * Where a model's anchor bones sit at rest, in weapon space (blocks).
     *
     * @param muzzle   where shots leave ({@code muzzle}; the far end of the model if it has none)
     * @param gripLeft where the off hand holds ({@code grip_l}), or null if the weapon is held in one hand
     * @param eye      where the eye looks along it when aiming ({@code scope_eye}), or null for the hold's default
     * @param eject    where spent rounds leave ({@code eject}), or null
     * @param center   the weapon's middle, between the grip and the muzzle (it is turned about this when inspected)
     */
    public record Anchors(Vec3 muzzle, @Nullable Vec3 gripLeft, @Nullable Vec3 eye, @Nullable Vec3 eject,
                          Vec3 center) {
    }

    /** A weapon with no model yet: a muzzle a foot ahead of the grip. */
    private static final Anchors FALLBACK = new Anchors(new Vec3(0.0f, 0.0f, -0.75f), null, null, null,
            new Vec3(0.0f, 0.0f, -0.375f));

    private static final Map<GeoModel, Anchors> ANCHORS = new WeakHashMap<>();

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

    /** A weapon's anchors at rest, found once per loaded model. */
    public static Anchors anchors(String weaponId) {
        Identifier id = model(weaponId);
        if (!GeoResources.loaded(id)) {
            return FALLBACK;
        }
        return ANCHORS.computeIfAbsent(GeoResources.model(id), RangerModels::find);
    }

    /** Turns matrices placed in weapon space into the model space the model is drawn in. */
    public static void toWeaponSpace(MatrixStack matrices) {
        matrices.translate(0.0f, GROUND * PIXEL, 0.0f);
        matrices.scale(-1.0f, -1.0f, 1.0f);
    }

    private static Anchors find(GeoModel model) {
        Vec3 muzzle = bone(model, "muzzle");
        if (muzzle == null) {
            muzzle = FALLBACK.muzzle();
        }
        Vec3 grip = bone(model, "grip_r");
        Vec3 origin = grip == null ? Vec3.ZERO : grip;
        return new Anchors(muzzle, bone(model, "grip_l"), bone(model, "scope_eye"), bone(model, "eject"),
                origin.lerp(muzzle, 0.5f));
    }

    /** A bone's pivot in weapon space, or null if the model lacks it. */
    @Nullable
    private static Vec3 bone(GeoModel model, String name) {
        int index = model.boneIndex(name);
        if (index < 0) {
            return null;
        }
        GeoBone bone = model.bone(index);
        return new Vec3(-bone.pivotX() * PIXEL, (GROUND - bone.pivotY()) * PIXEL, bone.pivotZ() * PIXEL);
    }
}
