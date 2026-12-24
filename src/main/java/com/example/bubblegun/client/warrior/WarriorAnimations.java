package com.example.bubblegun.client.warrior;

import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Which warrior move every player is playing on this client, for the poses, the weapon models and the effects.
 * Kept in two tracks: the <i>move</i> and the <i>flash</i> (a hit or critical hit kicking the weapon), so a hit
 * does not cut a move short. Times are the entity's age in ticks; a move's length comes from the held weapon.
 */
@Environment(EnvType.CLIENT)
public final class WarriorAnimations {

    /** One move being played. */
    public record Playing(WarriorMove move, float startAge, float power) {

        /** Ticks since it started. */
        public float elapsed(Entity entity, float tickDelta) {
            return entity.age + tickDelta - startAge;
        }
    }

    /** Held moves give up after this long, in case their end was never heard. */
    private static final int MAX_HELD_TICKS = 1200;
    private static final int PARRY_TICKS = 10;
    private static final int CANCEL_TICKS = 6;
    private static final int HIT_TICKS = 6;
    private static final int CRIT_TICKS = 10;

    private static final Map<Integer, Playing> MOVES = new HashMap<>();
    private static final Map<Integer, Playing> FLASHES = new HashMap<>();

    private WarriorAnimations() {
    }

    /** Starts a move for an entity. */
    public static void play(Entity entity, WarriorMove move, float power) {
        Playing playing = new Playing(move, entity.age, power);
        (move.flash() ? FLASHES : MOVES).put(entity.getId(), playing);
    }

    /**
     * Starts a move for an entity part-way through, as if it had begun {@code elapsedTicks} ago: joins a move at a
     * moment a message names (an impact heard without its start).
     */
    public static void playFrom(Entity entity, WarriorMove move, float power, float elapsedTicks) {
        float skipped = Float.isFinite(elapsedTicks) ? Math.max(0.0f, elapsedTicks) : 0.0f;
        Playing playing = new Playing(move, entity.age - skipped, power);
        (move.flash() ? FLASHES : MOVES).put(entity.getId(), playing);
    }

    /** The move the entity is playing, or {@code null} if none (or it has run out). */
    @Nullable
    public static Playing move(LivingEntity entity, float tickDelta) {
        return current(MOVES, entity, tickDelta);
    }

    /** The flash the entity is playing, or {@code null}. */
    @Nullable
    public static Playing flash(LivingEntity entity, float tickDelta) {
        return current(FLASHES, entity, tickDelta);
    }

    /** The move if it is this one, else {@code null}. */
    @Nullable
    public static Playing move(LivingEntity entity, WarriorMove move, float tickDelta) {
        Playing playing = move(entity, tickDelta);
        return playing != null && playing.move() == move ? playing : null;
    }

    @Nullable
    private static Playing current(Map<Integer, Playing> track, LivingEntity entity, float tickDelta) {
        Playing playing = track.get(entity.getId());
        if (playing == null) {
            return null;
        }
        WarriorWeaponItem weapon = held(entity);
        float elapsed = playing.elapsed(entity, tickDelta);
        boolean over = weapon == null || elapsed < 0.0f
                || elapsed > (playing.move().held() ? MAX_HELD_TICKS : length(weapon.spec(), playing.move()));
        if (over) {
            track.remove(entity.getId());
            return null;
        }
        return playing;
    }

    /** How long a timed move lasts with a weapon, in ticks. */
    public static float length(WarriorWeaponSpec spec, WarriorMove move) {
        WarriorWeaponSpec.MoveTiming timing = spec.timing(move);
        if (timing != null) {
            return timing.duration();
        }
        return switch (move) {
            case PARRY -> PARRY_TICKS;
            case HIT -> HIT_TICKS;
            case CRIT -> CRIT_TICKS;
            default -> CANCEL_TICKS;
        };
    }

    /** The warrior weapon the entity holds in its main hand, or {@code null}. */
    @Nullable
    public static WarriorWeaponItem held(Entity entity) {
        return entity instanceof LivingEntity living && living.getMainHandStack().getItem() instanceof
                WarriorWeaponItem weapon ? weapon : null;
    }

    /** Charge 0..1 of a heavy attack the entity is holding, or 0. */
    public static float charge(LivingEntity entity, float tickDelta) {
        WarriorWeaponItem weapon = held(entity);
        Playing playing = move(entity, WarriorMove.CHARGE, tickDelta);
        if (weapon == null || playing == null || weapon.spec().chargeFullTicks() <= 0) {
            return 0.0f;
        }
        return MathHelper.clamp(playing.elapsed(entity, tickDelta) / weapon.spec().chargeFullTicks(), 0.0f, 1.0f);
    }

    /** Whether the entity is charging a heavy attack. */
    public static boolean charging(LivingEntity entity, float tickDelta) {
        return move(entity, WarriorMove.CHARGE, tickDelta) != null;
    }

    /** Forgets everything, e.g. when leaving a world. */
    public static void clear() {
        MOVES.clear();
        FLASHES.clear();
    }
}
