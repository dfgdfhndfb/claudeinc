package com.example.bubblegun.client.ranger.logic;

import com.example.bubblegun.client.geo.GeoBone;
import com.example.bubblegun.client.geo.GeoMath;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoQuad;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * What first person needs to know about a weapon's model at rest, in its <i>weapon space</i> (the model file's
 * space in blocks: grip at the origin, y up, the muzzle along -z, x as Blockbench shows it): its anchor bones and
 * the outline of its top along its middle. Aiming lays the eye along the weapon just over everything in front of
 * it, so the sights (or simply the top of the weapon) line up under the crosshair whatever its shape, and the
 * stock passes under the camera as it would against a cheek.
 */
public final class WeaponShape {

    /** A weapon with no model yet: a muzzle a foot ahead of the grip and nothing above it. */
    public static final WeaponShape FALLBACK = new WeaponShape(new Vec3(0.0f, 0.0f, -0.75f), null, null, null,
            new float[0], new float[0]);

    private static final float PIXEL = 1.0f / 16.0f;
    /** The ground of the model space the parser bakes into: 24 pixels below the file's origin (y down). */
    private static final float GROUND = 24.0f;
    /** How far either side of the middle (pixels) a point counts towards the top outline. */
    private static final float MIDDLE = 1.5f;
    /**
     * Parts of the weapon closer to the camera than this (view blocks) do not lift the sight line: they pass beside
     * or under the eye (a stock against the cheek) and would be cut away by the view's near plane anyway.
     */
    public static final float EYE_CLEARANCE = 0.06f;

    private final Vec3 muzzle;
    @Nullable
    private final Vec3 gripLeft;
    @Nullable
    private final Vec3 scopeEye;
    @Nullable
    private final Vec3 eject;
    /** Points of the top outline, sorted from the muzzle back (z rising), weapon space blocks. */
    private final float[] outlineZ;
    /** The highest y of the outline from the front up to and including each point. */
    private final float[] highestSoFar;

    private WeaponShape(Vec3 muzzle, @Nullable Vec3 gripLeft, @Nullable Vec3 scopeEye, @Nullable Vec3 eject,
                        float[] outlineZ, float[] highestSoFar) {
        this.muzzle = muzzle;
        this.gripLeft = gripLeft;
        this.scopeEye = scopeEye;
        this.eject = eject;
        this.outlineZ = outlineZ;
        this.highestSoFar = highestSoFar;
    }

    /** Where shots leave ({@code muzzle}; a foot ahead of the grip if the model has none). */
    public Vec3 muzzle() {
        return muzzle;
    }

    /** Where the off hand holds ({@code grip_l}), or null if the weapon is held in one hand. */
    @Nullable
    public Vec3 gripLeft() {
        return gripLeft;
    }

    /** Where the eye looks through its optic ({@code scope_eye}), or null without one. */
    @Nullable
    public Vec3 scopeEye() {
        return scopeEye;
    }

    /** Where spent rounds leave ({@code eject}), or null. */
    @Nullable
    public Vec3 eject() {
        return eject;
    }

    /** The weapon's middle, between the grip and the muzzle (it is turned about this when inspected). */
    public Vec3 center() {
        return Vec3.ZERO.lerp(muzzle, 0.5f);
    }

    /**
     * The highest point along the weapon's middle among its parts no further back than {@code back} (blocks behind
     * the grip; the front is always included), or 0 (the grip's height) if there is none.
     */
    public float topAhead(float back) {
        int index = Arrays.binarySearch(outlineZ, back);
        int last = index >= 0 ? lastAt(index) : -index - 2;
        return last < 0 ? 0.0f : Math.max(0.0f, highestSoFar[last]);
    }

    /**
     * Where the sight line crosses the grip's plane when the weapon is aimed: through its optic if it has one,
     * along the shot for a bow (which has no sights: its arrow is aimed), otherwise just over the top of everything
     * in front of the eye. Its z is 0, so aiming brings the grip itself {@code style.eyeDistance()} ahead.
     */
    public Vec3 sight(HoldStyle style) {
        if (scopeEye != null) {
            return new Vec3(scopeEye.x(), scopeEye.y(), 0.0f);
        }
        if (style.sightAlongShot()) {
            return new Vec3(muzzle.x(), muzzle.y(), 0.0f);
        }
        float scale = style.scale() > 0.0f ? style.scale() : 1.0f;
        return new Vec3(0.0f, topAhead((style.eyeDistance() - EYE_CLEARANCE) / scale), 0.0f);
    }

    /** Reads a model's shape at rest. */
    public static WeaponShape of(GeoModel model) {
        Vec3 muzzle = bone(model, "muzzle");
        List<float[]> outline = new ArrayList<>();
        for (GeoBone bone : model.bones()) {
            if (bone.sphere() != null) {
                Vec3 centre = toWeapon(model, bone, new float[3]);
                float radius = bone.sphere().radius() * PIXEL;
                if (Math.abs(centre.x()) <= MIDDLE * PIXEL + radius) {
                    outline.add(new float[] {centre.z() - radius, centre.y() + radius});
                }
                continue;
            }
            for (GeoQuad quad : bone.quads()) {
                for (int corner = 0; corner < 4; corner++) {
                    Vec3 point = toWeapon(model, bone, new float[] {quad.position(corner, 0),
                        quad.position(corner, 1), quad.position(corner, 2)});
                    if (Math.abs(point.x()) <= MIDDLE * PIXEL) {
                        outline.add(new float[] {point.z(), point.y()});
                    }
                }
            }
        }
        outline.sort(Comparator.comparingDouble(point -> point[0]));
        float[] zs = new float[outline.size()];
        float[] highest = new float[outline.size()];
        float best = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < zs.length; index++) {
            zs[index] = outline.get(index)[0];
            best = Math.max(best, outline.get(index)[1]);
            highest[index] = best;
        }
        return new WeaponShape(muzzle == null ? FALLBACK.muzzle() : muzzle, bone(model, "grip_l"),
                bone(model, "scope_eye"), bone(model, "eject"), zs, highest);
    }

    /** The last outline point sharing the z found at {@code index}. */
    private int lastAt(int index) {
        int last = index;
        while (last + 1 < outlineZ.length && outlineZ[last + 1] == outlineZ[index]) {
            last++;
        }
        return last;
    }

    /** A bone's pivot in weapon space, or null if the model lacks it. */
    @Nullable
    private static Vec3 bone(GeoModel model, String name) {
        int index = model.boneIndex(name);
        return index < 0 ? null : toWeapon(model, model.bone(index), new float[3]);
    }

    /** A point of a bone's own space (pixels from its pivot, turned with it) in weapon space, at rest. */
    private static Vec3 toWeapon(GeoModel model, GeoBone bone, float[] local) {
        float[] point = local;
        GeoBone current = bone;
        while (current != null) {
            GeoBone parent = current.isRoot() ? null : model.bone(current.parent());
            float[] turned = GeoMath.rotate(point, current.rotX(), current.rotY(), current.rotZ());
            point = new float[] {
                turned[0] + current.pivotX() - (parent == null ? 0.0f : parent.pivotX()),
                turned[1] + current.pivotY() - (parent == null ? 0.0f : parent.pivotY()),
                turned[2] + current.pivotZ() - (parent == null ? 0.0f : parent.pivotZ()),
            };
            current = parent;
        }
        return new Vec3(-point[0] * PIXEL, (GROUND - point[1]) * PIXEL, point[2] * PIXEL);
    }
}
