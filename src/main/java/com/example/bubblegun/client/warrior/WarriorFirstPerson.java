package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A warrior weapon in first person, replacing the vanilla hand animations: held low at the side, reaching forward,
 * so big blades never cover the view at rest; every move is keyframed in the weapon's {@link WeaponMotion} and
 * every switch between moves is smoothed, so the weapon never jumps. A paired weapon's second half is drawn in the
 * other hand from the same pose (the game draws the main hand first).
 */
@Environment(EnvType.CLIENT)
public final class WarriorFirstPerson {

    private static final float SIDE_X = 0.56f;
    private static final float LOW_Y = -0.52f;
    private static final float FORWARD_Z = -0.72f;
    private static final float PIXEL = 1.0f / 16.0f;

    private static final Map<AbstractClientPlayerEntity, WarriorPoses.View> VIEWS = new WeakHashMap<>();
    /** A grip drawn longer ago than this is no longer where the weapon is. */
    private static final long GRIP_STALE_NANOS = 250_000_000L;
    /** The hand projection's fixed field of view (the game draws held items at 70 degrees whatever the setting). */
    private static final double HAND_FOV_DEGREES = 70.0;

    /** Where the local player's main-hand weapon grip was last drawn: grip space to view space. */
    private static final Matrix4f MAIN_GRIP = new Matrix4f();
    private static long mainGripNanos;

    private WarriorFirstPerson() {
    }

    /**
     * Draws a warrior weapon in first person for one hand; for the off hand of a paired weapon held in the main
     * hand, pass the main hand's weapon.
     */
    public static void render(HeldItemRenderer renderer, AbstractClientPlayerEntity player, float tickDelta,
                              Hand hand, ItemStack item, float equipProgress, MatrixStack matrices,
                              VertexConsumerProvider consumers, int light) {
        boolean rightArm = (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
        float side = rightArm ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * SIDE_X, LOW_Y - equipProgress * 0.6f, FORWARD_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 7.0f));
        if (item.getItem() instanceof WarriorWeaponItem weapon) {
            if (hand == Hand.MAIN_HAND) {
                place(matrices, animate(player, weapon, tickDelta), WeaponMotion.FIRST_PERSON.part("item"), side);
            } else if (weapon.spec().paired()) {
                WarriorPoses.View view = VIEWS.get(player);
                if (view != null && view.weapon == weapon) {
                    place(matrices, view.last, WeaponMotion.FIRST_PERSON.part("off_item"), side);
                }
            }
            // Big weapons are drawn smaller in first person, about the grip, so they frame the view.
            float scale = WeaponMotions.of(weapon).firstPersonScale();
            matrices.scale(scale, scale, scale);
            if (hand == Hand.MAIN_HAND && player == MinecraftClient.getInstance().player) {
                MAIN_GRIP.set(matrices.peek().getPositionMatrix());
                mainGripNanos = System.nanoTime();
            }
        }
        renderer.renderItem(player, item, rightArm ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                : ModelTransformationMode.FIRST_PERSON_LEFT_HAND, !rightArm, matrices, consumers, light);
        matrices.pop();
    }

    /**
     * Where a point of the local player's main-hand weapon is in the world, as it was last drawn in first person,
     * so things attached to it (a chain) start where the weapon is seen. The held weapon is drawn with its own
     * fixed field of view, so the point is moved to where it shows up on screen in the world's view.
     *
     * @param gripPoint the point in the weapon's model space (blocks; the grip at the origin)
     * @return the point in the world, or {@code null} if the weapon has not been drawn in first person just now
     */
    @Nullable
    public static Vec3d mainHandPoint(Vector3f gripPoint, Camera camera) {
        if (System.nanoTime() - mainGripNanos > GRIP_STALE_NANOS) {
            return null;
        }
        Vector3f view = MAIN_GRIP.transformPosition(new Vector3f(gripPoint));
        MinecraftClient client = MinecraftClient.getInstance();
        double worldFov = client.options.getFov().getValue();
        float stretch = (float) (Math.tan(Math.toRadians(worldFov) / 2.0)
                / Math.tan(Math.toRadians(HAND_FOV_DEGREES) / 2.0));
        view.mul(stretch, stretch, 1.0f);
        camera.getRotation().transform(view);
        return camera.getPos().add(view.x, view.y, view.z);
    }

    /** This frame's first person pose of the player's weapon. */
    private static Pose animate(AbstractClientPlayerEntity player, WarriorWeaponItem weapon, float tickDelta) {
        WarriorPoses.View view = VIEWS.get(player);
        if (view == null || view.weapon != weapon) {
            view = new WarriorPoses.View(WeaponMotion.FIRST_PERSON, weapon);
            VIEWS.put(player, view);
        }
        WeaponMotion motion = WeaponMotions.of(weapon);
        WeaponMotion.Input input = WarriorPoses.input(player, weapon, tickDelta, player.limbAnimator.getPos(tickDelta),
                player.limbAnimator.getSpeed(tickDelta));
        motion.firstPerson(input, view.target);
        view.last = view.inertializer.update(motion.stateKey(input), view.target, input.time(),
                motion.blendTicks(input));
        return view.last;
    }

    /** Moves the weapon of one hand to its part of the pose (mirrored for the left hand). */
    private static void place(MatrixStack matrices, Pose pose, int part, float side) {
        matrices.translate(side * pose.get(part, Channel.X) * PIXEL, pose.get(part, Channel.Y) * PIXEL,
                pose.get(part, Channel.Z) * PIXEL);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(side * pose.get(part, Channel.YAW)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(pose.get(part, Channel.PITCH)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(side * pose.get(part, Channel.ROLL)));
    }
}
