package com.example.bubblegun.ranger.special;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.core.VirtualFlight;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Infinity Bubble: a small core gathers rings before the gun, flies out bending space round it, and where it stops
 * (a foe, a wall, or the end of its range) it opens: everything nearby is drawn to its centre and worn down, then it
 * collapses with a heavy blow and throws everything back out. Big bodies are drawn in far less.
 */
public final class InfinityBubble extends ActiveSpecial {

    private static final int FORM_TICKS = 16;
    private static final double SPEED = 1.4;
    private static final double RANGE = 40.0;
    private static final double CORE_RADIUS = 0.6;
    private static final float CONTACT_SHARE = 0.4f;
    private static final double PULL_RADIUS = 9.0;
    private static final int PULL_TICKS = 50;
    private static final double PULL_STRENGTH = 0.14;
    /** Big bodies (bosses, anything this many blocks across) are drawn this much as hard. */
    private static final double BIG_BODY = 2.5;
    private static final double BIG_PULL = 0.25;
    private static final int GRIND_EVERY = 10;
    private static final float GRIND_SHARE = 0.12f;
    private static final double COLLAPSE_RADIUS = 4.5;
    private static final float COLLAPSE_SHARE = 2.0f;
    private static final float THROW = 1.6f;
    private static final int AFTER_TICKS = 20;

    private static final int STRIKE_CONTACT = 1;
    private static final int STRIKE_GRIND = 100;
    private static final int STRIKE_COLLAPSE = 200;
    private static final int STRIKE_THROW = 201;

    @Nullable
    private VirtualFlight flight;
    @Nullable
    private Vec3d centre;
    private int openedAt = -1;

    /** An Infinity Bubble. */
    public InfinityBubble(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                          ProjectileTraits traits, long seed) {
        super(owner, SpecialKind.INFINITY_BUBBLE, attackId, damage, weaponId, traits, seed);
    }

    @Override
    protected int maxTicks() {
        return FORM_TICKS + (int) Math.ceil(RANGE / SPEED) + PULL_TICKS + AFTER_TICKS + 20;
    }

    @Override
    protected void begin() {
        send(SpecialStage.BEGIN, owner.getEyePos(), owner.getRotationVec(1.0f), 0, seed);
    }

    @Override
    protected boolean step() {
        if (centre == null && flight == null) {
            if (age >= FORM_TICKS) {
                Vec3d look = owner.getRotationVec(1.0f);
                Vec3d start = owner.getEyePos().add(look.multiply(1.4));
                Vec3d velocity = look.multiply(SPEED);
                flight = new VirtualFlight(point(start), point(velocity), 0.0);
                send(SpecialStage.LAUNCH, start, velocity, 0, (float) RANGE);
            }
            return false;
        }
        if (centre == null) {
            VirtualFlight core = flight;
            if (core == null) {
                return true;
            }
            Collision collision = fly(core, CORE_RADIUS);
            if (collision != null) {
                if (collision.entity() != null) {
                    strike(STRIKE_CONTACT, collision.entity(), CONTACT_SHARE, collision.at(), true);
                }
                open(collision.at(), collision.entity());
            } else if (core.travelled() >= RANGE) {
                open(vec(core.position()), null);
            }
            return false;
        }
        return draw(centre, age - openedAt);
    }

    private void open(Vec3d at, @Nullable LivingEntity entity) {
        centre = at;
        openedAt = age;
        flight = null;
        send(SpecialStage.IMPACT, at, Vec3d.ZERO, 0, size(entity));
        send(SpecialStage.PULL, at, Vec3d.ZERO, 0, (float) PULL_RADIUS);
    }

    /** The pull, then the collapse; true when it is over. */
    private boolean draw(Vec3d at, int since) {
        if (since < PULL_TICKS) {
            for (LivingEntity target : RangerHits.around(world, owner, at, PULL_RADIUS)) {
                RangerHits.pull(target, at, PULL_STRENGTH * (big(target) ? BIG_PULL : 1.0));
                if (since % GRIND_EVERY == 0) {
                    strike(STRIKE_GRIND + since / GRIND_EVERY, target, GRIND_SHARE, at, false);
                }
            }
            return false;
        }
        if (since == PULL_TICKS) {
            send(SpecialStage.COLLAPSE, at, Vec3d.ZERO, 0, (float) PULL_RADIUS);
            area(STRIKE_COLLAPSE, at, COLLAPSE_RADIUS, COLLAPSE_SHARE);
            for (LivingEntity target : RangerHits.around(world, owner, at, PULL_RADIUS)) {
                if (ledger.first(STRIKE_THROW, target.getId())) {
                    RangerHits.knockAway(target, at, big(target) ? THROW * (float) BIG_PULL : THROW);
                }
            }
        }
        return since >= PULL_TICKS + AFTER_TICKS;
    }

    private static boolean big(LivingEntity target) {
        return target instanceof EnderDragonEntity || target instanceof WitherEntity
                || Math.max(target.getWidth(), target.getHeight()) >= BIG_BODY;
    }
}
