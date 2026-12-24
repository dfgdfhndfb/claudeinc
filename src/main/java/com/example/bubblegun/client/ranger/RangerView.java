package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.anim.motion.GunMotion;
import com.example.bubblegun.client.ranger.logic.HoldStyle;
import com.example.bubblegun.client.ranger.logic.RecoilSprings;
import com.example.bubblegun.client.ranger.logic.Smoothed;
import com.example.bubblegun.client.ranger.logic.ZoomMath;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The local player's ranger weapon as seen through their own eyes, stepped once per client tick: how far it is
 * raised to the eye and carried for sprinting, how it lags behind the view's turns (as the bubble gun does,
 * {@link GunMotion.Sway}), how its recoil springs swing, and the view's zoom, kick and mouse slow-down that go with
 * aiming and shooting. Everything here is purely visual: the camera's kick returns by itself and never changes where
 * the player is looking.
 */
@Environment(EnvType.CLIENT)
public final class RangerView {

    /** Ticks to carry the weapon for sprinting, and to bring it back. */
    private static final int SPRINT_TICKS = 5;
    /** A full bow draw zooms the view this much even without aiming (as the game's bow does). */
    private static final float DRAW_ZOOM = 1.12f;
    /** A scope's vignette opens over this many ticks once the weapon is up. */
    private static final int SCOPE_TICKS = 4;
    /** The scope takes over once the weapon is this far up to the eye. */
    private static final float SCOPE_FROM = 0.85f;

    private static final Smoothed AIM = new Smoothed();
    private static final Smoothed SPRINT = new Smoothed();
    private static final Smoothed SCOPE = new Smoothed();
    private static final GunMotion.Sway SWAY = new GunMotion.Sway();
    private static final RecoilSprings RECOIL = new RecoilSprings(RecoilSprings.Feel.of(WeaponCategory.PISTOL));
    @Nullable
    private static RangerHeld.Weapon weapon;
    private static boolean tracking;
    private static float lastYaw;
    private static float lastPitch;
    private static double lastStrafe;

    private RangerView() {
    }

    /** Moves everything on by one tick; called every client tick. */
    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        RangerHeld.Weapon held = player == null ? null : RangerHeld.held(player);
        if (held != weapon) {
            weapon = held;
            AIM.set(0.0f);
            SPRINT.set(0.0f);
            SCOPE.set(0.0f);
            SWAY.reset();
            tracking = false;
            if (held != null) {
                RECOIL.configure(RecoilSprings.Feel.of(held.spec().recoil(), held.entry().category()));
            }
            RECOIL.reset();
        }
        if (player == null || held == null || client.isPaused()) {
            return;
        }
        HoldStyle style = HoldStyle.of(held.entry().category());
        boolean busy = RangerAnimations.action(player, RangerEvent.RELOAD_START, 0.0f) != null
                || RangerAnimations.action(player, RangerEvent.INSPECT, 0.0f) != null;
        boolean aiming = RangerInput.aiming() && !busy && !player.isSprinting();
        AIM.step(aiming ? 1.0f : 0.0f, style.aimTicks());
        SPRINT.step(player.isSprinting() && !aiming ? 1.0f : 0.0f, SPRINT_TICKS);
        SCOPE.step(held.spec().scope().scoped() && AIM.current() >= SCOPE_FROM ? 1.0f : 0.0f, SCOPE_TICKS);
        RECOIL.step();
        stepSway(player);
    }

    private static void stepSway(ClientPlayerEntity player) {
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        float yawRadians = yaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(yawRadians), 0.0, -MathHelper.sin(yawRadians));
        double strafe = player.getVelocity().dotProduct(right);
        if (!tracking) {
            tracking = true;
            lastYaw = yaw;
            lastPitch = pitch;
            lastStrafe = strafe;
        }
        float turn = MathHelper.wrapDegrees(yaw - lastYaw);
        float tilt = pitch - lastPitch;
        float strafeChange = (float) (strafe - lastStrafe);
        lastYaw = yaw;
        lastPitch = pitch;
        lastStrafe = strafe;
        // Aiming steadies the weapon: it sways a third as much.
        float steadiness = 1.0f - 0.66f * AIM.current();
        SWAY.step(turn * steadiness, tilt * steadiness, (float) strafe * steadiness, strafeChange);
    }

    /** Kicks the recoil for a shot of the local player's weapon. */
    public static void kick(RangerHeld.Weapon shot, RangerEvent event, float power) {
        if (shot != weapon) {
            return;
        }
        RangerWeaponSpec spec = shot.spec();
        boolean charged = event == RangerEvent.FIRE_CHARGED || event == RangerEvent.SPECIAL;
        float base = Math.max(1.0e-3f, spec.recoil().pitchKick());
        float strength = charged ? spec.recoil().pitchFor(true, power) / base : 1.0f;
        MinecraftClient client = MinecraftClient.getInstance();
        float sideways = client.world == null ? 0.0f : client.world.getRandom().nextFloat() * 2.0f - 1.0f;
        // Aimed shots kick a little less: the weapon is braced.
        RECOIL.kick(strength * (1.0f - 0.25f * AIM.current()), sideways);
    }

    /** How far the weapon is raised to the eye, 0..1, eased. */
    public static float aim(float tickDelta) {
        return AIM.eased(tickDelta);
    }

    /** How far the weapon is carried for sprinting, 0..1, eased. */
    public static float sprint(float tickDelta) {
        return SPRINT.eased(tickDelta);
    }

    /** How far a scope has taken over the view, 0..1, eased (0 for weapons without a scope). */
    public static float scope(float tickDelta) {
        return SCOPE.eased(tickDelta);
    }

    /** The sway this frame: yaw, pitch, roll, degrees. */
    public static float[] sway(float tickDelta) {
        return new float[] {SWAY.yaw(tickDelta), SWAY.pitch(tickDelta), SWAY.roll(tickDelta)};
    }

    /** The weapon's recoil this frame. */
    public static RecoilSprings.Offset recoil(float tickDelta) {
        return weapon == null ? RecoilSprings.Offset.NONE : RECOIL.weapon(tickDelta);
    }

    /** The weapon the view is set up for, or null. */
    @Nullable
    public static RangerHeld.Weapon weapon() {
        return weapon;
    }

    /**
     * The field of view while aiming (and drawing a bow): magnified by the weapon's aim zoom as it comes up.
     *
     * @param fov the field of view the game worked out, degrees
     */
    public static double adjustFov(double fov, float tickDelta) {
        RangerHeld.Weapon held = weapon;
        if (held == null || !MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) {
            return fov;
        }
        double zoomed = ZoomMath.zoomed(fov, magnification(held), AIM.eased(tickDelta));
        if (held.entry().category() == WeaponCategory.BOW) {
            ClientPlayerEntity player = MinecraftClient.getInstance().player;
            float draw = player == null ? 0.0f : RangerAnimations.chargeProgress(player, tickDelta);
            zoomed = ZoomMath.zoomed(zoomed, DRAW_ZOOM, draw);
        }
        return zoomed;
    }

    /** How much slower the mouse turns the view right now (1: as set). */
    public static float sensitivity() {
        RangerHeld.Weapon held = weapon;
        if (held == null) {
            return 1.0f;
        }
        return ZoomMath.sensitivity(magnification(held), AIM.eased(1.0f));
    }

    /** Turns the view by this frame's recoil kick (after the game's hurt tilt). */
    public static void applyCameraKick(MatrixStack matrices, float tickDelta) {
        if (weapon == null) {
            return;
        }
        float pitch = RECOIL.cameraPitch(tickDelta);
        float yaw = RECOIL.cameraYaw(tickDelta);
        if (pitch != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-pitch));
        }
        if (yaw != 0.0f) {
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        }
    }

    /** Back to rest (joining a world). */
    public static void reset() {
        weapon = null;
        AIM.set(0.0f);
        SPRINT.set(0.0f);
        SCOPE.set(0.0f);
        SWAY.reset();
        RECOIL.reset();
        tracking = false;
    }

    /** How many times the weapon magnifies when fully aimed ({@code aimZoom} is a field of view multiplier). */
    private static float magnification(RangerHeld.Weapon held) {
        float zoom = held.spec().aimZoom();
        return zoom > 0.0f && Float.isFinite(zoom) ? 1.0f / Math.min(1.0f, zoom) : 1.0f;
    }
}
