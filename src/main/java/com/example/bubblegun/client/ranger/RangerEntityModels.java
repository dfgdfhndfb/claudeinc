package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.geo.GeoStates;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the models of ranger projectiles, critters and fields ({@code geo/ranger/projectile/<name>}, texture
 * {@code textures/entity/ranger/<name>.png}, animations {@code animation.ranger.projectile.<name>.<anim>}), each
 * entity with its own animation state, in the model's file space (as in Blockbench) at the matrices' origin.
 */
@Environment(EnvType.CLIENT)
public final class RangerEntityModels {

    private static final float LOOP_FADE = 0.15f;

    private RangerEntityModels() {
    }

    /** A projectile model's id. */
    public static Identifier model(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "ranger/projectile/" + name);
    }

    /** A projectile model's texture. */
    public static Identifier texture(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/entity/ranger/" + name + ".png");
    }

    /** One of a projectile model's animations, or null if it has none of that name. */
    @Nullable
    public static GeoAnimation animation(String name, String animation) {
        return GeoResources.animation("animation.ranger.projectile." + name + "." + animation);
    }

    /** The animation state of an entity drawn with a model. */
    public static GeoStates.State state(Entity entity, String name) {
        return GeoStates.of(entity, GeoResources.model(model(name)));
    }

    /**
     * Draws a model, its base animation looping.
     *
     * @param loop the looping animation's name, or null for none
     */
    public static void draw(Entity entity, String name, @Nullable String loop, float tickDelta,
                            MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        draw(entity, name, loop == null ? null : animation(name, loop), tickDelta, matrices, consumers, light,
                0xFFFFFFFF, GeoRenderer.Detail.FULL);
    }

    /**
     * Draws a model with a looping animation found by the caller, a tint and a level of detail (bloom, anchors).
     *
     * @param looping the looping animation, or null for none
     * @param tint    ARGB tint
     */
    public static void draw(Entity entity, String name, @Nullable GeoAnimation looping, float tickDelta,
                            MatrixStack matrices, VertexConsumerProvider consumers, int light, int tint,
                            GeoRenderer.Detail detail) {
        Identifier id = model(name);
        GeoModel model = GeoResources.model(id);
        GeoStates.State state = GeoStates.of(entity, model);
        AnimationController controller = state.controller();
        if (looping != null) {
            controller.play(looping, LOOP_FADE);
        }
        Identifier skin = GeoResources.loaded(id) ? texture(name) : MissingSprite.getMissingSpriteId();
        matrices.push();
        RangerModels.toWeaponSpace(matrices);
        GeoRenderer.render(model, state.pose(tickDelta), skin, null, matrices, consumers, light,
                OverlayTexture.DEFAULT_UV, tint, detail);
        matrices.pop();
    }

    /**
     * Turns matrices so the model's -z points along {@code direction} (and its up stays as near up as it can);
     * nothing if the direction is too short.
     */
    public static void face(MatrixStack matrices, Vec3d direction) {
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (horizontal + Math.abs(direction.y) < 1.0e-6) {
            return;
        }
        float yaw = (float) Math.atan2(-direction.x, -direction.z);
        float pitch = (float) Math.atan2(direction.y, horizontal);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pitch));
    }
}
