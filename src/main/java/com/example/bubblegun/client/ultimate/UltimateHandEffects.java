package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.ultimate.logic.Colors;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * World-space energy around the caster's hands. Positions are calculated from the player's body, not the camera,
 * so the same particles are visible around the actual avatar in third person and never become a second screen-space
 * copy when the view moves behind the player.
 */
@Environment(EnvType.CLIENT)
public final class UltimateHandEffects {

    private static final net.minecraft.util.Identifier CHARGE = BubbleFX.id("ultimate/hand_charge");
    private static int tick;

    private UltimateHandEffects() {
    }

    /** Emits a small, quality-scaled pair of hand effects while any ultimate is being channelled. */
    public static void tick(MinecraftClient client, float now, FxQuality quality) {
        if (client.world == null || client.isPaused() || (++tick & 3) != 0) {
            return;
        }

        for (PlayerEntity caster : client.world.getPlayers()) {
            float charge = UltimateVfx.get().castingPose(caster.getId(), now);
            if (charge <= 0.04f || !caster.isAlive()) {
                continue;
            }

            double yaw = Math.toRadians(caster.getYaw());
            Vec3d forward = new Vec3d(-Math.sin(yaw), 0.0, Math.cos(yaw));
            Vec3d right = new Vec3d(forward.z, 0.0, -forward.x);
            Vec3d body = caster.getPos();
            double height = caster.getHeight() * (0.64 + 0.28 * charge);
            double spread = 0.34 + 0.16 * charge;
            double reach = 0.04 + 0.14 * charge;
            Vec3d centre = body.add(0.0, height, 0.0).add(forward.multiply(reach));

            UltimateKind kind = kindFor(caster.getId(), now);
            int tint = tint(kind);
            float scale = 0.72f + 0.34f * charge;
            float density = quality == FxQuality.LOW ? 0.72f : quality == FxQuality.MEDIUM ? 0.88f : 1.0f;
            FxParams params = FxParams.DEFAULT.withScale(scale).withTint(tint).withDensity(density);

            Vec3d left = centre.subtract(right.multiply(spread));
            Vec3d rightHand = centre.add(right.multiply(spread));
            BubbleFX.spawn(CHARGE, left, params);
            BubbleFX.spawn(CHARGE, rightHand, params);
        }
    }

    private static UltimateKind kindFor(int entityId, float now) {
        UltimateKind selected = null;
        float strength = 0.0f;
        for (UltimateKind kind : UltimateKind.values()) {
            float pose = poseFor(entityId, now, kind);
            if (pose > strength) {
                strength = pose;
                selected = kind;
            }
        }
        return selected;
    }

    private static float poseFor(int entityId, float now, UltimateKind kind) {
        return UltimateVfx.get().castingPose(entityId, now, kind);
    }

    private static int tint(UltimateKind kind) {
        if (kind == null || kind == UltimateKind.BUBBLE_APOCALYPSE || kind == UltimateKind.THOUSAND_GATE) {
            return 0xFFFFFFFF;
        }
        return switch (kind) {
            case ABYSSAL_SINGULARITY -> Colors.LILAC;
            case OCEAN_GOD -> Colors.TURQUOISE;
            case HEAVENS_DROP -> 0xFFFFD45A;
            case ABYSS_HANDS -> Colors.MAGENTA;
            default -> 0xFFFFFFFF;
        };
    }

    /** Resets the emitter clock when the player leaves the world. */
    public static void clear() {
        tick = 0;
    }
}
