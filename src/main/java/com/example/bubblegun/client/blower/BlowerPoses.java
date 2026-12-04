package com.example.bubblegun.client.blower;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Inertializer;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.BlowerMotion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Third person pose while blowing a bubble ({@link BlowerMotion}): the blowing arm comes up in front of the chin,
 * following where the head looks, so the blower sits at the mouth and stays visible below the bubble. Raising and
 * lowering the arm are smoothed instead of snapping.
 */
@Environment(EnvType.CLIENT)
public final class BlowerPoses {

    /** Smoothing state of one holder. */
    private record State(Inertializer inertializer, Pose target) {
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final int ARM = BlowerMotion.THIRD_PERSON.part("arm");

    private BlowerPoses() {
    }

    /** Applies the pose to the arm holding a bubble blower, if any. */
    public static void apply(BipedEntityModel<?> model, LivingEntity entity) {
        Hand hand = blowerHand(entity);
        if (hand == null) {
            STATES.remove(entity);
            return;
        }
        float tickDelta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(true);
        boolean rightArm = (hand == Hand.MAIN_HAND) == (entity.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        ModelPart arm = rightArm ? model.rightArm : model.leftArm;
        boolean blowing = entity.isUsingItem() && entity.getActiveHand() == hand;
        float held = blowing ? entity.getItemUseTime() + tickDelta : 0.0f;
        // The motion is made for the right arm: mirror what goes in and what comes out for the left one.
        BlowerMotion.Input input = new BlowerMotion.Input(blowing, held, 0.0f, entity.age + tickDelta,
                model.head.pitch, model.head.yaw * side, arm.pitch, arm.yaw * side, arm.roll * side);
        State state = STATES.computeIfAbsent(entity,
                ignored -> new State(new Inertializer(BlowerMotion.THIRD_PERSON), new Pose(BlowerMotion.THIRD_PERSON)));
        BlowerMotion.thirdPerson(input, state.target());
        Pose pose = state.inertializer().update(blowing, state.target(), input.time(), BlowerMotion.BLEND_TICKS);
        arm.pitch = pose.get(ARM, Channel.PITCH);
        arm.yaw = pose.get(ARM, Channel.YAW) * side;
        arm.roll = pose.get(ARM, Channel.ROLL) * side;
    }

    /** The hand holding a bubble blower (the main hand first), or {@code null}. */
    @Nullable
    private static Hand blowerHand(LivingEntity entity) {
        if (isBlower(entity.getMainHandStack())) {
            return Hand.MAIN_HAND;
        }
        return isBlower(entity.getOffHandStack()) ? Hand.OFF_HAND : null;
    }

    private static boolean isBlower(ItemStack stack) {
        return stack.isOf(ModItems.BUBBLE_BLOWER);
    }
}
