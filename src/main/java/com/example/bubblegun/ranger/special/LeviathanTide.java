package com.example.bubblegun.ranger.special;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.LeviathanPath;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SpecialStage;
import com.example.bubblegun.ranger.entity.LeviathanEntity;
import com.example.bubblegun.summoner.whip.WhipTargets;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * LEVIATHAN TIDE, the Divine Tidebreaker's special, used at full draw: the bow's core opens and a sea dragon of
 * dense water forms out of it ({@link LeviathanEntity}), swims along the shooter's aim (steering a little after it)
 * through every foe in its way, each struck once with a local burst of water, up to {@link #MAX_STRUCK}. At the end
 * of its run (its range, or a wall) it opens its jaws and breathes a cone of water, then its body breaks into huge
 * bubbles that burst one after another from head to tail and leave foam behind.
 *
 * <p>Stages sent ({@code special/leviathan_tide}): {@code BEGIN} (muzzle, aim, 0, seed), {@code EMERGE} (head,
 * velocity, the entity's id, range), {@code IMPACT} per foe passed (where, its number, the body's size),
 * {@code BREATH} (mouth, axis × reach, 0, half-angle), {@code BURST} per bubble (where, its number, radius),
 * {@code WAVE} once the foam has settled (the body's middle, the foam's radius), {@code END}. Bosses take
 * {@link #BOSS_SHARE} of every blow and are never pushed.
 */
public final class LeviathanTide extends ActiveSpecial {

    /**
     * How big the dragon is: the brief asks for a huge sea dragon — at 2.4 its head is a few blocks across and its
     * body runs some 30 blocks along its wake. Its strike lane, breath and body spacing all scale with it.
     */
    private static final float SIZE = 2.4f;
    /** It forms this far in front of the shooter's eyes and drifts forward this fast while forming. */
    private static final double FORM_AHEAD = 2.0;
    private static final double FORM_DRIFT = 0.06;
    /** It swims this fast (blocks a tick) and this far at most (blocks). */
    private static final double SPEED = 1.1;
    private static final double RANGE = 38.0;
    /** It turns at most this much a tick after the shooter's aim, degrees. */
    private static final double STEER_DEGREES = 2.5;
    /** Its head strikes what passes within this of its path (times its size), blocks. */
    private static final double HEAD_RADIUS = 1.3;
    /** It passes through at most this many foes. */
    public static final int MAX_STRUCK = 8;
    /** Shares of the weapon's charged damage: a pass, the breath, the bursts. */
    private static final float PASS_SHARE = 1.2f;
    private static final float BREATH_SHARE = 0.9f;
    private static final float BURST_SHARE = 0.8f;
    /** Bosses take this share of every blow, and are never pushed. */
    public static final float BOSS_SHARE = 0.6f;
    /** How hard a pass and the breath push, and how much the breath lifts. */
    private static final float PASS_PUSH = 0.6f;
    private static final double BREATH_PUSH = 1.0;
    private static final double BREATH_LIFT = 0.25;
    /** The breath: when in the jaws phase it strikes, how far it reaches and how wide it opens. */
    private static final int BREATH_TICK = 5;
    private static final double BREATH_REACH = 7.0;
    private static final double BREATH_HALF_ANGLE = 28.0;
    /** The break: how many bubbles, ticks between bursts, their radius and their foam. */
    private static final int BUBBLES = 6;
    private static final int BURST_GAP = 3;
    private static final double BURST_RADIUS = 2.6;
    private static final double FOAM_RADIUS = 1.6;
    private static final int SPLASH_PARTICLES = 12;
    /** The attack lingers this long after the last burst, ticks. */
    private static final int AFTER_TICKS = 20;

    private static final int STRIKE_PASS = 700;
    private static final int STRIKE_BREATH = 701;
    private static final int STRIKE_BURSTS = 702;

    @Nullable
    private LeviathanEntity dragon;
    private Vec3d velocity = Vec3d.ZERO;
    private double travelled;
    private int struck;
    private LeviathanPhase phase = LeviathanPhase.FORM;
    private int phaseStart;
    private final List<Vec3d> bubbles = new ArrayList<>();

    /** A Leviathan Tide. */
    public LeviathanTide(ServerPlayerEntity owner, int attackId, float damage, String weaponId,
                         ProjectileTraits traits, long seed) {
        super(owner, SpecialKind.LEVIATHAN_TIDE, attackId, damage, weaponId, traits, seed);
    }

    @Override
    protected int maxTicks() {
        return LeviathanPhase.longestRun() + AFTER_TICKS + 20;
    }

    @Override
    protected void begin() {
        Vec3d look = owner.getRotationVec(1.0f);
        Vec3d eye = owner.getEyePos();
        send(SpecialStage.BEGIN, eye.add(look.multiply(1.2)), look, 0, seed);
        LeviathanEntity created = LeviathanEntity.create(world, this, attackId, owner, SIZE,
                eye.add(look.multiply(FORM_AHEAD)), look);
        if (world.spawnEntity(created)) {
            dragon = created;
        }
    }

    @Override
    protected boolean step() {
        LeviathanEntity head = dragon;
        if (head == null || head.isRemoved()) {
            // It never came, or its chunk unloaded under it: the attack is over, nothing more strikes.
            return true;
        }
        int since = age - phaseStart;
        switch (phase) {
            case FORM -> {
                Vec3d look = owner.getRotationVec(1.0f);
                head.moveHead(head.getPos().add(look.multiply(FORM_DRIFT)), look);
                if (since >= LeviathanPhase.FORM.maxTicks()) {
                    velocity = look.multiply(SPEED);
                    enter(head, LeviathanPhase.SWIM);
                    send(SpecialStage.EMERGE, head.getPos(), velocity, head.getId(), (float) RANGE);
                }
            }
            case SWIM -> swim(head, since);
            case JAWS -> {
                if (since == BREATH_TICK) {
                    breathe(head);
                }
                if (since >= LeviathanPhase.JAWS.maxTicks()) {
                    breakApart(head);
                }
            }
            case BREAK -> {
                int burst = since / BURST_GAP;
                if (since % BURST_GAP == 0 && burst < bubbles.size()) {
                    burst(burst, bubbles.get(burst));
                }
                if (since == bubbles.size() * BURST_GAP) {
                    settle();
                }
                return since >= bubbles.size() * BURST_GAP + AFTER_TICKS;
            }
        }
        return false;
    }

    private void enter(LeviathanEntity head, LeviathanPhase next) {
        phase = next;
        phaseStart = age;
        head.enter(next);
    }

    /** One tick of the swim: steer after the aim, pass through foes, stop at a wall, the range or in time. */
    private void swim(LeviathanEntity head, int since) {
        velocity = vec(LeviathanPath.steer(point(velocity), point(owner.getRotationVec(1.0f)), STEER_DEGREES));
        Vec3d from = head.getPos();
        Vec3d to = from.add(velocity);
        BlockHitResult block = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner));
        boolean walled = block.getType() != HitResult.Type.MISS;
        Vec3d reach = walled ? block.getPos().subtract(velocity.normalize().multiply(0.3)) : to;
        for (LivingEntity target : passedThrough(from, reach, HEAD_RADIUS * SIZE)) {
            if (struck >= MAX_STRUCK) {
                break;
            }
            if (strike(STRIKE_PASS, target, share(target, PASS_SHARE), from, true)) {
                struck++;
                Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
                if (!WhipTargets.isBoss(target)) {
                    RangerHits.knockAway(target, from, PASS_PUSH);
                }
                VisualFx.burst(world, at, ParticleTypes.SPLASH, SPLASH_PARTICLES, 0.4, 0.15);
                send(SpecialStage.IMPACT, at, velocity, struck, size(target));
            }
        }
        head.moveHead(reach, velocity);
        travelled += reach.distanceTo(from);
        if (walled || travelled >= RANGE || since >= LeviathanPhase.SWIM.maxTicks()) {
            enter(head, LeviathanPhase.JAWS);
        }
    }

    /** The jaws open: a cone of water ahead of the head, each foe in it (and in sight) struck once and pushed. */
    private void breathe(LeviathanEntity head) {
        Vec3d axis = velocity.lengthSquared() > 1.0e-8 ? velocity.normalize() : owner.getRotationVec(1.0f);
        Vec3d mouth = head.getPos().add(axis.multiply(0.8 * SIZE));
        send(SpecialStage.BREATH, mouth, axis.multiply(BREATH_REACH), 0, (float) BREATH_HALF_ANGLE);
        for (LivingEntity target : RangerHits.around(world, owner, mouth, BREATH_REACH)) {
            Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
            if (!LeviathanPath.inCone(point(mouth), point(axis), BREATH_REACH, BREATH_HALF_ANGLE, point(at))
                    || !inSight(mouth, at)) {
                continue;
            }
            if (strike(STRIKE_BREATH, target, share(target, BREATH_SHARE), mouth, false)
                    && !WhipTargets.isBoss(target)) {
                Vec3d push = axis.multiply(BREATH_PUSH).add(0.0, BREATH_LIFT, 0.0);
                target.addVelocity(push.x, push.y, push.z);
                target.velocityModified = true;
            }
        }
    }

    /** The body breaks: huge bubbles where its segments lie, from the head back to the tail. */
    private void breakApart(LeviathanEntity head) {
        enter(head, LeviathanPhase.BREAK);
        bubbles.add(head.getPos());
        List<Vec3d> body = head.bodySegments();
        for (int index = 1; index < BUBBLES && !body.isEmpty(); index++) {
            int segment = Math.min(body.size() - 1, Math.round(index * (body.size() - 1) / (float) (BUBBLES - 1)));
            bubbles.add(body.get(segment));
        }
    }

    /** One huge bubble bursts: every foe in reach is struck once by all the bursts together, foam stays. */
    private void burst(int index, Vec3d at) {
        send(SpecialStage.BURST, at, Vec3d.ZERO, index, (float) BURST_RADIUS);
        for (LivingEntity target : RangerHits.around(world, owner, at, BURST_RADIUS)) {
            strike(STRIKE_BURSTS, target, share(target, BURST_SHARE), at, false);
        }
        SoapPuddles.spread(world, at, FOAM_RADIUS);
    }

    /** The foam has settled: clients let the last ripple run out round the body's middle. */
    private void settle() {
        if (bubbles.isEmpty()) {
            return;
        }
        Vec3d middle = bubbles.get(bubbles.size() / 2);
        double reach = 0.0;
        for (Vec3d bubble : bubbles) {
            reach = Math.max(reach, bubble.distanceTo(middle));
        }
        send(SpecialStage.WAVE, middle, Vec3d.ZERO, 0, (float) (reach + FOAM_RADIUS));
    }

    /** A blow's share for this target: less for bosses. */
    private static float share(LivingEntity target, float share) {
        return WhipTargets.isBoss(target) ? share * BOSS_SHARE : share;
    }

    private boolean inSight(Vec3d from, Vec3d to) {
        return world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner)).getType() == HitResult.Type.MISS;
    }
}
