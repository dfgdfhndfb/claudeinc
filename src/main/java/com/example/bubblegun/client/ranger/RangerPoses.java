package com.example.bubblegun.client.ranger;

import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.WeaponCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

/**
 * Third person arm poses of a creature holding a ranger weapon, set after the vanilla poses (and before the player
 * model copies the arms onto its sleeves). At rest the weapon is held at a low ready; it comes up along the line of
 * sight while it is shot, drawn, charged or aimed: a bow drawn with the string hand pulled back to the cheek, a
 * crossbow and the rifles with both hands and the stock at the shoulder, a pistol in one hand (both while aiming).
 * Reloading brings the off hand to the weapon, inspecting turns it over, sprinting carries it low, and each shot
 * kicks the arms up a little, harder for heavier weapons. Mirrored for left-handed holders.
 */
@Environment(EnvType.CLIENT)
public final class RangerPoses {

    private static final float HALF_PI = (float) (Math.PI / 2.0);
    /** Arms at a low ready, radians of pitch (forward and down). */
    private static final float LOW_READY = -0.75f;
    private static final float SPRINT_PITCH = -0.35f;
    /** How far a shot kicks the arms up, radians, by kind of weapon. */
    private static final float PISTOL_KICK = 0.35f;
    private static final float RIFLE_KICK = 0.12f;
    private static final float SNIPER_KICK = 0.4f;
    private static final float CROSSBOW_KICK = 0.25f;
    private static final float BOW_KICK = 0.15f;

    private RangerPoses() {
    }

    /** Applies the pose if the entity holds a ranger weapon in its main hand. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity) {
        RangerHeld.Weapon weapon = RangerHeld.held(entity);
        if (weapon == null) {
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        boolean right = entity.getMainArm() == Arm.RIGHT;
        float side = right ? 1.0f : -1.0f;
        ModelPart main = right ? model.rightArm : model.leftArm;
        ModelPart off = right ? model.leftArm : model.rightArm;
        WeaponCategory category = weapon.entry().category();

        RangerAnimations.Played shot = RangerAnimations.shot(entity, tickDelta);
        RangerAnimations.Played action = RangerAnimations.action(entity, tickDelta);
        boolean charging = RangerAnimations.charge(entity, tickDelta) != null;
        boolean aimingLocally = entity == MinecraftClient.getInstance().player && RangerView.aim(tickDelta) > 0.5f;
        boolean raised = shot != null || charging || aimingLocally;
        float headPitch = model.head.pitch;
        float headYaw = model.head.yaw;

        if (action != null && action.event() == RangerEvent.RELOAD_START) {
            float work = MathHelper.sin(action.progress(entity, tickDelta) * (float) Math.PI * 4.0f) * 0.12f;
            set(main, -0.85f, -0.15f * side, 0.0f);
            set(off, -1.1f + work, 0.65f * side, 0.0f);
            return;
        }
        if (action != null && action.event() == RangerEvent.INSPECT) {
            float turn = MathHelper.sin(action.progress(entity, tickDelta) * (float) Math.PI);
            set(main, -1.0f - 0.2f * turn, (-0.1f + 0.45f * turn) * side, 0.0f);
            set(off, -0.9f, 0.5f * turn * side, 0.0f);
            return;
        }
        if (!raised) {
            boolean sprinting = entity.isSprinting();
            float pitch = sprinting ? SPRINT_PITCH : LOW_READY;
            set(main, pitch, -0.1f * side, 0.0f);
            if (category != WeaponCategory.PISTOL) {
                set(off, pitch - 0.2f, 0.55f * side, 0.0f);
            }
            return;
        }
        float kick = shot == null ? 0.0f : kick(category) * (1.0f - shot.progress(entity, tickDelta)) * (1.0f
                - shot.progress(entity, tickDelta));
        float aimPitch = -HALF_PI + headPitch - kick;
        switch (category) {
            case BOW -> {
                // The bow arm straight out along the sight, the string hand drawn back to the cheek.
                float draw = RangerAnimations.chargeProgress(entity, tickDelta);
                set(main, aimPitch, (-0.1f + headYaw * side) * side, 0.0f);
                set(off, aimPitch, (0.1f + 0.35f * draw + headYaw * side) * side, 0.0f);
            }
            case PISTOL -> {
                set(main, aimPitch, (-0.05f + headYaw * side) * side, 0.0f);
                if (aimingLocally || charging) {
                    set(off, aimPitch + 0.05f, (0.35f + headYaw * side) * side, 0.0f);
                }
            }
            case CROSSBOW, RIFLE, SNIPER -> {
                // Stock at the shoulder: the trigger hand pulled in, the off hand reaching to the fore-end.
                set(main, aimPitch + 0.1f, (-0.3f + headYaw * side) * side, 0.0f);
                set(off, aimPitch + 0.05f, (0.45f + headYaw * side) * side, 0.0f);
            }
        }
    }

    private static float kick(WeaponCategory category) {
        return switch (category) {
            case BOW -> BOW_KICK;
            case CROSSBOW -> CROSSBOW_KICK;
            case PISTOL -> PISTOL_KICK;
            case RIFLE -> RIFLE_KICK;
            case SNIPER -> SNIPER_KICK;
        };
    }

    private static void set(ModelPart arm, float pitch, float yaw, float roll) {
        arm.pitch = pitch;
        arm.yaw = yaw;
        arm.roll = roll;
    }
}
