package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.VirtualFlight;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

/**
 * Purple Collapse: a blue core that draws in and a red core that pushes out form apart and circle the shooter,
 * close in, and meet in a white flash; the third energy they make leaves as a very fast streak that passes through
 * every foe in its way (each once) and stops at the first wall, where it bursts in a wide wave.
 */
public final class PurpleCollapse extends ActiveSpecial {

    /** The cores circle the shooter for this long, then meet. */
    public static final int ORBIT_TICKS = 30;
    private static final int MERGE_TICKS = 6;
    private static final double SPEED = 4.5;
    private static final double RANGE = 80.0;
    private static final double STREAK_RADIUS = 1.4;
    private static final float STREAK_SHARE = 2.2f;
    private static final double WAVE_RADIUS = 6.0;
    private static final float WAVE_SHARE = 1.2f;
    private static final float WAVE_PUSH = 1.2f;
    private static final int WAVE_DELAY = 2;
    private static final int AFTER_TICKS = 30;

    private static final int STRIKE_STREAK = 300;
    private static final int STRIKE_WAVE = 301;

    @Nullable
    private VirtualFlight streak;
    @Nullable
    private Vec3d end;
    private int endedAt = -1;

    /** A Purple Collapse. */
    public PurpleCollapse(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                          ProjectileTraits traits, long seed) {
        super(owner, SpecialKind.PURPLE_COLLAPSE, attackId, damage, weaponId, traits, seed);
    }

    @Override
    protected int maxTicks() {
        return ORBIT_TICKS + MERGE_TICKS + (int) Math.ceil(RANGE / SPEED) + WAVE_DELAY + AFTER_TICKS + 20;
    }

    @Override
    protected void begin() {
        send(SpecialStage.BEGIN, owner.getEyePos(), owner.getRotationVec(1.0f), 0, seed);
    }

    @Override
    protected boolean step() {
        if (age == ORBIT_TICKS) {
            Vec3d look = owner.getRotationVec(1.0f);
            send(SpecialStage.MERGE, owner.getEyePos().add(look.multiply(1.6)).add(0.0, 0.3, 0.0), look, 0, 0.0f);
        }
        if (age < ORBIT_TICKS + MERGE_TICKS) {
            return false;
        }
        if (streak == null && end == null) {
            Vec3d look = owner.getRotationVec(1.0f);
            Vec3d start = owner.getEyePos().add(look.multiply(1.6));
            Vec3d velocity = look.multiply(SPEED);
            streak = new VirtualFlight(point(start), point(velocity), 0.0);
            send(SpecialStage.LAUNCH, start, velocity, 0, (float) RANGE);
            return false;
        }
        if (end == null) {
            advance();
            return false;
        }
        int since = age - endedAt;
        if (since == WAVE_DELAY) {
            send(SpecialStage.WAVE, end, Vec3d.ZERO, 0, (float) WAVE_RADIUS);
            for (LivingEntity target : RangerHits.around(world, owner, end, WAVE_RADIUS)) {
                if (strike(STRIKE_WAVE, target, WAVE_SHARE, end, false)) {
                    RangerHits.knockAway(target, end, WAVE_PUSH);
                }
            }
        }
        return since >= WAVE_DELAY + AFTER_TICKS;
    }

    /** One tick of the streak: through every foe on its way, stopping at a wall or at its range. */
    private void advance() {
        VirtualFlight flight = streak;
        if (flight == null) {
            return;
        }
        Vec3d from = vec(flight.position());
        flight.advance();
        Vec3d to = vec(flight.position());
        BlockHitResult block = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner));
        Vec3d reach = block.getType() == HitResult.Type.MISS ? to : block.getPos();
        for (LivingEntity target : passedThrough(from, reach, STREAK_RADIUS)) {
            strike(STRIKE_STREAK, target, STREAK_SHARE, from, true);
        }
        if (block.getType() != HitResult.Type.MISS || flight.travelled() >= RANGE) {
            end = reach;
            endedAt = age;
            streak = null;
            send(SpecialStage.IMPACT, reach, Vec3d.ZERO, 0, 0.0f);
        }
    }
}
