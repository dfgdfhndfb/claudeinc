package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Inertializer;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.motion.warrior.WeaponKinematics;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Third person poses of a creature holding a warrior weapon, set after the vanilla arm poses. The motion itself is
 * the weapon's {@link WeaponMotion}; this class feeds it the creature's state, smooths every switch between moves
 * with an {@link Inertializer} and puts the result on the arms and body (mirrored for left-handed holders).
 */
@Environment(EnvType.CLIENT)
public final class WarriorPoses {

    /** Animation state of one holder in one view. */
    static final class View {

        final Inertializer inertializer;
        final Pose target;
        WarriorWeaponItem weapon;
        float gripPitch;
        float gripYaw;
        float gripRoll;
        float offGripPitch;
        float offGripYaw;
        float offGripRoll;
        /** The pose of the last frame, for the off hand drawn after the main hand (first person). */
        Pose last;

        View(Rig rig, WarriorWeaponItem weapon) {
            this.inertializer = new Inertializer(rig);
            this.target = new Pose(rig);
            this.weapon = weapon;
            this.last = this.target;
        }
    }

    private static final Map<LivingEntity, View> VIEWS = new WeakHashMap<>();

    private WarriorPoses() {
    }

    /** Applies the weapon pose if the entity holds a warrior weapon in its main hand. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity, float limbAngle, float limbDistance) {
        WarriorWeaponItem weapon = WarriorAnimations.held(entity);
        if (weapon == null) {
            VIEWS.remove(entity);
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        View view = VIEWS.get(entity);
        if (view == null || view.weapon != weapon) {
            view = new View(WeaponMotion.THIRD_PERSON, weapon);
            VIEWS.put(entity, view);
        }
        WeaponMotion motion = WeaponMotions.of(weapon);
        WeaponMotion.Input input = input(entity, weapon, tickDelta, limbAngle, limbDistance);
        motion.thirdPerson(input, view.target);
        Pose pose = view.inertializer.update(motion.stateKey(input), view.target, input.time(),
                motion.blendTicks(input));

        boolean right = entity.getMainArm() == Arm.RIGHT;
        float side = right ? 1.0f : -1.0f;
        Rig rig = WeaponMotion.THIRD_PERSON;
        place(right ? model.rightArm : model.leftArm, pose, true, side);
        place(right ? model.leftArm : model.rightArm, pose, false, side);
        model.body.yaw = pose.get(rig.part("body"), Channel.YAW) * side;
        int grip = rig.part("item");
        view.gripPitch = motion.gripPitch(pose);
        view.gripYaw = pose.get(grip, Channel.YAW) * side;
        view.gripRoll = pose.get(grip, Channel.ROLL) * side;
        int offGrip = rig.part("off_item");
        view.offGripPitch = motion.offGripPitch(pose);
        view.offGripYaw = pose.get(offGrip, Channel.YAW) * side;
        view.offGripRoll = pose.get(offGrip, Channel.ROLL) * side;
    }

    /**
     * How the weapon turns in the holder's fist this frame: pitch, yaw, roll (radians); zeros if not posed.
     *
     * @param off whether this is a paired weapon's second half, in the off hand
     */
    public static float[] grip(LivingEntity holder, boolean off) {
        View view = VIEWS.get(holder);
        if (view == null) {
            return new float[3];
        }
        return off ? new float[] {view.offGripPitch, view.offGripYaw, view.offGripRoll}
                : new float[] {view.gripPitch, view.gripYaw, view.gripRoll};
    }

    /** Spin of the whole body around its vertical axis during a spinning move, in radians (0 otherwise). */
    public static float spinAngle(LivingEntity entity, float tickDelta) {
        WarriorWeaponItem weapon = WarriorAnimations.held(entity);
        if (weapon == null || WarriorAnimations.move(entity, tickDelta) == null) {
            return 0.0f;
        }
        return WeaponMotions.of(weapon).bodySpin(input(entity, weapon, tickDelta, 0.0f, 0.0f));
    }

    /** The motion input for a holder at this frame. */
    static WeaponMotion.Input input(LivingEntity entity, WarriorWeaponItem weapon, float tickDelta, float limbAngle,
                                    float limbDistance) {
        WarriorAnimations.Playing move = WarriorAnimations.move(entity, tickDelta);
        WarriorAnimations.Playing flash = WarriorAnimations.flash(entity, tickDelta);
        float kick = 0.0f;
        boolean crit = false;
        if (flash != null) {
            kick = 1.0f - flash.elapsed(entity, tickDelta) / WarriorAnimations.length(weapon.spec(), flash.move());
            crit = flash.move() == WarriorMove.CRIT;
        }
        return new WeaponMotion.Input(
                move == null ? null : move.move(),
                move == null ? 0.0f : move.startAge(),
                move == null ? 0.0f : move.elapsed(entity, tickDelta),
                move == null ? 1.0f : WarriorAnimations.length(weapon.spec(), move.move()),
                move == null ? 0.0f : move.power(),
                WarriorAnimations.charge(entity, tickDelta),
                entity.isSprinting(), limbAngle, limbDistance, Math.max(0.0f, kick), crit,
                entity.age + tickDelta);
    }

    /**
     * Puts an arm in its pose, its shoulder carried round with the body's twist ({@link WeaponKinematics#shoulder})
     * so a turning torso takes its arms with it.
     *
     * @param main whether it is the arm holding the weapon
     */
    private static void place(ModelPart arm, Pose pose, boolean main, float side) {
        int part = WeaponMotion.THIRD_PERSON.part(main ? "main_arm" : "support_arm");
        double[] shoulder = WeaponKinematics.shoulder(pose, main);
        arm.pitch = pose.get(part, Channel.PITCH);
        arm.yaw = pose.get(part, Channel.YAW) * side;
        arm.roll = pose.get(part, Channel.ROLL) * side;
        arm.pivotX = (float) shoulder[0] * side;
        arm.pivotZ = (float) shoulder[2];
    }
}
