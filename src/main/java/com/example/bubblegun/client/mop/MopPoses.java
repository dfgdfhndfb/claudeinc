package com.example.bubblegun.client.mop;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Inertializer;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.motion.MopMotion;
import com.example.bubblegun.mop.MopAnimation;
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
 * Third person poses of a creature holding the mop, set after the vanilla arm poses. The motion itself is in
 * {@link MopMotion}; this class feeds it the creature's state, smooths every switch between moves with an
 * {@link Inertializer} and puts the result on the arms and body (mirrored for left-handed holders).
 */
@Environment(EnvType.CLIENT)
public final class MopPoses {

    /** Swing progress dropping by more than this means a new swing started. */
    private static final float NEW_SWING_DROP = 0.05f;

    /** Animation state of one holder in one view (third or first person). */
    static final class View {

        final Inertializer inertializer;
        final Pose target;
        private float lastSwing;
        private int swingCount;
        private float grip;

        View(Rig rig) {
            this.inertializer = new Inertializer(rig);
            this.target = new Pose(rig);
        }

        /** Counts swings: a drop in progress means the hand started swinging again. */
        int countSwing(float swing) {
            if (swing > 0.0f && (lastSwing <= 0.0f || swing < lastSwing - NEW_SWING_DROP)) {
                swingCount++;
            }
            lastSwing = swing;
            return swingCount;
        }
    }

    private static final Map<LivingEntity, View> VIEWS = new WeakHashMap<>();

    private MopPoses() {
    }

    /** Applies the mop pose if the entity holds the mop in its main hand. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity, float limbAngle, float limbDistance) {
        if (!MopAnimations.holdsMop(entity)) {
            VIEWS.remove(entity);
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        View view = VIEWS.computeIfAbsent(entity, ignored -> new View(MopMotion.THIRD_PERSON));
        float swing = entity.getHandSwingProgress(tickDelta);
        MopMotion.Input input = input(entity, tickDelta, limbAngle, limbDistance, swing, view.countSwing(swing));
        MopMotion.thirdPerson(input, view.target);
        Pose pose = view.inertializer.update(MopMotion.stateKey(input), view.target, input.time(),
                MopMotion.blendTicks(input));

        boolean right = entity.getMainArm() == Arm.RIGHT;
        float side = right ? 1.0f : -1.0f;
        place(right ? model.rightArm : model.leftArm, pose, MopMotion.THIRD_PERSON.part("main_arm"), side);
        place(right ? model.leftArm : model.rightArm, pose, MopMotion.THIRD_PERSON.part("support_arm"), side);
        model.body.yaw = pose.get(MopMotion.THIRD_PERSON.part("body"), Channel.YAW) * side;
        view.grip = MopMotion.gripAngle(pose);
    }

    /**
     * How far the mop turns in the holder's fist this frame (see {@link MopMotion#gripAngle}), or 0 if the
     * holder has not been posed (then the mop sits in the hand as the item model places it).
     */
    public static float gripAngle(LivingEntity holder) {
        View view = VIEWS.get(holder);
        return view == null ? 0.0f : view.grip;
    }

    /** Spin of the whole body around its vertical axis during a Bubble Sweep, in radians (0 otherwise). */
    public static float spinAngle(LivingEntity entity, float tickDelta) {
        MopAnimations.Playing move = MopAnimations.move(entity, MopAnimation.SWEEP, tickDelta);
        if (move == null) {
            return 0.0f;
        }
        return MopMotion.sweepSpin(input(entity, tickDelta, 0.0f, 0.0f, 0.0f, 0));
    }

    /** The motion input for a holder at this frame. */
    static MopMotion.Input input(LivingEntity entity, float tickDelta, float limbAngle, float limbDistance,
                                 float swing, int swingCount) {
        MopAnimations.Playing move = MopAnimations.move(entity, tickDelta);
        MopAnimations.Playing flash = MopAnimations.flash(entity, tickDelta);
        float kick = flash == null ? 0.0f : 1.0f - flash.elapsed(entity, tickDelta) / flash.kind().ticks();
        return new MopMotion.Input(
                move == null ? null : move.kind(),
                move == null ? 0.0f : move.startAge(),
                move == null ? 0.0f : move.elapsed(entity, tickDelta),
                move == null ? 0.0f : move.power(),
                MopAnimations.thrustCharge(entity, tickDelta),
                Math.max(0.0f, MopAnimations.strikeCharge(entity, tickDelta)),
                entity.isSprinting(), limbAngle, limbDistance, swing, swingCount, kick, entity.age + tickDelta);
    }

    private static void place(ModelPart arm, Pose pose, int part, float side) {
        arm.pitch = pose.get(part, Channel.PITCH);
        arm.yaw = pose.get(part, Channel.YAW) * side;
        arm.roll = pose.get(part, Channel.ROLL) * side;
        arm.pivotZ += pose.get(part, Channel.Z);
    }
}
