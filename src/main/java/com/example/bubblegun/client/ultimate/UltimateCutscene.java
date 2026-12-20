package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.ultimate.logic.CutscenePath;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The Bubble Apocalypse cutscene: while it plays, the camera follows {@link CutscenePath} instead of the player's
 * eyes (the camera mixin asks {@link #pose}), the player's body is shown, their hand and the hud are hidden behind
 * cinematic bars, and their movement and view are held still. It eases in from the player's view and glides back
 * to it at the end.
 *
 * <p>It plays for the player's own casts (unless switched off in the client settings) and, if they asked for it,
 * for other players' casts landing near them. It can be skipped at any time (the cast key, jump or Esc): the camera
 * then glides back at once. It also ends if the player is hurt, dies or leaves, or the cast is called off. The
 * world keeps running on the server throughout; the cutscene only moves this client's camera, worked out from the
 * same timeline as the meteor, so the two never drift apart.
 */
@Environment(EnvType.CLIENT)
public final class UltimateCutscene {

    private static final UltimateCutscene INSTANCE = new UltimateCutscene();
    /** How long the camera takes to ease into the first shot, seconds. */
    private static final float EASE_IN = 0.5f;
    /** How long the glide back takes after a skip, seconds. */
    private static final float SKIP_GLIDE = 0.6f;
    /** Other players' cutscenes are shown only within this distance of their target, blocks. */
    private static final double WATCH_DISTANCE = 64.0;

    @Nullable
    private CutscenePath path;
    private int castId = -1;
    private float begun;
    private float skippedAt = -1.0f;
    private boolean own;

    /** Where the camera is and which way it looks, for the camera mixin. */
    public record Pose(Vec3d position, float yaw, float pitch) {
    }

    private UltimateCutscene() {
    }

    /** The one instance. */
    public static UltimateCutscene get() {
        return INSTANCE;
    }

    /** A cast began: plays its cutscene if it has one and this player should see it. */
    void onCast(MinecraftClient client, int id, @Nullable UltimateKind kind, int casterId, Vec3d target,
                @Nullable ApocalypseTimeline timeline) {
        ClientPlayerEntity player = client.player;
        if (kind == null || !kind.cinematic() || timeline == null || player == null || client.world == null) {
            return;
        }
        UltimateClientConfig config = UltimateClientConfig.get();
        boolean mine = casterId == player.getId();
        boolean watch = !mine && config.othersCutscenes && player.getPos().distanceTo(target) < WATCH_DISTANCE;
        if (!(mine && config.cutscenes) && !watch) {
            return;
        }
        Entity caster = client.world.getEntityById(casterId);
        Vec3d eye = caster == null ? player.getEyePos() : caster.getEyePos();
        Vec3d flat = new Vec3d(target.x - eye.x, 0.0, target.z - eye.z);
        Vec3d away = flat.lengthSquared() > 1.0e-6 ? flat.normalize() : new Vec3d(1.0, 0.0, 0.0);
        Point targetPoint = new Point(target.x, target.y, target.z);
        path = new CutscenePath(new Point(eye.x, eye.y, eye.z), targetPoint,
                timeline.start(targetPoint, away.x, away.z), timeline);
        castId = id;
        begun = VfxDirector.get().now();
        skippedAt = -1.0f;
        own = mine;
    }

    /** The server ended a cast (or it was called off): its cutscene glides back if it is still playing. */
    void onEnd(int id) {
        if (path != null && id == castId) {
            skip();
        }
    }

    /** Glides back to the player's view now. */
    public void skip() {
        if (path != null && skippedAt < 0.0f) {
            skippedAt = VfxDirector.get().now();
        }
    }

    /** Stops at once (a world change). */
    public void stop() {
        path = null;
        castId = -1;
    }

    /** Whether a cutscene is playing (the camera, hud and controls are its). */
    public boolean active() {
        return path != null;
    }

    /** Whether the player's controls are held (a cutscene plays and is not yet gliding back). */
    public boolean holdsControls() {
        if (path == null || skippedAt >= 0.0f) {
            return false;
        }
        return path.returnShare(ticks()) <= 0.0;
    }

    /** Whether the cutscene is of the player's own cast. */
    public boolean own() {
        return own;
    }

    /** Checks the end conditions; call every client tick. */
    void tick(MinecraftClient client) {
        if (path == null) {
            return;
        }
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !player.isAlive()) {
            stop();
            return;
        }
        if (own && player.hurtTime > 0 && skippedAt < 0.0f) {
            skip();
        }
        if (ticks() >= path.length() || (skippedAt >= 0.0f && VfxDirector.get().now() - skippedAt > SKIP_GLIDE)) {
            stop();
        }
    }

    /**
     * The camera's pose this frame, or null if no cutscene plays.
     *
     * @param normal   where the camera would be without the cutscene (the player's view)
     * @param yaw      the view's yaw without the cutscene
     * @param pitch    the view's pitch without the cutscene
     */
    @Nullable
    public Pose pose(Vec3d normal, float yaw, float pitch) {
        CutscenePath current = path;
        if (current == null) {
            return null;
        }
        float now = VfxDirector.get().now();
        double ticks = ticks();
        CutscenePath.Pose shot = current.at(ticks);
        Vec3d position = new Vec3d(shot.position().x(), shot.position().y(), shot.position().z());
        float shotYaw = shot.yaw();
        float shotPitch = shot.pitch();
        // Away from the player's view: easing in at the start, gliding back at the end or after a skip.
        double away = smooth((now - begun) / EASE_IN);
        away = Math.min(away, 1.0 - current.returnShare(ticks));
        if (skippedAt >= 0.0f) {
            away = Math.min(away, 1.0 - smooth((now - skippedAt) / SKIP_GLIDE));
        }
        if (away <= 0.0) {
            return new Pose(normal, yaw, pitch);
        }
        Vec3d blended = normal.lerp(position, away);
        float blendedYaw = yaw + MathHelper.wrapDegrees(shotYaw - yaw) * (float) away;
        float blendedPitch = MathHelper.lerp((float) away, pitch, shotPitch);
        return new Pose(blended, blendedYaw, blendedPitch);
    }

    private double ticks() {
        return Math.max(0.0, (VfxDirector.get().now() - begun) * 20.0);
    }

    private static double smooth(double share) {
        double clamped = Math.max(0.0, Math.min(1.0, share));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
