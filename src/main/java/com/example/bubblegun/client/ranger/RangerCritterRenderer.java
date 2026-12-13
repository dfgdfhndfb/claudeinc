package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.ranger.logic.ProjectileModels;
import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.entity.RangerCritterEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a ranger critter with its model ({@link ProjectileModels#critter}): facing its target (or the way it
 * moves), looping its way of getting around, attacking when it is at its target, leaping when it jumps and swelling
 * before it bursts. A soap worm drags its body segments behind its head, swaying.
 */
@Environment(EnvType.CLIENT)
public final class RangerCritterRenderer extends EntityRenderer<RangerCritterEntity> {

    /** A critter this close to its target attacks, blocks. */
    private static final double ATTACK_RANGE = 1.6;
    /** A hopping critter rising this fast is leaping, blocks per tick. */
    private static final double LEAP_SPEED = 0.05;
    /** A hopping critter swells for its burst this many ticks before its life ends. */
    private static final int BURST_TICKS = 10;
    /** A worm's segments: spacing along its body, blocks, and their sway. */
    private static final float SEGMENT_SPACING = 0.22f;
    private static final float SEGMENT_SWAY = 0.08f;
    private static final float SEGMENT_WAVE = 0.35f;

    /** A renderer for the critter entity type. */
    public RangerCritterRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.2f;
    }

    @Override
    public void render(RangerCritterEntity critter, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        CritterKind kind = critter.kind();
        ProjectileModels.Critter look = ProjectileModels.critter(kind);
        Entity target = critter.targetId() < 0 ? null : critter.getWorld().getEntityById(critter.targetId());
        animate(critter, kind, look, target);
        Vec3d facing = target != null ? target.getPos().add(0.0, target.getHeight() * 0.5, 0.0)
                .subtract(critter.getPos()) : critter.getVelocity();
        if (kind.movement() != CritterKind.Movement.FLY && kind.movement() != CritterKind.Movement.HOVER) {
            facing = new Vec3d(facing.x, 0.0, facing.z);
        }
        matrices.push();
        RangerEntityModels.face(matrices, facing);
        RangerEntityModels.draw(critter, look.model(), look.move(), tickDelta, matrices, consumers, light);
        if (kind == CritterKind.WORM) {
            float age = critter.age + tickDelta;
            for (int segment = 1; segment <= ProjectileModels.WORM_SEGMENTS; segment++) {
                matrices.push();
                float sway = MathHelper.sin(age * SEGMENT_WAVE - segment) * SEGMENT_SWAY * segment;
                matrices.translate(sway, 0.0f, segment * SEGMENT_SPACING);
                RangerEntityModels.draw(critter, ProjectileModels.WORM_SEGMENT, look.move(), tickDelta, matrices,
                        consumers, light);
                matrices.pop();
            }
        }
        matrices.pop();
        super.render(critter, yaw, tickDelta, matrices, consumers, light);
    }

    /** Layers its attack, leap and burst over its way of getting around. */
    private static void animate(RangerCritterEntity critter, CritterKind kind, ProjectileModels.Critter look,
                                @Nullable Entity target) {
        AnimationController controller = RangerEntityModels.state(critter, look.model()).controller();
        boolean close = target != null && (critter.attached() || critter.squaredDistanceTo(target)
                <= ATTACK_RANGE * ATTACK_RANGE);
        layer(controller, "attack", look.model(), look.attack(), close);
        boolean leaping = kind.movement() == CritterKind.Movement.HOP && !critter.isOnGround()
                && critter.getVelocity().y > LEAP_SPEED;
        layer(controller, "leap", look.model(), look.leap(), leaping);
        layer(controller, "burst", look.model(), look.burst(), critter.age >= kind.lifetimeTicks() - BURST_TICKS);
    }

    /** Plays an animation on a layer while {@code on} (it replays as it ends), or stops it. */
    private static void layer(AnimationController controller, String layer, String model, @Nullable String name,
                              boolean on) {
        GeoAnimation animation = name == null ? null : RangerEntityModels.animation(model, name);
        if (animation != null && on) {
            controller.layer(layer).play(animation).weight(1.0f);
        } else if (!on) {
            controller.layer(layer).stop();
        }
    }

    @Override
    public Identifier getTexture(RangerCritterEntity critter) {
        return RangerEntityModels.texture(ProjectileModels.critter(critter.kind()).model());
    }
}
