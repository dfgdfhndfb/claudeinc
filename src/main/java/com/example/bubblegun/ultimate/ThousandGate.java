package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.RangerNetworking;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.GateMode;
import com.example.bubblegun.ranger.core.ImpactKind;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.example.bubblegun.summoner.whip.WhipTargets;
import com.example.bubblegun.ultimate.core.GateArchetype;
import com.example.bubblegun.ultimate.core.GateTargeting;
import com.example.bubblegun.ultimate.core.GateVolley;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Part;
import com.example.bubblegun.ultimate.core.ThousandGatePlan.Phase;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * GATE OF A THOUSAND BUBBLES — THE CELESTIAL BARRAGE. Magic portals open over the caster and high round the target
 * area, the large ones first and one by one, then the small ones ({@link ThousandGatePlan}, which clients build
 * from the same numbers to draw them). The portals then loose hundreds of bubble weapons of six kinds
 * ({@link GateArchetype}) in four patterns — a single target, a barrage, a narrowing spiral, a rain from above —
 * and finally charge, gather their last shots into formations in front of the large portals and release them all
 * at once: the Judgment, whose landing floods the area with foam and bubbly liquid and throws a last cascade of
 * small bubbles.
 *
 * <p>The shots are real ranger projectiles ({@link RangerProjectileEntity}), so they hit, pierce, home and burst
 * like any other; this cast only decides where they start, where they go and how many fly. It never looses more
 * than {@code gate.maxShots} nor keeps more than {@code gate.maxActiveShots} in flight (split children included),
 * aims only at foes within {@code gate.seekRange} of the target that a portal can see (else it bombards the area),
 * and fades any shot that strays out of bounds or whose homing has no foe left. The abyssal spheres' pull and
 * whirlpools are the cast's own: they spare bosses the pull and hurt them less.
 */
public final class ThousandGate extends ActiveUltimate {

    /** The weapon id the cast's shots carry: no ranger weapon has it, so clients draw them in their own styles. */
    public static final String SHOT_ID = UltimateKind.THOUSAND_GATE.id();

    /** The most shots loosed in one tick (a pattern that fell behind catches up at this pace). */
    private static final int MAX_SHOTS_PER_TICK = 4;
    /** The knockback of a shot's hit. */
    private static final float SHOT_KNOCKBACK = 0.25f;
    /** How often the list of foes is renewed, ticks. */
    private static final int FOES_REFRESH_TICKS = 5;
    /** The most foes a shot weighs up (the best ones), so a crowd does not cost a raycast for each. */
    private static final int MAX_CANDIDATES = 12;
    /** Shots leave a portal this far in front of its membrane, blocks. */
    private static final double MUZZLE_AHEAD = 0.3;
    /** Shots with no foe to go after land within this share of the area's radius round the target. */
    private static final double BOMBARD_SHARE = 0.85;
    /** The spiral: how far off the line to the target its shots start, degrees, for a shot of speed 1. */
    private static final double SPIRAL_OFFSET_DEGREES = 34.0;
    /** The rain: shots leave an area portal within this distance of its centre, blocks. */
    private static final double RAIN_SPAWN_JITTER = 1.2;
    /** The rain without area portals falls from this high over the target, blocks. */
    private static final double RAIN_FALLBACK_HEIGHT = 12.0;
    /** A homing shot that went after a foe fades this long after the last foe is gone, ticks. */
    private static final int HOMING_GRACE_TICKS = 10;
    /** A tracked shot is forgotten this long after its flight should have ended, whatever happened, ticks. */
    private static final int TRACKING_SLACK_TICKS = 10;
    /** How long a hit split's children fly ({@code RangerProjectileEntity}'s split lifetime), ticks. */
    private static final int HIT_SPLIT_FLIGHT_TICKS = 24;

    /** An abyssal sphere in flight drags foes within this radius towards it, this hard, every few ticks. */
    private static final double ABYSS_PULL_RADIUS = 4.0;
    private static final double ABYSS_PULL_STRENGTH = 0.08;
    private static final int ABYSS_PULL_EVERY = 2;
    /** The whirlpool an abyssal sphere opens where it bursts. */
    private static final double WHIRL_RADIUS = 3.0;
    private static final int WHIRL_TICKS = 30;
    private static final int WHIRL_PULSE_TICKS = 10;
    private static final double WHIRL_PULL = 0.14;
    /** Each whirlpool pulse hurts for this share of the abyssal damage. */
    private static final float WHIRL_DAMAGE_SHARE = 0.25f;
    private static final int MAX_WHIRLS = 8;
    /** Bosses take this share of the whirlpools' damage (and are never pulled). */
    private static final float BOSS_SHARE = 0.6f;

    /** The charge: the Judgment's shots leave their portals within this first share of it. */
    private static final double CHARGE_SPAWN_SHARE = 0.6;
    /** Gathered shots reach their places this many ticks before the release. */
    private static final int HOLD_MARGIN_TICKS = 1;
    /**
     * The shortest glide from a portal to a formation, ticks (the shortest charge, 5 ticks, still gathers a few
     * shots).
     */
    private static final int MIN_GLIDE_TICKS = 2;
    /** The Judgment's landing: its puddle, spill and pool. */
    private static final double JUDGMENT_PUDDLE = 2.8;
    private static final int JUDGMENT_SPILL_CELLS = 140;
    private static final int JUDGMENT_POOL_SOURCES = 8;
    private static final double JUDGMENT_POOL_RADIUS = 3.0;
    /** The Judgment's landing throws this many small cascade bubbles, which burst into the final swarm. */
    private static final int JUDGMENT_BUBBLES = 6;
    private static final int JUDGMENT_SWARM_PER_BUBBLE = 4;
    private static final float SWARM_DAMAGE = 1.5f;
    /** The landing is taken to come at least this long after the release, and well within the Judgment, ticks. */
    private static final int MIN_LANDING_TICKS = 6;
    private static final int LANDING_MARGIN_TICKS = 8;
    /** After everything has landed the area settles this long before the end, ticks. */
    private static final int SETTLE_TICKS = 30;
    /** The longest the last cascade may run, ticks. */
    private static final int CASCADE_LIMIT = 20 * 20;

    private final UltimateConfig.Gate config;
    private final ThousandGatePlan plan;
    private final int planSeed;
    private final Vec3d eye;
    private final Vec3d direction;
    private final GateVolley.Load load;
    private final int[] patternShots;
    private final int judgmentShots;
    private final boolean puddles;
    private final List<Shot> shots = new ArrayList<>();
    private final List<Whirl> whirls = new ArrayList<>();
    private final Map<Integer, Integer> assigned = new HashMap<>();
    private List<LivingEntity> foes = new ArrayList<>();
    /** The tick the foes were last listed (so the first tick lists them). */
    private int foesAt = -FOES_REFRESH_TICKS;
    private int[] timings = new int[0];
    private int patternFired;
    private int primary = -1;
    private int portalCursor;
    private int judgmentSpawned;
    private int released = -1;
    private int settledAt = -1;

    /** One of the cast's shots in flight. */
    private static final class Shot {
        final RangerProjectileEntity entity;
        final GateArchetype archetype;
        final boolean judgment;
        final int lifetime;
        int firedAt;
        double startDistance;
        boolean seeking;
        boolean gliding;
        /** Whether the cast faded it (so its disappearance is no burst). */
        boolean faded;
        int arriveTick;

        Shot(RangerProjectileEntity entity, GateArchetype archetype, boolean judgment, int lifetime, int firedAt,
             double startDistance, boolean seeking) {
            this.entity = entity;
            this.archetype = archetype;
            this.judgment = judgment;
            this.lifetime = lifetime;
            this.firedAt = firedAt;
            this.startDistance = startDistance;
            this.seeking = seeking;
        }

        int weight() {
            return 1 + archetype.children(judgment);
        }
    }

    /** A whirlpool an abyssal sphere opened. */
    private record Whirl(Vec3d centre, int untilTick) {
    }

    /** Where a shot goes: a point, and the foe it went after (null when it bombards the area). */
    private record Aim(Vec3d point, @Nullable LivingEntity foe) {
    }

    public ThousandGate(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.THOUSAND_GATE, castId, target, seed, JUDGMENT_BUBBLES,
                JUDGMENT_BUBBLES * JUDGMENT_SWARM_PER_BUBBLE);
        this.config = UltimateConfig.get().gate;
        this.planSeed = (int) (seed ^ (seed >>> 32));
        this.eye = owner.getEyePos();
        Vec3d toTarget = target.subtract(eye);
        // Clients get the direction as floats: the plan is made from exactly what they will see.
        this.direction = new Vec3d((float) toTarget.x, (float) toTarget.y, (float) toTarget.z);
        Point eyePoint = point(eye);
        Point aimed = point(eye.add(direction));
        this.plan = ThousandGatePlan.plan(planSeed, eyePoint, ThousandGatePlan.yawToward(eyePoint, aimed), aimed,
                UltimateConfig.ticks(config.patternSeconds), UltimateConfig.ticks(config.chargeSeconds),
                config.largePortals, config.smallPortals);
        this.load = new GateVolley.Load(config.maxActiveShots, config.maxShots);
        this.judgmentShots = GateVolley.judgmentShots(config.maxShots, config.maxActiveShots, plan.formations());
        this.patternShots = GateVolley.patternShots(config.maxShots, judgmentShots);
        this.puddles = UltimateConfig.get().world.puddles;
    }

    @Override
    protected int maxTicks() {
        return plan.endTick() + GateArchetype.MAX_LIFETIME + CASCADE_LIMIT + SETTLE_TICKS;
    }

    @Override
    public boolean cancellable() {
        return age < plan.firstPatternTick();
    }

    @Override
    protected boolean step() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        if (age == 0) {
            sendTimed(UltimateStage.CAST, eye, direction, planSeed, 0.0f,
                    plan.phase(Part.SINGLE).ticks(), plan.phase(Part.CHARGE).ticks(), plan.largePortals().size(),
                    plan.portals().size() - plan.largePortals().size(), (float) config.areaRadius);
        }
        prune();
        refreshFoes();
        Phase phase = plan.phaseAt(age);
        if (phase != null) {
            if (age == phase.startTick()) {
                begin(phase, up);
            }
            switch (phase.part()) {
                case SINGLE, BARRAGE, SPIRAL, RAIN -> firePattern(phase);
                case CHARGE -> gather(phase);
                case JUDGMENT -> {
                    if (age == phase.startTick()) {
                        release(up);
                    }
                }
            }
        }
        holdArrivals();
        guardShots();
        tickWhirls();
        if (age >= plan.endTick() && settledAt < 0 && shots.isEmpty() && whirls.isEmpty() && cascadeDone()) {
            settledAt = age;
            send(UltimateStage.SETTLE, target, up, 0, (float) config.areaRadius);
        }
        return settledAt >= 0 && age >= settledAt + SETTLE_TICKS;
    }

    /** A part of the cast begins: clients are told, the pattern's shots are timed and its foes forgotten. */
    private void begin(Phase phase, Vec3d up) {
        Part part = phase.part();
        assigned.clear();
        patternFired = 0;
        portalCursor = 0;
        primary = -1;
        if (part == Part.CHARGE) {
            send(UltimateStage.GATE_CHARGE, target, up, 0, phase.ticks() / 20.0f);
            int window = Math.max(1, (int) Math.round(phase.ticks() * CHARGE_SPAWN_SHARE));
            timings = GateVolley.timings(Math.min(judgmentShots, load.left()), window);
            return;
        }
        if (part == Part.JUDGMENT) {
            timings = new int[0];
            return;
        }
        GateMode mode = part.mode() == null ? GateMode.SINGLE : part.mode();
        send(UltimateStage.GATE_PATTERN, target, up, mode.ordinal(), phase.ticks() / 20.0f);
        timings = GateVolley.timings(patternShots[part.ordinal()], phase.ticks());
    }

    // ------------------------------------------------------------------------------------------------ Patterns.

    /** Looses the shots a pattern owes by now, as far as the limits allow. */
    private void firePattern(Phase phase) {
        int elapsed = age - phase.startTick();
        int firedNow = 0;
        while (patternFired < timings.length && timings[patternFired] <= elapsed && firedNow < MAX_SHOTS_PER_TICK) {
            if (!fireOne(phase.part(), patternFired)) {
                return;
            }
            patternFired++;
            firedNow++;
        }
    }

    /** Looses one shot of a pattern; false if the limits hold it back for now (it is tried again later). */
    private boolean fireOne(Part part, int number) {
        GateArchetype archetype = GateArchetype.pick(part, SpecialGeometry.noise(planSeed,
                10_000 * (part.ordinal() + 1) + number));
        if (!load.mayFire(age, liveWeight(), 1 + archetype.children(false))) {
            return false;
        }
        if (part == Part.SINGLE || part == Part.SPIRAL) {
            choosePrimary();
        }
        Vec3d from;
        Aim aim;
        Vec3d velocity;
        ProjectileTraits traits = archetype.traits(false, puddles, config.seekRange);
        int lifetime = archetype.lifetime(config.seekRange);
        switch (part) {
            case RAIN -> {
                from = rainSpot();
                aim = number % 2 == 0 ? aimAtFoe(from, -1, true, false, archetype.speed()) : bombard();
                velocity = vec(GateTargeting.launchVelocity(point(from), point(aim.point()), archetype.speed(),
                        archetype.gravity(false), lifetime));
            }
            case SPIRAL -> {
                ThousandGatePlan.Portal portal = nextPortal(ThousandGatePlan.Anchor.CASTER);
                from = muzzle(portal);
                aim = aimAtFoe(from, primary, false, true, archetype.speed());
                double offset = SPIRAL_OFFSET_DEGREES * Math.min(1.0, 1.0 / archetype.speed());
                Point heading = ThousandGatePlan.spiralDirection(point(aim.point().subtract(from)), number, offset,
                        portal.spin());
                velocity = vec(heading).multiply(archetype.speed());
                // The shot curls back onto its aim (the projectile's converging arc), so the spiral narrows.
                traits = traits.merge(ProjectileTraits.builder().converge().build());
            }
            default -> {
                ThousandGatePlan.Portal portal = nextPortal(null);
                from = muzzle(portal);
                aim = part == Part.SINGLE ? aimAtFoe(from, primary, false, true, archetype.speed())
                        : aimAtFoe(from, -1, true, true, archetype.speed());
                velocity = vec(GateTargeting.launchVelocity(point(from), point(aim.point()), archetype.speed(),
                        archetype.gravity(false), lifetime));
            }
        }
        if (velocity.lengthSquared() < 1.0e-8) {
            velocity = aim.point().subtract(from).lengthSquared() < 1.0e-8 ? new Vec3d(0.0, -archetype.speed(), 0.0)
                    : aim.point().subtract(from).normalize().multiply(archetype.speed());
        }
        // A shot the world refuses (an unloaded spot) is passed over, not retried: the pattern moves on.
        launch(archetype, false, from, velocity, traits, lifetime, aim);
        return true;
    }

    /** The next portal of an anchor that is open (round them in turn); any open portal if none of it is. */
    private ThousandGatePlan.Portal nextPortal(@Nullable ThousandGatePlan.Anchor anchor) {
        List<ThousandGatePlan.Portal> ready = plan.readyPortals(age, anchor);
        if (ready.isEmpty()) {
            ready = plan.readyPortals(age, null);
        }
        if (ready.isEmpty()) {
            // Patterns start once the large portals are open, so this is only a guard: the first portal.
            return plan.portals().get(0);
        }
        return ready.get(Math.floorMod(portalCursor++, ready.size()));
    }

    /** Where a rain shot starts: just under an open area portal, or high over the target if there is none. */
    private Vec3d rainSpot() {
        List<ThousandGatePlan.Portal> ready = plan.readyPortals(age, ThousandGatePlan.Anchor.AREA);
        if (ready.isEmpty()) {
            Point spot = SpecialGeometry.inDisc(point(target), config.areaRadius * 0.5, planSeed,
                    20_000 + portalCursor++);
            return new Vec3d(spot.x(), target.y + RAIN_FALLBACK_HEIGHT, spot.z());
        }
        ThousandGatePlan.Portal portal = ready.get(Math.floorMod(portalCursor++, ready.size()));
        double jitterX = (random.nextDouble() - 0.5) * 2.0 * RAIN_SPAWN_JITTER;
        double jitterZ = (random.nextDouble() - 0.5) * 2.0 * RAIN_SPAWN_JITTER;
        return muzzle(portal).add(jitterX, 0.0, jitterZ);
    }

    private static Vec3d muzzle(ThousandGatePlan.Portal portal) {
        return vec(portal.centre()).add(vec(portal.facing()).multiply(MUZZLE_AHEAD));
    }

    // ------------------------------------------------------------------------------------------- The Judgment.

    /** The charge: the Judgment's shots leave the portals and glide, slowing, into their formations. */
    private void gather(Phase phase) {
        int arriveTick = plan.judgmentTick() - HOLD_MARGIN_TICKS;
        int elapsed = age - phase.startTick();
        int firedNow = 0;
        while (judgmentSpawned < timings.length && timings[judgmentSpawned] <= elapsed
                && firedNow < MAX_SHOTS_PER_TICK && arriveTick - age >= MIN_GLIDE_TICKS) {
            GateArchetype archetype = GateArchetype.pick(Part.JUDGMENT, SpecialGeometry.noise(planSeed,
                    90_000 + judgmentSpawned));
            if (!archetype.holdable()) {
                archetype = GateArchetype.PRISM;
            }
            if (!load.mayFire(age, liveWeight(), 1 + archetype.children(true))) {
                return;
            }
            int formations = Math.max(1, plan.formations());
            Vec3d slot = vec(plan.formationSlot(judgmentSpawned % formations, judgmentSpawned / formations));
            Vec3d from = muzzle(nextPortal(null));
            int glide = arriveTick - age;
            Vec3d velocity = slot.subtract(from).multiply(1.0 / glide);
            int lifetime = Math.min(RangerLimits.MAX_PROJECTILE_LIFETIME,
                    plan.judgmentTick() - age + archetype.lifetime(config.seekRange));
            Shot shot = launch(archetype, true, from, velocity, archetype.traits(true, puddles, config.seekRange),
                    lifetime, new Aim(slot, null));
            if (shot != null) {
                shot.gliding = true;
                shot.arriveTick = arriveTick;
            }
            judgmentSpawned++;
            firedNow++;
        }
    }

    /** Gathered shots that reached their places stop there and wait. */
    private void holdArrivals() {
        for (Shot shot : shots) {
            if (shot.gliding && age >= shot.arriveTick && released < 0) {
                shot.gliding = false;
                shot.entity.setVelocity(Vec3d.ZERO);
                shot.entity.velocityModified = true;
            }
        }
    }

    /** The synchronized release: every gathered shot goes at once, spread over the foes in sight. */
    private void release(Vec3d up) {
        released = age;
        int count = 0;
        double flight = 0.0;
        for (Shot shot : shots) {
            if (!shot.judgment || shot.entity.isRemoved()) {
                continue;
            }
            Vec3d from = shot.entity.getPos();
            double speed = shot.archetype.speed();
            Aim aim = aimAtFoe(from, -1, true, true, speed);
            Vec3d velocity = vec(GateTargeting.launchVelocity(point(from), point(aim.point()), speed, 0.0,
                    shot.lifetime));
            if (velocity.lengthSquared() < 1.0e-8) {
                velocity = new Vec3d(0.0, -speed, 0.0);
            }
            shot.gliding = false;
            shot.firedAt = age;
            shot.startDistance = from.distanceTo(target);
            shot.seeking = aim.foe() != null;
            shot.entity.setVelocity(velocity);
            shot.entity.velocityModified = true;
            flight += from.distanceTo(aim.point()) / speed;
            count++;
        }
        send(UltimateStage.GATE_JUDGMENT, target, up, count, (float) config.areaRadius);
        int landing = count == 0 ? MIN_LANDING_TICKS : (int) Math.round(flight / count);
        landing = MathHelper.clamp(landing, MIN_LANDING_TICKS, ThousandGatePlan.JUDGMENT_TICKS - LANDING_MARGIN_TICKS);
        later(landing, this::judgmentLands);
    }

    /** The Judgment lands: foam and bubbly liquid spread over the area and a last cascade of bubbles flies out. */
    private void judgmentLands() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        impact(target, config.areaRadius);
        if (puddles) {
            SoapPuddles.spread(world, target, JUDGMENT_PUDDLE);
            int wet = Spills.spill(world, target.add(0.0, 0.5, 0.0), JUDGMENT_SPILL_CELLS, config.areaRadius);
            if (wet > 0) {
                send(UltimateStage.SPILL, target, up, wet, (float) config.areaRadius);
            }
        }
        BlockPos ground = Craters.ground(world, target.add(0.0, 0.5, 0.0));
        if (ground != null) {
            SolutionPools.pour(world, owner, ground.up(), JUDGMENT_POOL_RADIUS, JUDGMENT_POOL_SOURCES);
        }
        int thrown = launch(target, 2, JUDGMENT_BUBBLES, new double[]{0.25, 0.5}, new double[]{0.35, 0.6});
        if (thrown > 0) {
            send(UltimateStage.MULTIPLY_LAUNCH, target, up, thrown, 0.0f);
        }
    }

    // ------------------------------------------------------------------------------------------------- Aiming.

    /**
     * Aims a shot from {@code from}: at a foe it can see (the pattern's chosen one, or spread over them), led a
     * little ahead of its movement; at a point of the area if none is in sight.
     *
     * @param preferred the pattern's chosen foe's id, or −1
     * @param spread    whether to spread shots over the foes
     * @param needSight whether the foe must be in sight of {@code from} (the rain falls from above, so it does not)
     * @param speed     the shot's speed, blocks per tick (how far ahead to lead)
     */
    private Aim aimAtFoe(Vec3d from, int preferred, boolean spread, boolean needSight, double speed) {
        List<LivingEntity> pool = candidatePool();
        int picked = GateTargeting.pick(candidates(pool, from, needSight), preferred, spread);
        if (picked < 0) {
            return bombard();
        }
        LivingEntity foe = pool.get(picked);
        assigned.merge(foe.getId(), 1, Integer::sum);
        Vec3d middle = middle(foe);
        Point led = GateTargeting.lead(point(middle), point(foe.getVelocity()), from.distanceTo(middle), speed);
        return new Aim(vec(led), foe);
    }

    /** A point of the area to bombard. */
    private Aim bombard() {
        float angle = random.nextFloat() * MathHelper.TAU;
        double reach = Math.sqrt(random.nextDouble()) * config.areaRadius * BOMBARD_SHARE;
        return new Aim(target.add(MathHelper.cos(angle) * reach, 0.5, MathHelper.sin(angle) * reach), null);
    }

    /**
     * Keeps the single-target foe while it is still among the foes (alive, within the seek range); else picks the
     * best one the caster can see, else the best one at all, else none.
     */
    private void choosePrimary() {
        for (LivingEntity foe : foes) {
            if (foe.getId() == primary) {
                return;
            }
        }
        primary = GateTargeting.primary(candidates(candidatePool(), eye, true), -1);
    }

    /** The foes a shot weighs up: the best {@link #MAX_CANDIDATES}. */
    private List<LivingEntity> candidatePool() {
        return foes.size() > MAX_CANDIDATES ? foes.subList(0, MAX_CANDIDATES) : foes;
    }

    /** The foes of a pool as candidates for a shot from {@code from}, in the same order. */
    private List<GateTargeting.Candidate> candidates(List<LivingEntity> pool, Vec3d from, boolean needSight) {
        List<GateTargeting.Candidate> candidates = new ArrayList<>(pool.size());
        for (LivingEntity foe : pool) {
            boolean visible = !needSight || sees(from, middle(foe));
            candidates.add(new GateTargeting.Candidate(foe.getId(), foe.getPos().distanceTo(target), visible,
                    assigned.getOrDefault(foe.getId(), 0)));
        }
        return candidates;
    }

    /** Renews the list of foes within the seek range of the target, best first (dead ones never count). */
    private void refreshFoes() {
        if (age - foesAt < FOES_REFRESH_TICKS) {
            foes.removeIf(foe -> foe.isRemoved() || !foe.isAlive());
            return;
        }
        foesAt = age;
        foes = new ArrayList<>(RangerHits.targets(world, owner, target, config.seekRange));
    }

    /** Whether nothing solid stands between two points. */
    private boolean sees(Vec3d from, Vec3d to) {
        return world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, owner)).getType() == HitResult.Type.MISS;
    }

    private static Vec3d middle(LivingEntity foe) {
        return foe.getPos().add(0.0, foe.getHeight() * 0.5, 0.0);
    }

    // ------------------------------------------------------------------------------------------- Shots in flight.

    /** Looses one projectile and keeps track of it; null if the world would not take it. */
    @Nullable
    private Shot launch(GateArchetype archetype, boolean judgment, Vec3d from, Vec3d velocity,
                        ProjectileTraits traits, int lifetime, Aim aim) {
        int children = archetype.children(judgment);
        SplitBudget budget = children > 0 ? new SplitBudget(1, children) : SplitBudget.none();
        float damage = damage(archetype) * (judgment ? (float) config.judgmentMultiplier : 1.0f);
        RangerProjectileEntity projectile = RangerProjectileEntity.launch(world, owner, from, velocity,
                new RangerProjectileEntity.Launch(SHOT_ID, null, damage, archetype.gravity(judgment), traits,
                        archetype.visual(), archetype.scale(), lifetime, SHOT_KNOCKBACK, 1.0f, budget, 0),
                aim.point());
        if (world.getEntityById(projectile.getId()) != projectile) {
            // The world refused it (an unloaded spot): nothing flies, nothing is counted.
            return null;
        }
        load.fired();
        Shot shot = new Shot(projectile, archetype, judgment, lifetime, age, from.distanceTo(target),
                aim.foe() != null);
        shots.add(shot);
        return shot;
    }

    /** The damage of a weapon's hit, from the config. */
    private float damage(GateArchetype archetype) {
        return switch (archetype) {
            case LANCE -> config.lanceDamage;
            case PRISM -> config.orbDamage;
            case ABYSS -> config.abyssDamage;
            case FOAM -> config.foamDamage;
            case HOMING -> config.homingDamage;
            case CLUSTER -> config.clusterDamage;
        };
    }

    /** What the live shots weigh together (each one plus the projectiles it may split into). */
    private int liveWeight() {
        int weight = 0;
        for (Shot shot : shots) {
            weight += shot.weight();
        }
        return weight;
    }

    /**
     * Forgets shots that are gone: an abyssal sphere that burst opens its whirlpool, and the children a split shot
     * may have made stay counted while they can still fly.
     */
    private void prune() {
        Iterator<Shot> iterator = shots.iterator();
        while (iterator.hasNext()) {
            Shot shot = iterator.next();
            RangerProjectileEntity entity = shot.entity;
            boolean overdue = age - shot.firedAt > shot.lifetime + TRACKING_SLACK_TICKS;
            if (!entity.isRemoved() && !overdue) {
                continue;
            }
            iterator.remove();
            if (overdue && !entity.isRemoved()) {
                fade(shot);
                continue;
            }
            Entity.RemovalReason reason = entity.getRemovalReason();
            boolean burst = !shot.faded && reason != null && reason.shouldDestroy() && entity.age < shot.lifetime;
            if (burst && shot.archetype == GateArchetype.ABYSS) {
                openWhirl(entity.getPos());
            }
            int children = shot.archetype.children(shot.judgment);
            if (children > 0) {
                int flight = shot.archetype == GateArchetype.CLUSTER
                        ? Math.max(1, shot.lifetime - GateArchetype.CLUSTER_SPLIT_TICKS) : HIT_SPLIT_FLIGHT_TICKS;
                load.reserve(children, age + flight);
            }
        }
    }

    /**
     * Keeps the shots in bounds: a shot that strayed out of the allowed region fades, so does a homing shot whose
     * foes are all gone; abyssal spheres in flight drag foes towards them.
     */
    private void guardShots() {
        boolean pullNow = age % ABYSS_PULL_EVERY == 0;
        for (Shot shot : shots) {
            RangerProjectileEntity entity = shot.entity;
            if (entity.isRemoved() || shot.gliding || shot.judgment && released < 0) {
                continue;
            }
            Vec3d at = entity.getPos();
            boolean stray = GateTargeting.outOfBounds(at.distanceTo(target), shot.startDistance, config.seekRange);
            boolean lost = shot.archetype == GateArchetype.HOMING && shot.seeking && foes.isEmpty()
                    && age - shot.firedAt > HOMING_GRACE_TICKS;
            if (stray || lost) {
                fade(shot);
                continue;
            }
            if (pullNow && shot.archetype == GateArchetype.ABYSS) {
                for (LivingEntity foe : RangerHits.around(world, owner, at, ABYSS_PULL_RADIUS)) {
                    if (pullable(foe)) {
                        RangerHits.pull(foe, at, ABYSS_PULL_STRENGTH);
                    }
                }
            }
        }
    }

    /** A shot fades out where it is, harmlessly (clients see it fizzle). */
    private static void fade(Shot shot) {
        RangerProjectileEntity entity = shot.entity;
        shot.faded = true;
        RangerNetworking.impact(entity, ImpactKind.EXPIRE, entity.getPos(), entity.getVelocity(), null, 0);
        entity.discard();
    }

    // ------------------------------------------------------------------------------------------- Whirlpools.

    private void openWhirl(Vec3d at) {
        if (whirls.size() >= MAX_WHIRLS) {
            whirls.remove(0);
        }
        whirls.add(new Whirl(at, age + WHIRL_TICKS));
    }

    /** The whirlpools drag foes in (never bosses nor players) and hurt them in pulses (bosses less). */
    private void tickWhirls() {
        Iterator<Whirl> iterator = whirls.iterator();
        while (iterator.hasNext()) {
            Whirl whirl = iterator.next();
            if (age >= whirl.untilTick()) {
                iterator.remove();
                continue;
            }
            boolean pulse = (whirl.untilTick() - age) % WHIRL_PULSE_TICKS == 0;
            int strike = pulse ? newStrike() : 0;
            float damage = config.abyssDamage * WHIRL_DAMAGE_SHARE;
            for (LivingEntity foe : RangerHits.around(world, owner, whirl.centre(), WHIRL_RADIUS)) {
                if (age % ABYSS_PULL_EVERY == 0 && pullable(foe)) {
                    RangerHits.pull(foe, whirl.centre(), WHIRL_PULL);
                }
                if (pulse && damage > 0.0f && ledger.first(strike, foe.getId())) {
                    foe.damage(source(), WhipTargets.isBoss(foe) ? damage * BOSS_SHARE : damage);
                }
            }
            if (pulse) {
                VisualFx.burst(world, whirl.centre(), ParticleTypes.REVERSE_PORTAL, 8, WHIRL_RADIUS * 0.4, 0.05);
                VisualFx.ring(world, whirl.centre().add(0.0, 0.2, 0.0), WHIRL_RADIUS * 0.8,
                        BubbleParticles.GLOWING_BUBBLE.of(Element.ABYSSAL.color()), 10, -0.08);
            }
        }
    }

    /** Whether the gate's pulls may move a foe: never a boss, never a player. */
    private static boolean pullable(LivingEntity foe) {
        return !(foe instanceof PlayerEntity) && !WhipTargets.isBoss(foe);
    }

    // ------------------------------------------------------------------------------------------------- Cascade.

    @Override
    protected BurstRules rules(int tier) {
        double puddle = puddles ? 1.0 : 0.0;
        if (tier == 1) {
            return new BurstRules(config.orbDamage, 3.0, 0.0, puddle * 1.6, JUDGMENT_SWARM_PER_BUBBLE,
                    SWARM_DAMAGE);
        }
        return new BurstRules(config.foamDamage * 0.5f, 2.2, 0.0, puddle, JUDGMENT_SWARM_PER_BUBBLE, SWARM_DAMAGE);
    }

    // ------------------------------------------------------------------------------------------------- Helpers.

    private static Point point(Vec3d vec) {
        return new Point(vec.x, vec.y, vec.z);
    }

    private static Vec3d vec(Point point) {
        return new Vec3d(point.x(), point.y(), point.z());
    }
}
