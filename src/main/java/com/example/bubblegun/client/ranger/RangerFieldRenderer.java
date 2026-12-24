package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoStates;
import com.example.bubblegun.client.ranger.logic.ProjectileModels;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.entity.RangerFieldEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/**
 * Draws the fields that have a model (a portal's ring, a singularity's core; {@link ProjectileModels#field}),
 * sized to the field's radius, opening at the start and collapsing at the end; every field's look is mostly its
 * looping effect ({@link RangerEntityFx}). A portal turns to face the camera.
 */
@Environment(EnvType.CLIENT)
public final class RangerFieldRenderer extends EntityRenderer<RangerFieldEntity> {

    private static final float TICKS_PER_SECOND = 20.0f;

    /** A renderer for the field entity type. */
    public RangerFieldRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(RangerFieldEntity field, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        FieldKind kind = field.kind();
        String model = ProjectileModels.field(kind);
        if (model != null) {
            animate(field, kind, model, tickDelta);
            matrices.push();
            matrices.translate(0.0f, field.getHeight() * 0.5f, 0.0f);
            if (kind == FieldKind.PORTAL) {
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f
                        - dispatcher.camera.getYaw()));
            }
            float size = Math.max(0.05f, field.radius() / ProjectileModels.fieldModelRadius(kind));
            matrices.scale(size, size, size);
            RangerEntityModels.draw(field, model, ProjectileModels.FLY, tickDelta, matrices, consumers,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE);
            matrices.pop();
        }
        super.render(field, yaw, tickDelta, matrices, consumers, light);
    }

    /** Plays the model's opening at the start and its closing at the end of the field's life. */
    private static void animate(RangerFieldEntity field, FieldKind kind, String model, float tickDelta) {
        GeoStates.State state = RangerEntityModels.state(field, model);
        float age = field.age + tickDelta;
        String opening = ProjectileModels.fieldOpening(kind);
        GeoAnimation open = opening == null ? null : RangerEntityModels.animation(model, opening);
        if (open != null && age < open.length() * TICKS_PER_SECOND) {
            state.controller().layer("open").play(open).weight(1.0f);
        }
        String closing = ProjectileModels.fieldClosing(kind);
        GeoAnimation close = closing == null ? null : RangerEntityModels.animation(model, closing);
        if (close != null && field.duration() - age <= close.length() * TICKS_PER_SECOND) {
            state.controller().layer("close").play(close).weight(1.0f);
        }
    }

    @Override
    public Identifier getTexture(RangerFieldEntity field) {
        String model = ProjectileModels.field(field.kind());
        return RangerEntityModels.texture(model == null ? "bubble_round" : model);
    }
}
