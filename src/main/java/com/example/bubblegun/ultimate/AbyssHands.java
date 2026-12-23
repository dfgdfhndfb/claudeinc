package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ultimate.core.GraspPlan;
import com.example.bubblegun.ultimate.core.GraspScript;
import com.example.bubblegun.ultimate.core.GraspTarget;
import com.example.bubblegun.ultimate.core.GraspType;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandRole;
import com.example.bubblegun.ultimate.core.HandsTimeline;
import com.example.bubblegun.ultimate.core.MassKnockback;
import com.example.bubblegun.ultimate.core.RegrabTimers;
import com.example.bubblegun.ultimate.core.TickHits;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.entity.AbyssHandEntity;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.SolutionPools;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HANDS OF THE ABYSS — THE GRASP OF THE DEEP. Dark circles open under the chosen foes, then giant hands of dark
 * liquid ({@link AbyssHandEntity}, real entities with hitboxes) burst out of them: a single great grip that lifts its
 * foe and slams it into the ground, twin hands that throw it sideways, a rising hand that tosses it up, crushing
 * hands that pin and squeeze it, two grips that knock two foes together, and a cage of hands round the area that
 * keeps foes from leaving. Foes that walk out of their circle in time are missed; hands keep rising under newcomers
 * while the grasp lasts. Then every hand gathers in the centre, rises with open fingers and closes at once: a shock
 * wave of water ({@code clutchDamage}, less towards the edge), a pool of soap solution, and the hands sink back.
 *
 * <p>No one is held without end: players (only those the caster may fight, if {@code grabPlayers}) are held at most
 * {@code playerHoldSeconds} and moved half as far, bosses at most {@code bossHoldSeconds}, never moved, and they tear
 * free by breaking the hand; whoever is let go cannot be grabbed again for {@code regrabSeconds}. Hands are grabbed
 * through their own reach and sight, can be hurt and broken ({@code handHealth}), and never outlive the cast (they
 * are never saved, and discard themselves once their cast is gone). Timings come from {@link HandsTimeline}, shared
 * with the clients; the circles go out as one plan batch per wave of grasps ({@link HandsTimeline#CHANNEL_MARKS}).
 */
public final class AbyssHands extends ActiveUltimate {

    /** Entity types of other mods' bosses (the conventional tag). */
    private static final TagKey<EntityType<?>> BOSSES = TagKey.of(RegistryKeys.ENTITY_TYPE,
            Identifier.of("c", "bosses"));
    /** A creature with this much health or more counts as a boss. */
    private static final float BOSS_HEALTH = 150.0f;
    /** How long a common hold lasts, ticks (crushing hands hold twice as long, a clash half). */
    private static final int HOLD_TICKS = 24;
    /** How high a lift raises a hand, blocks. */
    private static final double LIFT_HEIGHT = 3.0;
    /** A slam drives the palm down to this height over the ground, blocks. */
    private static final double SLAM_FLOOR = 0.8;
    /** Twin hands hold their target this high over the ground, blocks. */
    private static final double TWIN_HOLD_HEIGHT = 1.5;
    /** Side hands stand this far from their target's circle, blocks (times their size). */
    private static final double SIDE_OFFSET = 2.0;
    /** Clashing hands stop this far short of each other, blocks. */
    private static final double CLASH_GAP = 0.8;
    /** A held target closes this share of its gap to the hand each tick, at most this fast (blocks per tick). */
    private static final double HOLD_GAIN = 0.45;
    private static final double MAX_HOLD_SPEED = 1.2;
    /** Throws, tosses and the bounce of a clash, blocks per tick (before the target's mass). */
    private static final double THROW_SPEED = 1.3;
    private static final double THROW_LIFT = 0.45;
    private static final double TOSS_SPEED = 1.15;
    private static final double CLASH_BOUNCE = 0.55;
    /** A slammed target is driven down this fast, blocks per tick. */
    private static final double SLAM_SPEED = 0.4;
    /** Crushing hands squeeze this often while they hold, ticks. */
    private static final int SQUEEZE_EVERY = 10;
    /** A boss held by a hand is slowed this much (amplifier) and the slowness is renewed this often, ticks. */
    private static final int BOSS_SLOW_LEVEL = 4;
    private static final int BOSS_SLOW_TICKS = 20;
    /** A dark circle's radius, blocks (times the hand's size). */
    private static final double MARK_RADIUS = 1.4;
    /** Later grasps' hands rise this long after their circles appear, ticks. */
    private static final int MARK_LEAD = 10;
    /** How often the hands look for newcomers to grab, ticks. */
    private static final int REFILL_EVERY = 20;
    /** The cage holds back foes within this distance inside its ring, blocks. */
    private static final double CAGE_MARGIN = 1.5;
    /** The cage's inward push, blocks per tick (before mass). */
    private static final double CAGE_PUSH = 0.45;
    /** A cage hand holds back foes this far from it along the ring at least, blocks. */
    private static final double CAGE_MIN_REACH = 3.5;
    /** The cage's box reaches this far over and under the centre, blocks. */
    private static final double CAGE_HEIGHT = 8.0;
    /** The clutch is made by this many hands at least (more rise if too many broke). */
    private static final int CLUTCH_MIN_HANDS = 4;
    /** The clutch's shock wave: push and upward throw at its centre, blocks per tick. */
    private static final double CLUTCH_KNOCKBACK = 1.4;
    private static final double CLUTCH_LIFT = 0.7;
    /** The pool the clutch leaves: radius (share of the clutch's), the most sources, and the puddle (share). */
    private static final double POOL_SHARE = 0.35;
    private static final int POOL_SOURCES = 12;
    private static final double PUDDLE_SHARE = 0.5;
    /** The ground under a planned hand is looked for from this high over its spot, blocks. */
    private static final double GROUND_PROBE = 4.0;
    /** Extra ticks it may run past its plan. */
    private static final int SLACK_TICKS = 40;
    private static final Vec3d UP = new Vec3d(0.0, 1.0, 0.0);

    private final UltimateConfig.Hands config;
    private final HandsTimeline timeline;
    private final int maxLiveHands;
    private final int regrabTicks;
    private final int playerLimit;
    private final int bossLimit;
    private final int residueTicks;
    private final RegrabTimers regrab = new RegrabTimers();
    private final TickHits tickHits = new TickHits();
    /** The foes a grasp has taken or is about to take. */
    private final Set<Integer> claimed = new HashSet<>();
    private final List<Grasp> grasps = new ArrayList<>();
    private final List<Hand> cage = new ArrayList<>();
    private final List<Hand> clutch = new ArrayList<>();
    /** Every hand spawned and not yet discarded. */
    private final List<AbyssHandEntity> spawned = new ArrayList<>();
    /** How long the cage has held each player back, ticks. */
    private final Map<Integer, Integer> caged = new HashMap<>();
    private double clutchRing;
    private int settledAt = -1;

    /** One hand of the cast and what it is doing on the server's side. */
    private static final class Hand {
        final HandRole role;
        final Vec3d stand;
        final int riseTick;
        @Nullable
        final Hold hold;
        @Nullable
        AbyssHandEntity entity;
        /** The tick it started to sink or broke, −1 if it has not. */
        int sinkFrom = -1;
        int brokeAt = -1;
        boolean done;
        /** The cage's swat: the tick it ends, −1 for none. */
        int swatUntil = -1;
        /** The clutch: where it set out from, its angle round the ring, its ground. */
        Vec3d gatherFrom = Vec3d.ZERO;
        double ringAngle;
        double groundY;

        Hand(HandRole role, Vec3d stand, int riseTick, @Nullable Hold hold) {
            this.role = role;
            this.stand = stand;
            this.riseTick = riseTick;
            this.hold = hold;
        }

        boolean alive() {
            return entity != null && !entity.isRemoved() && !done;
        }

        boolean free() {
            return alive() && brokeAt < 0 && sinkFrom < 0;
        }
    }

    /** One foe a grasp takes hold of. */
    private static final class Hold {
        LivingEntity target;
        GraspTarget sort;
        GraspScript script;
        /** Which way a twin grasp throws, level. */
        final Vec3d side;
        Vec3d pinned = Vec3d.ZERO;
        boolean caught;
        boolean released;

        Hold(LivingEntity target, GraspTarget sort, GraspScript script, Vec3d side) {
            this.target = target;
            this.sort = sort;
            this.script = script;
            this.side = side;
        }

        boolean holding() {
            return caught && !released;
        }
    }

    /** A grasp: its hands (risen together) and the foes they take. */
    private static final class Grasp {
        final GraspType type;
        final int riseTick;
        final List<Hold> holds = new ArrayList<>();
        final List<Hand> hands = new ArrayList<>();

        Grasp(GraspType type, int riseTick) {
            this.type = type;
            this.riseTick = riseTick;
        }

        List<Hand> handsOf(Hold hold) {
            List<Hand> found = new ArrayList<>(2);
            for (Hand hand : hands) {
                if (hand.hold == hold) {
                    found.add(hand);
                }
            }
            return found;
        }
    }

    public AbyssHands(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.ABYSS_HANDS, castId, target, seed, 0, 0);
        this.config = UltimateConfig.get().hands;
        int planned = config.maxTargets * 2 + config.cageHands;
        this.maxLiveHands = planned;
        this.timeline = new HandsTimeline(UltimateConfig.ticks(config.markSeconds),
                UltimateConfig.ticks(config.graspSeconds), UltimateConfig.ticks(config.clutchSeconds),
                config.areaRadius, planned);
        this.regrabTicks = ticksOrNone(config.regrabSeconds);
        this.playerLimit = ticksOrNone(config.playerHoldSeconds);
        this.bossLimit = ticksOrNone(config.bossHoldSeconds);
        this.residueTicks = UltimateConfig.ticks(config.residueSeconds);
    }

    private static int ticksOrNone(double seconds) {
        return seconds > 0.0 ? UltimateConfig.ticks(seconds) : 0;
    }

    @Override
    protected int maxTicks() {
        return timeline.sinkEndTick() + residueTicks + SLACK_TICKS;
    }

    @Override
    public boolean cancellable() {
        return age < timeline.graspTick();
    }

    @Override
    protected boolean step() {
        if (age == 0) {
            mark();
        }
        if (age < timeline.clutchTick()) {
            if (age >= timeline.graspTick() && (age - timeline.graspTick()) % REFILL_EVERY == 0) {
                refill();
            }
            tickGrasps();
            confine();
        } else if (age == timeline.clutchTick()) {
            gather();
        }
        tickCage();
        if (age > timeline.clutchTick() && age <= timeline.crushTick()) {
            tickClutch();
        }
        if (age == timeline.crushTick()) {
            crush();
        }
        if (age >= timeline.clutchTick()) {
            tickGrasps();
        }
        if (age == timeline.sinkEndTick()) {
            discardAll();
            settledAt = age;
            send(UltimateStage.SETTLE, target, UP, 0, (float) config.clutchRadius);
        }
        return settledAt >= 0 && age >= settledAt + residueTicks;
    }

    // ---------------------------------------------------------------------------------- Stage I: the marks.

    /** The cast's first tick: picks the foes, plans their grasps and the cage, and shows the circles. */
    private void mark() {
        List<float[]> marks = new ArrayList<>();
        planGrasps(timeline.graspTick(), config.maxTargets, config.maxTargets * 2, marks, true);
        int handsSoFar = 0;
        for (Grasp grasp : grasps) {
            handsSoFar += grasp.hands.size();
        }
        int count = config.cageHands;
        for (int index = 0; index < count; index++) {
            double angle = HandsTimeline.ringAngle(index, count, seed);
            Vec3d spot = target.add(Math.cos(angle) * timeline.radius(), 0.0, Math.sin(angle) * timeline.radius());
            Vec3d stand = stand(spot);
            if (stand == null) {
                continue;
            }
            Hand hand = new Hand(HandRole.CAGE, stand, timeline.riseTick(handsSoFar + index), null);
            cage.add(hand);
            marks.add(markRecord(hand));
        }
        int hands = handsSoFar + cage.size();
        sendTimed(UltimateStage.CAST, target, UP, (int) seed, 0.0f, timeline.markTicks(), timeline.graspTicks(),
                timeline.clutchTicks(), (float) timeline.radius(), hands);
        send(UltimateStage.HANDS_MARK, target, UP, hands, (float) timeline.radius());
        sendMarks(marks);
    }

    /** Hands rise under newcomers while the grasp lasts (with their own circles first). */
    private void refill() {
        int holding = 0;
        for (Grasp grasp : grasps) {
            for (Hold hold : grasp.holds) {
                if (!hold.released) {
                    holding++;
                }
            }
        }
        int room = maxLiveHands - liveHands();
        int free = config.maxTargets - holding;
        if (room <= 0 || free <= 0) {
            return;
        }
        List<float[]> marks = new ArrayList<>();
        planGrasps(age + MARK_LEAD, free, room, marks, false);
        sendMarks(marks);
    }

    /**
     * Plans grasps for the foes in the area not yet claimed, rising at {@code riseTick} (the first ones staggered
     * by the timeline), and adds their circles to {@code marks}.
     */
    private void planGrasps(int riseTick, int targets, int hands, List<float[]> marks, boolean first) {
        List<LivingEntity> foes = new ArrayList<>();
        List<Vec3d> stands = new ArrayList<>();
        for (LivingEntity foe : RangerHits.targets(world, owner, target, timeline.radius())) {
            if (!catchable(foe)) {
                continue;
            }
            Vec3d stand = stand(foe.getPos());
            if (stand != null) {
                foes.add(foe);
                stands.add(stand);
            }
        }
        if (foes.isEmpty()) {
            return;
        }
        GraspTarget[] sorts = new GraspTarget[foes.size()];
        double[] x = new double[foes.size()];
        double[] z = new double[foes.size()];
        for (int index = 0; index < foes.size(); index++) {
            sorts[index] = sortOf(foes.get(index));
            x[index] = foes.get(index).getX();
            z[index] = foes.get(index).getZ();
        }
        int handIndex = 0;
        for (GraspPlan.Assignment assignment : GraspPlan.assign(sorts, x, z, seed + age, targets, hands)) {
            int rise = first ? timeline.riseTick(handIndex) : riseTick;
            Grasp grasp = new Grasp(assignment.type(), rise);
            List<Integer> picked = assignment.second() >= 0 ? List.of(assignment.first(), assignment.second())
                    : List.of(assignment.first());
            for (int slot = 0; slot < picked.size(); slot++) {
                int index = picked.get(slot);
                LivingEntity foe = foes.get(index);
                GraspScript script = script(grasp.type, sorts[index]);
                if (rise + script.length() > timeline.clutchTick() && !first) {
                    // Too late to finish before the clutch: this foe waits for the next round.
                    grasp = null;
                    break;
                }
                Vec3d stand = stands.get(index);
                Vec3d across = across(stand);
                Hold hold = new Hold(foe, sorts[index], script, across);
                grasp.holds.add(hold);
                if (grasp.type == GraspType.CLASH) {
                    grasp.hands.add(new Hand(grasp.type.roles().get(slot), stand, rise, hold));
                } else {
                    for (HandRole role : grasp.type.roles()) {
                        grasp.hands.add(new Hand(role, sideStand(stand, across, role), rise, hold));
                    }
                }
            }
            if (grasp == null) {
                continue;
            }
            for (Hold hold : grasp.holds) {
                claimed.add(hold.target.getId());
            }
            for (Hand hand : grasp.hands) {
                marks.add(markRecord(hand));
            }
            grasps.add(grasp);
            handIndex += grasp.hands.size();
        }
    }

    /** The script of a grasp on a foe of a sort, with that sort's hold limit. */
    private GraspScript script(GraspType type, GraspTarget sort) {
        int limit = switch (sort) {
            case CREATURE -> GraspScript.NO_LIMIT;
            case PLAYER -> playerLimit;
            case BOSS -> bossLimit;
        };
        return GraspScript.of(type, sort, HOLD_TICKS, limit);
    }

    /** One circle's record on {@link HandsTimeline#CHANNEL_MARKS}. */
    private static float[] markRecord(Hand hand) {
        return new float[]{(float) hand.stand.x, (float) hand.stand.y, (float) hand.stand.z,
                (float) (MARK_RADIUS * hand.role.scale()), hand.role.id(), hand.riseTick};
    }

    private void sendMarks(List<float[]> marks) {
        if (marks.isEmpty()) {
            return;
        }
        float[] values = new float[marks.size() * HandsTimeline.MARK_FIELDS];
        for (int index = 0; index < marks.size(); index++) {
            System.arraycopy(marks.get(index), 0, values, index * HandsTimeline.MARK_FIELDS,
                    HandsTimeline.MARK_FIELDS);
        }
        sendPlan(HandsTimeline.CHANNEL_MARKS, values);
    }

    /** Where a hand rises for a spot: on the ground under it (in loaded land), or null if there is none near. */
    @Nullable
    private Vec3d stand(Vec3d spot) {
        Vec3d probe = spot.add(0.0, GROUND_PROBE, 0.0);
        if (!world.isChunkLoaded(BlockPos.ofFloored(probe))) {
            return null;
        }
        BlockPos ground = Craters.ground(world, probe);
        return ground == null ? null : Vec3d.ofBottomCenter(ground.up());
    }

    /** The level direction across a spot, at right angles to the way from the centre (or the caster) to it. */
    private Vec3d across(Vec3d stand) {
        Vec3d out = new Vec3d(stand.x - target.x, 0.0, stand.z - target.z);
        if (out.lengthSquared() < 1.0e-4) {
            out = new Vec3d(stand.x - owner.getX(), 0.0, stand.z - owner.getZ());
        }
        if (out.lengthSquared() < 1.0e-4) {
            out = new Vec3d(1.0, 0.0, 0.0);
        }
        Vec3d level = out.normalize();
        return new Vec3d(-level.z, 0.0, level.x);
    }

    /** Where a hand of a role stands beside a circle; right on it if its side is walled off. */
    private Vec3d sideStand(Vec3d stand, Vec3d across, HandRole role) {
        if (role.side() == 0) {
            return stand;
        }
        Vec3d beside = stand.add(across.multiply(role.side() * SIDE_OFFSET * role.scale()));
        BlockPos cell = BlockPos.ofFloored(beside.add(0.0, 1.0, 0.0));
        if (!world.isChunkLoaded(cell) || world.getBlockState(cell).isFullCube(world, cell)) {
            return stand;
        }
        return beside;
    }

    // ------------------------------------------------------------------------------- Stage II–III: grasping.

    /** Rises, moves and acts every grasp's hands, and catches, holds, strikes and lets go of their foes. */
    private void tickGrasps() {
        Iterator<Grasp> iterator = grasps.iterator();
        while (iterator.hasNext()) {
            Grasp grasp = iterator.next();
            if (age < grasp.riseTick) {
                continue;
            }
            if (age == grasp.riseTick) {
                rise(grasp);
            }
            tickGrasp(grasp);
            if (graspOver(grasp)) {
                for (Hold hold : grasp.holds) {
                    if (!hold.released) {
                        release(grasp, hold, false);
                    }
                }
                iterator.remove();
            }
        }
    }

    private void rise(Grasp grasp) {
        for (Hand hand : grasp.hands) {
            spawn(hand, hand.hold == null ? target : hand.hold.target.getPos());
            if (!hand.alive()) {
                hand.done = true;
            }
        }
    }

    /** Spawns a hand's entity facing a point; leaves it unspawned if the world refuses it. */
    private void spawn(Hand hand, Vec3d facing) {
        AbyssHandEntity entity = AbyssHandEntity.create(world, this, hand.role, hand.role.scale(), hand.stand,
                yaw(hand.stand, facing), config.handHealth);
        entity.act(HandAction.EMERGE, true);
        if (world.spawnEntity(entity)) {
            hand.entity = entity;
            spawned.add(entity);
        }
    }

    private void tickGrasp(Grasp grasp) {
        int tick = age - grasp.riseTick;
        if (grasp.type == GraspType.CLASH && grasp.holds.size() == 2) {
            clash(grasp, tick);
        }
        for (Hold hold : grasp.holds) {
            if (hold.released) {
                continue;
            }
            if (!hold.caught && tick == hold.script.contactTick()) {
                catchFoe(grasp, hold);
            } else if (hold.holding() && !valid(hold.target)) {
                release(grasp, hold, true);
            } else if (hold.holding() && tick >= hold.script.releaseTick()) {
                finish(grasp, hold, tick);
            } else if (hold.holding()) {
                keep(grasp, hold, tick);
            }
        }
        for (Hand hand : grasp.hands) {
            tickHand(grasp, hand, tick);
        }
    }

    /** The fingers close: the planned foe if it is still in reach and sight, else whoever else is. */
    private void catchFoe(Grasp grasp, Hold hold) {
        List<Hand> hands = grasp.handsOf(hold);
        if (!(valid(hold.target) && reachable(hands, hold.target))) {
            claimed.remove(hold.target.getId());
            LivingEntity other = grasp.type == GraspType.CLASH ? null : nearestInReach(hands);
            if (other == null) {
                hold.released = true;
                for (Hand hand : hands) {
                    reach(hand, null);
                    sink(hand);
                }
                return;
            }
            // Someone else stood in the circle: the hand takes them instead, by their own limits.
            hold.target = other;
            hold.sort = sortOf(other);
            hold.script = script(grasp.type, hold.sort);
            claimed.add(other.getId());
        }
        LivingEntity foe = hold.target;
        hold.caught = true;
        if (foe.hasVehicle()) {
            foe.stopRiding();
        }
        hold.pinned = foe.getPos();
        for (Hand hand : hands) {
            reach(hand, foe);
        }
        hurt(foe, config.squeezeDamage);
        if (hold.sort == GraspTarget.BOSS) {
            foe.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BOSS_SLOW_TICKS, BOSS_SLOW_LEVEL),
                    owner);
        }
        if (hold.script.controlTicks() <= 0) {
            finish(grasp, hold, hold.script.releaseTick());
        }
    }

    /** Whether any of the hands can take hold of a creature now (in reach and in sight). */
    private static boolean reachable(List<Hand> hands, LivingEntity creature) {
        for (Hand hand : hands) {
            if (hand.free() && hand.entity != null && hand.entity.canReach(creature)) {
                return true;
            }
        }
        return false;
    }

    /** The nearest unclaimed foe the hands can take hold of now, or null. */
    @Nullable
    private LivingEntity nearestInReach(List<Hand> hands) {
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Hand hand : hands) {
            if (!hand.free() || hand.entity == null) {
                continue;
            }
            AbyssHandEntity entity = hand.entity;
            for (LivingEntity creature : world.getEntitiesByClass(LivingEntity.class, entity.interactionBox(),
                    this::catchable)) {
                double distance = creature.squaredDistanceTo(entity.palm());
                if (distance < bestDistance && entity.canReach(creature)) {
                    best = creature;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /** One tick of a hold: the foe kept at the hands, crushing hands squeezing, a boss slowed. */
    private void keep(Grasp grasp, Hold hold, int tick) {
        LivingEntity foe = hold.target;
        Vec3d goal = holdPoint(grasp, hold, foe);
        if (goal == null) {
            release(grasp, hold, true);
            return;
        }
        steer(foe, goal, hold.sort.effect());
        int held = tick - hold.script.contactTick();
        if (held > 0 && held % SQUEEZE_EVERY == 0) {
            if (grasp.type == GraspType.CRUSHING) {
                hurt(foe, config.squeezeDamage);
            }
            if (hold.sort == GraspTarget.BOSS) {
                foe.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BOSS_SLOW_TICKS,
                        BOSS_SLOW_LEVEL), owner);
            }
        }
    }

    /** Where a held foe's feet are kept; null if its hands are gone. */
    @Nullable
    private Vec3d holdPoint(Grasp grasp, Hold hold, LivingEntity foe) {
        List<Hand> hands = grasp.handsOf(hold);
        List<Vec3d> palms = new ArrayList<>(2);
        for (Hand hand : hands) {
            if (hand.free() && hand.entity != null) {
                palms.add(hand.entity.palm());
            }
        }
        if (palms.size() < hands.size() || palms.isEmpty()) {
            return null;
        }
        return switch (grasp.type) {
            case CRUSHING -> hold.pinned;
            case TWIN -> {
                Vec3d middle = palms.get(0).add(palms.get(1)).multiply(0.5);
                Vec3d stand = hands.get(0).stand.add(hands.get(1).stand).multiply(0.5);
                yield new Vec3d(middle.x, stand.y + TWIN_HOLD_HEIGHT, middle.z);
            }
            case GRIP, RISING, CLASH -> palms.get(0).subtract(0.0, foe.getHeight() * 0.5, 0.0);
        };
    }

    /** The grasp's end with its foe: its blow if it is still held when the blow comes, then letting go. */
    private void finish(Grasp grasp, Hold hold, int tick) {
        LivingEntity foe = hold.target;
        boolean blow = hold.script.strikes() && tick == hold.script.releaseTick();
        if (blow) {
            double share = hold.sort.effect() * massShare(foe);
            switch (grasp.type) {
                case GRIP -> {
                    hurt(foe, config.slamDamage);
                    foe.setVelocity(0.0, -SLAM_SPEED * share, 0.0);
                    foe.velocityModified = true;
                    if (UltimateConfig.get().world.puddles) {
                        SoapPuddles.spread(world, foe.getPos(), 1.2);
                    }
                }
                case TWIN -> {
                    hurt(foe, config.throwDamage);
                    foe.setVelocity(hold.side.x * THROW_SPEED * share, THROW_LIFT * share,
                            hold.side.z * THROW_SPEED * share);
                    foe.velocityModified = true;
                }
                case RISING -> {
                    hurt(foe, config.throwDamage);
                    foe.setVelocity(foe.getVelocity().x * 0.2, TOSS_SPEED * share, foe.getVelocity().z * 0.2);
                    foe.velocityModified = true;
                }
                case CRUSHING, CLASH -> {
                    // Crushing hands have no parting blow; a clash's blow is struck for both foes at once.
                }
            }
        }
        if (!blow && hold.sort == GraspTarget.BOSS) {
            // A boss tears free of the hands that held it, shattering them.
            for (Hand hand : grasp.handsOf(hold)) {
                if (hand.free() && hand.entity != null) {
                    hand.entity.breakApart();
                    hand.brokeAt = age;
                }
            }
        }
        release(grasp, hold, !blow);
    }

    /** Two clashing foes meet: both are hurt and bounce apart, if both are still held. */
    private void clash(Grasp grasp, int tick) {
        Hold first = grasp.holds.get(0);
        Hold second = grasp.holds.get(1);
        int meet = first.script.releaseTick();
        if (tick != meet || second.script.releaseTick() != meet || !first.script.strikes()
                || !first.holding() || !second.holding() || !valid(first.target) || !valid(second.target)) {
            return;
        }
        LivingEntity a = first.target;
        LivingEntity b = second.target;
        hurt(a, config.clashDamage);
        hurt(b, config.clashDamage);
        Vec3d apart = new Vec3d(a.getX() - b.getX(), 0.0, a.getZ() - b.getZ());
        Vec3d level = apart.lengthSquared() > 1.0e-6 ? apart.normalize() : first.side;
        bounce(a, level, first.sort);
        bounce(b, level.negate(), second.sort);
        release(grasp, first, false);
        release(grasp, second, false);
    }

    private static void bounce(LivingEntity foe, Vec3d direction, GraspTarget sort) {
        double share = sort.effect() * massShare(foe);
        foe.setVelocity(direction.x * CLASH_BOUNCE * share, CLASH_BOUNCE * 0.5 * share,
                direction.z * CLASH_BOUNCE * share);
        foe.velocityModified = true;
    }

    /**
     * Lets go of a foe: it cannot be grabbed again for a while.
     *
     * @param early whether the hands let go without their blow (the foe died, fled or the hold ran out): they sink
     */
    private void release(Grasp grasp, Hold hold, boolean early) {
        if (hold.released) {
            return;
        }
        hold.released = true;
        if (hold.caught) {
            regrab.release(hold.target.getId(), age, regrabTicks);
        }
        claimed.remove(hold.target.getId());
        for (Hand hand : grasp.handsOf(hold)) {
            reach(hand, null);
            if (early) {
                sink(hand);
            }
        }
    }

    /** One tick of a grasp's hand: its action and where it stands. */
    private void tickHand(Grasp grasp, Hand hand, int tick) {
        if (hand.done) {
            return;
        }
        AbyssHandEntity entity = hand.entity;
        if (entity == null || entity.isRemoved()) {
            lose(grasp, hand);
            return;
        }
        if (finishedFading(hand)) {
            return;
        }
        if (hand.brokeAt >= 0 || hand.sinkFrom >= 0) {
            return;
        }
        Hold hold = hand.hold;
        GraspScript script = hold == null ? null : hold.script;
        GraspScript.Phase phase = script == null ? null : script.phaseAt(tick);
        if (phase == null) {
            discard(hand);
            return;
        }
        entity.act(phase.action(), false);
        double slamDrop = Math.max(0.0, entity.getHeight() * AbyssHandEntity.PALM_SHARE - SLAM_FLOOR);
        Vec3d at = hand.stand.add(0.0, script.riseAt(tick, LIFT_HEIGHT, slamDrop), 0.0);
        if (grasp.type == GraspType.CLASH) {
            at = at.add(clashSwing(grasp, hand, script, tick));
        }
        Vec3d facing = hold.target.isRemoved() ? target : hold.target.getPos();
        entity.place(at, yaw(at, facing));
    }

    /** How far a clashing hand has swung towards the other one. */
    private static Vec3d clashSwing(Grasp grasp, Hand hand, GraspScript script, int tick) {
        Hand other = null;
        for (Hand candidate : grasp.hands) {
            if (candidate != hand) {
                other = candidate;
            }
        }
        if (other == null) {
            return Vec3d.ZERO;
        }
        Vec3d between = new Vec3d(other.stand.x - hand.stand.x, 0.0, other.stand.z - hand.stand.z);
        double distance = between.length();
        double reach = Math.max(0.0, distance * 0.5 - CLASH_GAP);
        if (reach <= 0.0) {
            return Vec3d.ZERO;
        }
        return between.multiply(reach / distance * script.clashAt(tick));
    }

    /** Whether a sinking or broken hand has finished fading (and is discarded); true while it fades too. */
    private boolean finishedFading(Hand hand) {
        if (hand.brokeAt >= 0) {
            if (age - hand.brokeAt >= HandAction.BREAK.ticks()) {
                discard(hand);
            }
            return true;
        }
        if (hand.sinkFrom >= 0) {
            if (age - hand.sinkFrom >= HandAction.SINK.ticks()) {
                discard(hand);
            }
            return true;
        }
        return false;
    }

    /** A hand's entity vanished (its chunk unloaded, it was killed): its foe is let go. */
    private void lose(Grasp grasp, Hand hand) {
        hand.done = true;
        if (hand.hold != null && !hand.hold.released) {
            release(grasp, hand.hold, true);
        }
    }

    private static boolean graspOver(Grasp grasp) {
        for (Hand hand : grasp.hands) {
            if (!hand.done) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------- The cage.

    /** Rises the cage's hands on time and turns their swats back to idling. */
    private void tickCage() {
        for (Hand hand : cage) {
            if (hand.done) {
                continue;
            }
            if (age == hand.riseTick) {
                spawn(hand, target);
                if (!hand.alive()) {
                    hand.done = true;
                }
                continue;
            }
            AbyssHandEntity entity = hand.entity;
            if (entity == null) {
                continue;
            }
            if (entity.isRemoved()) {
                hand.done = true;
                continue;
            }
            if (finishedFading(hand)) {
                continue;
            }
            int risen = age - hand.riseTick;
            if (risen >= HandAction.EMERGE.ticks() && (hand.swatUntil < 0 || age >= hand.swatUntil)) {
                hand.swatUntil = -1;
                entity.act(HandAction.IDLE, false);
            }
        }
    }

    /** The cage holds back foes inside its ring from leaving, wherever one of its hands still stands near. */
    private void confine() {
        List<Hand> standing = new ArrayList<>();
        for (Hand hand : cage) {
            if (hand.free() && age - hand.riseTick >= HandAction.EMERGE.ticks()) {
                standing.add(hand);
            }
        }
        if (standing.isEmpty()) {
            return;
        }
        double radius = timeline.radius();
        double spacing = Math.PI * 2.0 * radius / Math.max(1, cage.size());
        double holdReach = Math.max(CAGE_MIN_REACH, spacing * 0.6);
        Box area = new Box(target.x - radius - 2.0, target.y - CAGE_HEIGHT, target.z - radius - 2.0,
                target.x + radius + 2.0, target.y + CAGE_HEIGHT, target.z + radius + 2.0);
        for (LivingEntity foe : world.getEntitiesByClass(LivingEntity.class, area, this::caged)) {
            Vec3d out = new Vec3d(foe.getX() - target.x, 0.0, foe.getZ() - target.z);
            double distance = out.length();
            if (distance < radius - CAGE_MARGIN || distance > radius || distance < 1.0e-4) {
                continue;
            }
            Hand nearest = nearest(standing, foe.getPos());
            if (nearest == null || nearest.entity == null
                    || horizontalDistance(nearest.entity.getPos(), foe.getPos()) > holdReach) {
                continue;
            }
            if (foe instanceof PlayerEntity) {
                int held = caged.getOrDefault(foe.getId(), 0);
                if (held >= playerLimit) {
                    continue;
                }
                caged.put(foe.getId(), held + 1);
            }
            Vec3d outward = out.multiply(1.0 / distance);
            Vec3d velocity = foe.getVelocity();
            double leaving = velocity.x * outward.x + velocity.z * outward.z;
            if (leaving > 0.0) {
                velocity = velocity.subtract(outward.multiply(leaving));
            }
            velocity = velocity.subtract(outward.multiply(CAGE_PUSH * massShare(foe)));
            foe.setVelocity(velocity);
            foe.velocityModified = true;
            swat(nearest, foe);
        }
    }

    /** Whether the cage holds this creature in: a foe, not held by a hand, no boss, a player only within limits. */
    private boolean caged(LivingEntity creature) {
        if (!RangerHits.isFoe(owner, creature) || claimed.contains(creature.getId()) || boss(creature)) {
            return false;
        }
        return !(creature instanceof PlayerEntity) || config.grabPlayers && playerLimit > 0;
    }

    /** A cage hand swats at a foe that tries to leave. */
    private void swat(Hand hand, LivingEntity foe) {
        AbyssHandEntity entity = hand.entity;
        if (entity == null || hand.swatUntil >= 0) {
            return;
        }
        hand.swatUntil = age + HandAction.GRAB.ticks();
        entity.act(HandAction.GRAB, true);
        entity.setYaw(yaw(entity.getPos(), foe.getPos()));
    }

    @Nullable
    private static Hand nearest(List<Hand> hands, Vec3d to) {
        Hand best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Hand hand : hands) {
            if (hand.entity == null) {
                continue;
            }
            double distance = horizontalDistance(hand.entity.getPos(), to);
            if (distance < bestDistance) {
                best = hand;
                bestDistance = distance;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------- Stage IV: the clutch.

    /** The grasp is over: every foe is let go and every standing hand gathers for the final clutch. */
    private void gather() {
        send(UltimateStage.HANDS_CLUTCH, target, UP, 0, (float) config.clutchRadius);
        List<Hand> joining = new ArrayList<>();
        Iterator<Grasp> iterator = grasps.iterator();
        while (iterator.hasNext()) {
            Grasp grasp = iterator.next();
            for (Hold hold : grasp.holds) {
                release(grasp, hold, false);
            }
            if (age < grasp.riseTick) {
                iterator.remove();
                continue;
            }
            for (Hand hand : grasp.hands) {
                if (hand.free()) {
                    joining.add(joinClutch(hand));
                }
            }
        }
        for (Hand hand : cage) {
            if (hand.free()) {
                joining.add(joinClutch(hand));
            } else if (hand.entity == null) {
                // Never rose: too late now.
                hand.done = true;
            }
        }
        for (int index = joining.size(); index < CLUTCH_MIN_HANDS; index++) {
            double angle = HandsTimeline.ringAngle(index, CLUTCH_MIN_HANDS, seed);
            double ring = HandsTimeline.gatherRadius(CLUTCH_MIN_HANDS);
            Vec3d stand = stand(target.add(Math.cos(angle) * ring, 0.0, Math.sin(angle) * ring));
            Hand hand = new Hand(HandRole.CAGE, stand == null ? target : stand, age, null);
            spawn(hand, target);
            if (hand.alive()) {
                joining.add(hand);
            }
        }
        joining.sort(Comparator.comparingDouble(hand -> angleOf(hand.entity.getPos())));
        clutchRing = HandsTimeline.gatherRadius(joining.size());
        double start = joining.isEmpty() ? 0.0 : angleOf(joining.get(0).entity.getPos());
        for (int index = 0; index < joining.size(); index++) {
            Hand hand = joining.get(index);
            AbyssHandEntity entity = hand.entity;
            hand.gatherFrom = entity.getPos();
            hand.ringAngle = start + Math.PI * 2.0 * index / joining.size();
            Vec3d slot = ringPoint(hand.ringAngle, clutchRing, target.y);
            Vec3d ground = stand(slot);
            hand.groundY = ground == null ? target.y : ground.y;
            reach(hand, null);
            if (entity.action() != HandAction.EMERGE) {
                entity.act(HandAction.IDLE, false);
            }
            clutch.add(hand);
        }
    }

    /**
     * Moves a standing hand over to the clutch: the clutch drives its entity from now on, and the grasp or cage it
     * came from lets it go.
     */
    private static Hand joinClutch(Hand hand) {
        Hand joined = new Hand(hand.role, hand.stand, hand.riseTick, null);
        joined.entity = hand.entity;
        hand.done = true;
        return joined;
    }

    /** One tick of the clutch: gathering, rising with open fingers, closing together. */
    private void tickClutch() {
        int count = clutch.size();
        for (Hand hand : clutch) {
            AbyssHandEntity entity = hand.entity;
            if (entity == null || entity.isRemoved()) {
                hand.done = true;
                continue;
            }
            if (finishedFading(hand)) {
                continue;
            }
            Vec3d at;
            if (age < timeline.clutchRaiseTick()) {
                double span = Math.max(1, timeline.clutchRaiseTick() - timeline.clutchTick());
                double share = smooth((age - timeline.clutchTick()) / span);
                Vec3d slot = ringPoint(hand.ringAngle, clutchRing, hand.groundY);
                at = hand.gatherFrom.add(slot.subtract(hand.gatherFrom).multiply(share));
                if (age - hand.riseTick >= HandAction.EMERGE.ticks()) {
                    entity.act(HandAction.IDLE, false);
                }
            } else {
                entity.act(age < timeline.clutchCloseTick() ? HandAction.CLUTCH_RAISE : HandAction.CLUTCH_CLOSE,
                        false);
                double ring = timeline.ringRadiusAt(age, count);
                at = ringPoint(hand.ringAngle, ring, hand.groundY + timeline.clutchLiftAt(age));
            }
            entity.place(at, yaw(at, target));
        }
    }

    /** The hands meet: a shock wave of water, a pool of soap solution, and they sink back. */
    private void crush() {
        double radius = config.clutchRadius;
        send(UltimateStage.HANDS_CRUSH, target, UP, 0, (float) radius);
        blast(newStrike(), target.add(0.0, 1.0, 0.0), radius, config.clutchDamage, CLUTCH_KNOCKBACK, CLUTCH_LIFT);
        impact(target, radius);
        if (UltimateConfig.get().world.puddles) {
            SoapPuddles.spread(world, target, radius * PUDDLE_SHARE);
        }
        SolutionPools.pour(world, owner, BlockPos.ofFloored(target), radius * POOL_SHARE, POOL_SOURCES);
        for (Hand hand : clutch) {
            if (hand.free() && hand.entity != null) {
                hand.entity.act(HandAction.SINK, true);
            }
        }
    }

    // ------------------------------------------------------------------------------------------- Hands' life.

    /**
     * Whether a blow may hurt one of this cast's hands: not the caster's own, nor the ultimate's, nor that of anyone
     * (or anything) the caster could not hurt either (their pets, players they may not fight); blows nobody struck
     * (fire, falling) do not count, except those nothing withstands.
     */
    public boolean mayHurtHand(DamageSource source) {
        if (ended() || source.isOf(DAMAGE)) {
            return false;
        }
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        Entity attacker = source.getAttacker();
        if (attacker == null) {
            return source.getSource() != null;
        }
        return attacker != owner && RangerHits.canHurt(owner, attacker);
    }

    /** One of this cast's hands was broken: whoever it held is let go, and a hand holding with it sinks. */
    public void onHandBroken(AbyssHandEntity entity) {
        for (Hand hand : clutch) {
            if (hand.entity == entity && !hand.done) {
                hand.brokeAt = age;
                return;
            }
        }
        for (Grasp grasp : grasps) {
            for (Hand hand : grasp.hands) {
                if (hand.entity == entity && !hand.done) {
                    hand.brokeAt = age;
                    if (hand.hold != null && !hand.hold.released) {
                        release(grasp, hand.hold, true);
                    }
                    return;
                }
            }
        }
        for (Hand hand : cage) {
            if (hand.entity == entity && !hand.done) {
                hand.brokeAt = age;
                return;
            }
        }
    }

    private void reach(Hand hand, @Nullable LivingEntity foe) {
        if (hand.entity != null && !hand.entity.isRemoved() && !hand.entity.broken()) {
            hand.entity.reachFor(foe);
        }
    }

    private void sink(Hand hand) {
        if (hand.sinkFrom >= 0 || hand.brokeAt >= 0 || hand.entity == null) {
            return;
        }
        hand.sinkFrom = age;
        hand.entity.act(HandAction.SINK, true);
    }

    private void discard(Hand hand) {
        hand.done = true;
        if (hand.entity != null && !hand.entity.isRemoved()) {
            hand.entity.discard();
        }
    }

    /** Discards every hand still there (the end of the cast's own timeline). */
    private void discardAll() {
        for (AbyssHandEntity entity : spawned) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
        spawned.clear();
        grasps.clear();
        cage.clear();
        clutch.clear();
        claimed.clear();
        caged.clear();
    }

    /** Hands standing or about to rise. */
    private int liveHands() {
        spawned.removeIf(Entity::isRemoved);
        int pending = 0;
        for (Grasp grasp : grasps) {
            if (age < grasp.riseTick) {
                pending += grasp.hands.size();
            }
        }
        for (Hand hand : cage) {
            if (hand.entity == null && !hand.done) {
                pending++;
            }
        }
        return spawned.size() + pending;
    }

    // ------------------------------------------------------------------------------------------- Foes.

    /** Whether a creature may be grabbed now: a foe, not already claimed, free to be grabbed again, in limits. */
    private boolean catchable(LivingEntity creature) {
        if (!valid(creature) || claimed.contains(creature.getId()) || !regrab.ready(creature.getId(), age)) {
            return false;
        }
        if (creature instanceof PlayerEntity) {
            return config.grabPlayers && playerLimit > 0;
        }
        return !boss(creature) || bossLimit > 0;
    }

    /** Whether a creature is still there to be held: alive, in this world, and still the caster's foe. */
    private boolean valid(LivingEntity creature) {
        return creature.isAlive() && !creature.isRemoved() && creature.getWorld() == world
                && RangerHits.isFoe(owner, creature);
    }

    private static GraspTarget sortOf(LivingEntity creature) {
        if (creature instanceof PlayerEntity) {
            return GraspTarget.PLAYER;
        }
        return boss(creature) ? GraspTarget.BOSS : GraspTarget.CREATURE;
    }

    /** Whether a creature is a boss: the dragon, the wither, other mods' bosses, anything with a boss's health. */
    private static boolean boss(LivingEntity creature) {
        return creature instanceof EnderDragonEntity || creature instanceof WitherEntity
                || creature.getType().isIn(BOSSES) || creature.getMaxHealth() >= BOSS_HEALTH;
    }

    /** Hurts a foe, unless something of this cast already hurt it on this tick. */
    private void hurt(LivingEntity foe, float damage) {
        if (damage > 0.0f && RangerHits.isFoe(owner, foe) && tickHits.first(age, foe.getId())) {
            foe.damage(source(), damage);
        }
    }

    /** Draws a held foe towards where the hands keep it (not at all if {@code effect} is 0: a boss). */
    private static void steer(LivingEntity foe, Vec3d goal, double effect) {
        if (!(effect > 0.0)) {
            return;
        }
        Vec3d velocity = goal.subtract(foe.getPos()).multiply(HOLD_GAIN * effect);
        double speed = velocity.length();
        if (speed > MAX_HOLD_SPEED) {
            velocity = velocity.multiply(MAX_HOLD_SPEED / speed);
        }
        foe.setVelocity(velocity);
        foe.velocityModified = true;
        foe.fallDistance = 0.0f;
    }

    /** The share of a throw a foe takes by its mass and knockback resistance. */
    private static double massShare(LivingEntity foe) {
        return MassKnockback.share(MassKnockback.mass(foe.getWidth(), foe.getHeight()),
                foe.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE));
    }

    // ------------------------------------------------------------------------------------------- Geometry.

    private Vec3d ringPoint(double angle, double radius, double y) {
        return new Vec3d(target.x + Math.cos(angle) * radius, y, target.z + Math.sin(angle) * radius);
    }

    private double angleOf(Vec3d point) {
        return Math.atan2(point.z - target.z, point.x - target.x);
    }

    private static double horizontalDistance(Vec3d a, Vec3d b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** The yaw, degrees, of something at {@code from} facing {@code to}. */
    private static float yaw(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        if (dx * dx + dz * dz < 1.0e-6) {
            return 0.0f;
        }
        return (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
    }

    private static double smooth(double share) {
        double clamped = MathHelper.clamp(share, 0.0, 1.0);
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }

    @Override
    protected BurstRules rules(int tier) {
        return new BurstRules(0.0f, 0.0, 0.0, 0.0, 0, 0.0f);
    }
}
