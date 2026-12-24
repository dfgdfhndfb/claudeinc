package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.fx.game.FxAnchors;
import com.example.bubblegun.client.fx.render.FxFrame;
import com.example.bubblegun.client.fx.render.ScreenGuard;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Draws a ranger projectile as its weapon fires it ({@link RangerShotLooks}): the weapon's own shot model with its
 * {@code fly} loop once the model is there, else the stand-in of its shape tinted with the weapon's colour; turned
 * along its flight, sized by its scale, its rarity and a full charge, pulsing and spinning as its rarity says, and
 * blooming from Rare up. Projectiles glow: they are drawn at full brightness. The own models' {@code tail} and
 * {@code core} are recorded for the effects ({@link RangerEntityFx} hangs the trail on the tail). Trails and
 * bursts are effects.
 */
@Environment(EnvType.CLIENT)
public final class RangerProjectileRenderer extends EntityRenderer<RangerProjectileEntity> {

    /** The bone a projectile's trail streams from, and its centre (the weapons' own shot models have both). */
    public static final String TAIL = "tail";
    public static final String CORE = "core";
    /** A projectile slower than this (stuck, or about to burst) keeps facing the way it last flew. */
    private static final double MIN_SPEED = 1.0e-3;
    /** The smallest size a projectile is drawn at, against its model. */
    private static final float MIN_SIZE = 0.05f;
    private static final float TICKS_PER_SECOND = 20.0f;

    private final AnchorSink sink = new AnchorSink();

    /** A renderer for the projectile entity type. */
    public RangerProjectileRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(RangerProjectileEntity projectile, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        RangerShotLooks.Look look = RangerShotLooks.look(projectile);
        float seconds = (projectile.age + tickDelta) / TICKS_PER_SECOND;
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
        VfxProfile profile = RangerProjectileVfx.profileOf(projectile);
        VfxProfile.ModelMotion motion = profile == null ? VfxProfile.ModelMotion.STILL : profile.model();
        float spin = look.motion().spinAt(seconds) + motion.spin() * seconds;
        if (spin != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin % 360.0f));
        }
        // The profile's wobble squashes and stretches it along its flight, keeping its volume about the same.
        float wobble = motion.wobble() * (float) Math.sin(Math.PI * 2.0 * motion.wobbleHertz() * seconds);
        // Just out of the player's own gun a shot is right at the camera: drawn full size it would fill the view.
        Vec3d at = projectile.getLerpedPos(tickDelta);
        float near = dispatcher.camera == null ? 1.0f
                : ScreenGuard.near((float) at.distanceTo(dispatcher.camera.getPos()));
        float size = Math.max(MIN_SIZE, projectile.scale() * look.ownScale() * look.motion().sizeAt(seconds)
                * motion.scale() * near);
        float across = size * (1.0f - wobble * 0.5f);
        matrices.scale(across, across, size * (1.0f + wobble) * look.stretch());
        GeoRenderer.Detail detail = new GeoRenderer.Detail(0.0f, false, look.motion().bloom(),
                look.own() && FxFrame.inWorld() ? sink.start(projectile) : null);
        RangerEntityModels.draw(projectile, look.model(), look.animation(), tickDelta, matrices, consumers,
                LightmapTextureManager.MAX_LIGHT_COORDINATE, look.tint(), detail);
        sink.holder = null;
        matrices.pop();
        super.render(projectile, yaw, tickDelta, matrices, consumers, light);
    }

    @Override
    public Identifier getTexture(RangerProjectileEntity projectile) {
        return RangerEntityModels.texture(RangerShotLooks.look(projectile).model());
    }

    /** Records where an own shot model's tail and core were drawn, in the world. */
    private static final class AnchorSink implements GeoRenderer.Anchors {
        private static final Set<String> WANTED = Set.of(TAIL, CORE);
        @Nullable
        private RangerProjectileEntity holder;
        private Vec3d camera = Vec3d.ZERO;

        AnchorSink start(RangerProjectileEntity projectile) {
            holder = projectile;
            camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
            return this;
        }

        @Override
        public boolean wants(String bone) {
            return WANTED.contains(bone);
        }

        @Override
        public void anchor(String bone, float x, float y, float z) {
            if (holder != null) {
                FxAnchors.record(holder, bone, camera.x + x, camera.y + y, camera.z + z);
            }
        }
    }
}
