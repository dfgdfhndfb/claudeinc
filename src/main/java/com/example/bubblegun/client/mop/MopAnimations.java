package com.example.bubblegun.client.mop;

import com.example.bubblegun.ModItems;
import com.example.bubblegun.mop.BubbleMopItem;
import com.example.bubblegun.mop.MopAnimation;
import com.example.bubblegun.mop.MopConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Which mop animation every player is playing on this client, for the first and third person poses, the mop
 * head and the effects. Kept in two tracks: the <i>move</i> (charging, thrust, slam, sweep, strike) and the
 * <i>flash</i> (a hit or critical hit lighting up the mop head), so a hit does not cut a move short.
 * Times are the entity's age in ticks.
 */
@Environment(EnvType.CLIENT)
public final class MopAnimations {

    /** One animation being played. */
    public record Playing(MopAnimation kind, float startAge, float power) {

        /** Ticks since it started. */
        public float elapsed(Entity entity, float tickDelta) {
            return entity.age + tickDelta - startAge;
        }
    }

    /** Held animations give up after this long, in case their end was never heard. */
    private static final int MAX_HELD_TICKS = 1200;
    /** Ticks after the start of a slam before landing ends it without an impact message. */
    private static final int SLAM_GRACE_TICKS = 8;

    private static final Map<Integer, Playing> MOVES = new HashMap<>();
    private static final Map<Integer, Playing> FLASHES = new HashMap<>();

    private MopAnimations() {
    }

    /** Starts an animation for an entity. */
    public static void play(Entity entity, MopAnimation kind, float power) {
        Playing playing = new Playing(kind, entity.age, power);
        if (kind == MopAnimation.HIT || kind == MopAnimation.CRIT) {
            FLASHES.put(entity.getId(), playing);
        } else {
            MOVES.put(entity.getId(), playing);
        }
    }

    /** The move the entity is playing, or {@code null} if none (or it has run out). */
    @Nullable
    public static Playing move(Entity entity, float tickDelta) {
        return current(MOVES, entity, tickDelta);
    }

    /** The flash the entity is playing, or {@code null}. */
    @Nullable
    public static Playing flash(Entity entity, float tickDelta) {
        return current(FLASHES, entity, tickDelta);
    }

    /** The move if it is of the given kind, else {@code null}. */
    @Nullable
    public static Playing move(Entity entity, MopAnimation kind, float tickDelta) {
        Playing playing = move(entity, tickDelta);
        return playing != null && playing.kind() == kind ? playing : null;
    }

    @Nullable
    private static Playing current(Map<Integer, Playing> track, Entity entity, float tickDelta) {
        Playing playing = track.get(entity.getId());
        if (playing == null) {
            return null;
        }
        float elapsed = playing.elapsed(entity, tickDelta);
        int length = playing.kind() == MopAnimation.SWEEP ? Math.round(playing.power()) : playing.kind().ticks();
        boolean over = length >= 0 ? elapsed > length : elapsed > MAX_HELD_TICKS || elapsed < 0;
        // A slam ends on landing; if its impact message got lost, the raised mop comes down anyway.
        if (playing.kind() == MopAnimation.SLAM_RAISE && elapsed > SLAM_GRACE_TICKS && entity.isOnGround()) {
            over = true;
        }
        if (over || !holdsMop(entity)) {
            track.remove(entity.getId());
            return null;
        }
        return playing;
    }

    /** Whether the entity holds a mop in its main hand. */
    public static boolean holdsMop(Entity entity) {
        return entity instanceof LivingEntity living && living.getMainHandStack().isOf(ModItems.BUBBLE_MOP);
    }

    /**
     * Charge 0..1 of a held thrust or strike, as the server counts it: attack speed charges faster.
     *
     * @param minTicks  ticks before charge starts counting
     * @param fullTicks ticks to full charge
     */
    public static float charge(LivingEntity entity, Playing playing, float tickDelta, int minTicks, int fullTicks) {
        double speed = Math.max(0.5, entity.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED)
                / BubbleMopItem.BASE_ATTACK_SPEED);
        double charged = playing.elapsed(entity, tickDelta) * speed;
        return (float) MathHelper.clamp((charged - minTicks) / Math.max(1, fullTicks - minTicks), 0.0, 1.0);
    }

    /** Charge of a thrust being held, or 0. */
    public static float thrustCharge(LivingEntity entity, float tickDelta) {
        Playing playing = move(entity, MopAnimation.THRUST_CHARGE, tickDelta);
        MopConfig config = MopConfig.get();
        return playing == null ? 0.0f
                : charge(entity, playing, tickDelta, config.thrustMinChargeTicks(), config.thrustFullChargeTicks());
    }

    /** Charge of a Soap Strike being held, or a negative value if none. */
    public static float strikeCharge(LivingEntity entity, float tickDelta) {
        Playing playing = move(entity, MopAnimation.STRIKE_CHARGE, tickDelta);
        return playing == null ? -1.0f
                : charge(entity, playing, tickDelta, 0, MopConfig.get().strikeFullChargeTicks());
    }

    /** Forgets everything, e.g. when leaving a world. */
    public static void clear() {
        MOVES.clear();
        FLASHES.clear();
    }
}
