package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.ProjectileModels;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Draws a ranger projectile with the model of its shape ({@link ProjectileModels#projectile}), turned along its
 * flight, sized by its scale (a rail bubble stretched into a streak) and playing its {@code fly} loop. Projectiles
 * glow: they are drawn at full brightness. Their trails and bursts are effects ({@link RangerEntityFx}).
 */
@Environment(EnvType.CLIENT)
public final class RangerProjectileRenderer extends EntityRenderer<RangerProjectileEntity> {

    /** A projectile slower than this (stuck, or about to burst) keeps facing the way it last flew. */
    private static final double MIN_SPEED = 1.0e-3;

    /** A renderer for the projectile entity type. */
    public RangerProjectileRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(RangerProjectileEntity projectile, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        ProjectileModels.Look look = ProjectileModels.projectile(projectile.visual());
        matrices.push();
        matrices.translate(0.0f, projectile.getHeight() * 0.5f, 0.0f);
        Vec3d velocity = projectile.getVelocity();
        if (velocity.lengthSquared() > MIN_SPEED * MIN_SPEED) {
            RangerEntityModels.face(matrices, velocity);
        } else {
            float facing = MathHelper.lerp(tickDelta, projectile.prevYaw, projectile.getYaw());
            float tilt = MathHelper.lerp(tickDelta, projectile.prevPitch, projectile.getPitch());
            RangerEntityModels.face(matrices, Vec3d.fromPolar(tilt, facing));
        }
        float size = Math.max(0.05f, projectile.scale() * look.scale());
        matrices.scale(size, size, size * look.stretch());
        RangerEntityModels.draw(projectile, look.model(), ProjectileModels.FLY, tickDelta, matrices, consumers,
                LightmapTextureManager.MAX_LIGHT_COORDINATE);
        matrices.pop();
        super.render(projectile, yaw, tickDelta, matrices, consumers, light);
    }

    @Override
    public Identifier getTexture(RangerProjectileEntity projectile) {
        return RangerEntityModels.texture(ProjectileModels.projectile(projectile.visual()).model());
    }
}
