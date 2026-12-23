package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.SoapCraters;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.MassKnockback;
import com.example.bubblegun.ultimate.core.OceanTimeline;
import com.example.bubblegun.ultimate.core.OceanWave;
import com.example.bubblegun.ultimate.core.TickHits;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.entity.CascadeBubbleEntity;
import com.example.bubblegun.ultimate.world.BubbleTerrain;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.ultimate.world.WorldWork;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * OCEAN GOD — WRATH OF THE ENDLESS TIDE. The caster raises a hand and awakens the ocean (a thin soap film spreads
 * round their feet), the Ocean Gate, a colossal arch of held water, forms over the wave's start, and the wave breaks
 * out of it and rolls towards the target: its crest hurts and hurls every foe it sweeps once (less for heavy
 * bodies), slows them, washes plants away, foams the ground over and leaves pools of soap solution in its wake,
 * whose bubble pressure keeps hurting foes standing in it for a while. When it reaches its end or a wall at least
 * {@link OceanWave#WALL_HEIGHT} blocks high across the middle of its front, it rears and crashes down: a wide
 * shock of water, a soapy crater (if blocks may change), big bubbles flung out, secondary jets bursting round the
 * crash, and puddles and pools that dry up.
 *
 * <p>Three kinds of damage: the crest's blow (once per foe, {@code waveDamage}), the crash and the jets, and the
 * foam's pressure ({@code pressureDamage} per second). No creature takes full damage twice on one tick
 * ({@link TickHits}). Timings come from {@link OceanTimeline}, shared with the clients; the server only tells them
 * the stages.
 */
public final class OceanGod extends ActiveUltimate {

    /** Big bubbles the crash flings out (the cascade's large ones; their bursts throw no more). */
    private static final int CRASH_BUBBLES = 6;
    private static final double[] BUBBLE_HORIZONTAL = {0.25, 0.55};
    private static final double[] BUBBLE_VERTICAL = {0.5, 0.85};
    /** A crash bubble's burst: radius and puddle, blocks; damage as a share of a jet's. */
    private static final double BUBBLE_RADIUS = 2.4;
    private static final double BUBBLE_PUDDLE = 1.2;
    private static final float BUBBLE_DAMAGE_SHARE = 0.5f;
    /** The crest throws what it sweeps up this much, blocks per tick (before mass). */
    private static final double WAVE_LIFT = 0.35;
    /** How often the foam's pressure hurts, ticks. */
    private static final int PRESSURE_EVERY = 10;
    private static final float TICKS_PER_SECOND = 20.0f;
    /** The ground under the wave's start is looked for from this high over the target down, blocks. */
    private static final double GROUND_PROBE = 6.0;
    /** The crash pushes this share of the crest's push, along the heading mixed with outwards. */
    private static final double CRASH_PUSH_SHARE = 0.8;
    private static final double CRASH_HEADING_MIX = 0.6;
    private static final double CRASH_LIFT = 0.55;
    /** The crash's crater, as shares of its radius (radius, depth, ceiling), and its splash ring. */
    private static final double CRATER_SHARE = 0.4;
    private static final double CRATER_DEPTH_SHARE = 0.3;
    private static final double CRATER_CEILING_SHARE = 0.5;
    private static final double CRATER_SPLASH = 0.6;
    /** The crash's pool and puddle, as shares of its radius, and the most solution sources it pours. */
    private static final double POOL_SHARE = 0.4;
    private static final double PUDDLE_SHARE = 0.45;
    private static final int POOL_SOURCES = 8;
    /** Puddle cells the crash spills round it. */
    private static final int SPILL_CELLS = 140;
    /** Jets throw foes up this much, blocks per tick (before mass), and leave a puddle this wide, blocks. */
    private static final double JET_LIFT = 0.9;
    private static final double JET_PUDDLE = 1.4;
    /** A jet's ground is looked for from this high over the crash down, blocks. */
    private static final double JET_PROBE = 3.0;
    /** Share of swept columns the wave leaves a thin soap film on, and share whose ground it turns soapy. */
    private static final double FILM_SHARE = 0.16;
    private static final double SOAK_SHARE = 0.09;
    /** The wake leaves a pool of soap solution every this many blocks of its path. */
    private static final int WAKE_POOL_SPACING = 5;
    /** A swept column's surface is looked for this far over and under the wave's floor, blocks. */
    private static final int SURFACE_UP = 2;
    private static final int SURFACE_DOWN = 4;
    /** The awakening's soap film round the caster: how many spots, between which distances, blocks. */
    private static final int AWAKEN_FILM_SPOTS = 10;
    private static final double AWAKEN_FILM_NEAR = 1.5;
    private static final double AWAKEN_FILM_FAR = 3.0;
    /** The wave's floor rises through at most this much water over the ground at its start, blocks. */
    private static final int MAX_FLUID_RISE = 16;
    /** A caster nearer than this to the target (level) sends the wave along their view instead, blocks. */
    private static final double MIN_AIM = 0.5;
    /** Salts of the steady picks for the swept ground. */
    private static final int SALT_FILM = 1;
    private static final int SALT_SOAK = 2;
    private static final int SALT_SOAK_LOOK = 3;
    private static final int SALT_POOL = 4;
    /** Extra crest layers from other systems (the Tidal Breaker's Ocean Pressure): at most, damage share, push. */
    public static final int MAX_TIDE_LAYERS = 2;
    private static final float LAYER_DAMAGE_SHARE = 0.25f;
    private static final double LAYER_PUSH_SHARE = 0.4;
    private static final double LAYER_LIFT = 0.1;
    /** Extra ticks it may run past its plan, so a late bubble still bursts with its damage. */
    private static final int SLACK_TICKS = 40;

    private final UltimateConfig.Ocean config;
    private final OceanTimeline timeline;
    private final Point headingPoint;
    private final Vec3d heading;
    private final Vec3d right;
    private final Vec3d start;
    private final Vec3d travel;
    private final double length;
    private final double halfWidth;
    /** The lowest open layer of the wave: the first over the ground at its start. */
    private final int floorY;
    private final double[] middle;
    private final int collapseTicks;
    private final int pressureTicks;
    private final int residueTicks;
    private final int maxTicks;
    private final TickHits tickHits = new TickHits();
    private int waveStrike = -1;
    /** Extra crest layers rolling behind the first, and the blow of each. */
    private int tideLayers;
    private int[] layerStrikes = new int[0];
    /** How far ahead walls have been looked for, and how far the swept ground has been soaked, blocks. */
    private double checkedTo;
    private int soakedRows;
    private int stopTick = -1;
    private double stopDistance;
    @Nullable
    private Vec3d crash;
    private Point[] jets = new Point[0];
    private int settleTick = -1;
    private int endTick = -1;

    public OceanGod(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.OCEAN_GOD, castId, target, seed, CRASH_BUBBLES, 0);
        this.config = UltimateConfig.get().ocean;
        this.length = config.length;
        this.halfWidth = config.width * 0.5;
        this.timeline = new OceanTimeline(UltimateConfig.ticks(config.awakenSeconds),
                UltimateConfig.ticks(config.gateSeconds), OceanTimeline.travelTicks(config.length, config.speed),
                config.width, config.height);
        double dx = target.x - owner.getX();
        double dz = target.z - owner.getZ();
        if (dx * dx + dz * dz < MIN_AIM * MIN_AIM) {
            Vec3d look = owner.getRotationVec(1.0f);
            dx = look.x;
            dz = look.z;
        }
        this.headingPoint = OceanTimeline.heading(dx, dz);
        this.heading = new Vec3d(headingPoint.x(), 0.0, headingPoint.z());
        this.right = new Vec3d(-headingPoint.z(), 0.0, headingPoint.x());
        Point from = OceanTimeline.start(new Point(target.x, target.y, target.z), headingPoint, length);
        this.start = onGround(new Vec3d(from.x(), from.y(), from.z()));
        this.travel = heading.multiply(length);
        this.floorY = BlockPos.ofFloored(start).getY();
        this.middle = OceanWave.middleOffsets(config.width);
        this.collapseTicks = UltimateConfig.ticks(config.collapseSeconds);
        this.pressureTicks = config.pressureSeconds > 0.0 ? UltimateConfig.ticks(config.pressureSeconds) : 0;
        this.residueTicks = UltimateConfig.ticks(config.residueSeconds);
        int afterBreak = Math.max(OceanTimeline.settleDelay(config.jets, collapseTicks) + residueTicks,
                pressureTicks);
        this.maxTicks = timeline.plannedBreakTick() + afterBreak + CascadeBubbleEntity.LIFETIME + SLACK_TICKS;
    }

    /**
     * The point on the ground under {@code point} (searched down from over the target), or on the surface of the
     * water over that ground (the wave rolls over lakes, not along their beds); the point itself if there is none.
     */
    private Vec3d onGround(Vec3d point) {
        Vec3d probe = new Vec3d(point.x, target.y + GROUND_PROBE, point.z);
        if (!world.isChunkLoaded(BlockPos.ofFloored(probe))) {
            return point;
        }
        BlockPos ground = Craters.ground(world, probe);
        if (ground == null) {
            return point;
        }
        BlockPos floor = ground.up();
        for (int rise = 0; rise < MAX_FLUID_RISE && !world.getFluidState(floor).isEmpty(); rise++) {
            floor = floor.up();
        }
        return new Vec3d(point.x, floor.getY(), point.z);
    }

    @Override
    protected int maxTicks() {
        return maxTicks;
    }

    @Override
    public boolean cancellable() {
        return age < timeline.gateTick();
    }

    @Override
    protected boolean step() {
        if (age == 0) {
            awaken();
        }
        if (age == timeline.gateTick()) {
            Point gate = timeline.gateCentre(new Point(start.x, start.y, start.z));
            send(UltimateStage.OCEAN_GATE, new Vec3d(gate.x(), gate.y(), gate.z()), heading, 0,
                    (float) config.width);
        }
        if (age == timeline.surgeTick()) {
            waveStrike = newStrike();
            layerStrikes = new int[tideLayers];
            for (int layer = 0; layer < tideLayers; layer++) {
                layerStrikes[layer] = newStrike();
            }
            send(UltimateStage.OCEAN_SURGE, start, heading, tideLayers, (float) length);
        }
        if (waveStrike >= 0 && stopTick < 0) {
            roll();
        }
        if (pressing() && age % PRESSURE_EVERY == 0) {
            pressure();
        }
        if (stopTick >= 0) {
            collapse();
        }
        return endTick >= 0 && age >= endTick && cascadeDone();
    }

    // ------------------------------------------------------------------------------------------ Stage I: awaken.

    private void awaken() {
        sendTimed(UltimateStage.CAST, start, travel, (int) seed, 0.0f, timeline.awakenTicks(), timeline.gateTicks(),
                timeline.travelTicks(), (float) timeline.width(), (float) timeline.height());
        Vec3d feet = owner.getPos();
        send(UltimateStage.OCEAN_AWAKEN, feet, heading, 0, timeline.awakenTicks() / TICKS_PER_SECOND);
        if (!UltimateConfig.get().world.puddles) {
            return;
        }
        // A thin film of soap round the caster's feet, as the ground starts to bubble.
        float turn = random.nextFloat() * MathHelper.TAU;
        for (int spot = 0; spot < AWAKEN_FILM_SPOTS; spot++) {
            float angle = turn + MathHelper.TAU * spot / AWAKEN_FILM_SPOTS;
            double reach = AWAKEN_FILM_NEAR + random.nextDouble() * (AWAKEN_FILM_FAR - AWAKEN_FILM_NEAR);
            Vec3d over = feet.add(MathHelper.cos(angle) * reach, 1.0, MathHelper.sin(angle) * reach);
            if (!world.isChunkLoaded(BlockPos.ofFloored(over))) {
                continue;
            }
            BlockPos ground = Craters.ground(world, over);
            if (ground != null && world.canPlayerModifyAt(owner, ground.up())) {
                SoapPuddles.placeFloor(world, ground.up(), true);
            }
        }
    }

    // ------------------------------------------------------------------------------------ Stage III: the wave.

    /** One tick of the rolling wave: walls ahead, the crest's sweep, the ground it passes over. */
    private void roll() {
        double front = OceanWave.frontDistance(timeline, length, age, -1, 0.0);
        while (checkedTo <= front) {
            if (walled(checkedTo + 0.5)) {
                stop(checkedTo);
                return;
            }
            checkedTo += 1.0;
        }
        sweep(front);
        soak(front);
        if (front >= length) {
            stop(length);
        }
    }

    /** Whether a wall stands across the middle of the front {@code along} blocks ahead of the start. */
    private boolean walled(double along) {
        int walled = 0;
        for (double offset : middle) {
            Vec3d column = start.add(heading.multiply(along)).add(right.multiply(offset));
            if (wallAt(MathHelper.floor(column.x), MathHelper.floor(column.z))) {
                walled++;
            }
        }
        return OceanWave.stopped(walled, middle.length);
    }

    /** Whether a column holds a wall at least {@link OceanWave#WALL_HEIGHT} high from the wave's floor. */
    private boolean wallAt(int x, int z) {
        BlockPos base = new BlockPos(x, floorY, z);
        if (!world.isChunkLoaded(base)) {
            // The wave never rolls into the unloaded world: it breaks at its edge.
            return true;
        }
        for (int up = 0; up < OceanWave.WALL_HEIGHT; up++) {
            BlockPos cell = base.up(up);
            if (!world.getBlockState(cell).isFullCube(world, cell)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Adds extra crest layers rolling right behind the first (the caster's Ocean Pressure, through the Tidal
     * Breaker's synergy): each strikes every foe once more for a quarter of the crest's damage. Only before the wave
     * surges (clients learn the count from {@link UltimateStage#OCEAN_SURGE}'s index).
     *
     * @return whether they were taken (false once the wave is rolling)
     */
    public boolean addTideLayers(int layers) {
        if (waveStrike >= 0 || layers <= 0) {
            return false;
        }
        tideLayers = Math.min(MAX_TIDE_LAYERS, tideLayers + layers);
        return true;
    }

    /** The crest's blow (and its extra layers') on every foe under it that it has not struck yet. */
    private void sweep(double front) {
        double back = front - OceanWave.FRONT_DEPTH * (layerStrikes.length + 1) - 1.0;
        Box band = band(back, front + 1.0, timeline.height());
        for (LivingEntity foe : world.getEntitiesByClass(LivingEntity.class, band,
                entity -> RangerHits.isFoe(owner, entity))) {
            OceanWave.Local local = OceanWave.local(foe.getX() - start.x, foe.getZ() - start.z, headingPoint);
            if (!withinHeight(foe, timeline.height())) {
                continue;
            }
            if (OceanWave.underCrest(local, front, halfWidth, foe.getWidth() * 0.5)
                    && ledger.first(waveStrike, foe.getId())) {
                hurt(foe, config.waveDamage);
                push(foe, heading, config.knockback, WAVE_LIFT);
                slow(foe);
            }
            for (int layer = 0; layer < layerStrikes.length; layer++) {
                double layerFront = front - OceanWave.FRONT_DEPTH * (layer + 1);
                if (OceanWave.underCrest(local, layerFront, halfWidth, foe.getWidth() * 0.5)
                        && ledger.first(layerStrikes[layer], foe.getId())) {
                    hurt(foe, config.waveDamage * LAYER_DAMAGE_SHARE);
                    push(foe, heading, config.knockback * LAYER_PUSH_SHARE, LAYER_LIFT);
                }
            }
        }
    }

    /** Whether the foam's pressure is still on. */
    private boolean pressing() {
        return waveStrike >= 0 && config.pressureDamage > 0.0f && pressureTicks > 0
                && (stopTick < 0 || age < stopTick + pressureTicks);
    }

    /** One pulse of the foam wake's bubble pressure on the foes standing in it. */
    private void pressure() {
        double front = OceanWave.frontDistance(timeline, length, age, stopTick, stopDistance);
        double then = OceanWave.frontDistance(timeline, length, age - pressureTicks, stopTick, stopDistance);
        if (front - OceanWave.FRONT_DEPTH <= then) {
            return;
        }
        float damage = config.pressureDamage * PRESSURE_EVERY / TICKS_PER_SECOND;
        Box wake = band(then - 1.0, front - OceanWave.FRONT_DEPTH + 1.0, OceanWave.WAKE_HEIGHT);
        for (LivingEntity foe : world.getEntitiesByClass(LivingEntity.class, wake,
                entity -> RangerHits.isFoe(owner, entity))) {
            OceanWave.Local local = OceanWave.local(foe.getX() - start.x, foe.getZ() - start.z, headingPoint);
            if (OceanWave.inWake(local, front, then, halfWidth) && withinHeight(foe, OceanWave.WAKE_HEIGHT)) {
                hurt(foe, damage);
            }
        }
    }

    /** The box round a stretch of the wave's path, from {@code from} to {@code to} blocks ahead of its start. */
    private Box band(double from, double to, double top) {
        double reach = halfWidth + 1.0;
        Vec3d near = start.add(heading.multiply(from));
        Vec3d far = start.add(heading.multiply(to));
        Vec3d side = right.multiply(reach);
        double minX = Math.min(Math.min(near.x - side.x, near.x + side.x), Math.min(far.x - side.x, far.x + side.x));
        double maxX = Math.max(Math.max(near.x - side.x, near.x + side.x), Math.max(far.x - side.x, far.x + side.x));
        double minZ = Math.min(Math.min(near.z - side.z, near.z + side.z), Math.min(far.z - side.z, far.z + side.z));
        double maxZ = Math.max(Math.max(near.z - side.z, near.z + side.z), Math.max(far.z - side.z, far.z + side.z));
        return new Box(minX, floorY - 1.0, minZ, maxX, floorY + top, maxZ);
    }

    /** Whether a body reaches into the wave's height over its floor. */
    private boolean withinHeight(LivingEntity foe, double top) {
        Box body = foe.getBoundingBox();
        return body.minY < floorY + top && body.maxY > floorY - 1.0;
    }

    /** Soaks the rows of ground the crest has passed: plants washed away, soapy ground, film and pools. */
    private void soak(double front) {
        List<WorldWork.Step> steps = new ArrayList<>();
        int width = Math.max(1, (int) Math.round(halfWidth * 2.0));
        while (soakedRows + 1 <= front) {
            int row = soakedRows++;
            int poolColumn = row % WAKE_POOL_SPACING == WAKE_POOL_SPACING / 2
                    ? (int) (OceanWave.unit(seed, row, 0, SALT_POOL) * width) : -1;
            for (int column = 0; column < width; column++) {
                Vec3d at = start.add(heading.multiply(row + 0.5)).add(right.multiply(column + 0.5 - halfWidth));
                int x = MathHelper.floor(at.x);
                int z = MathHelper.floor(at.z);
                boolean pool = column == poolColumn;
                steps.add(level -> soakColumn(level, x, z, pool));
            }
        }
        if (!steps.isEmpty()) {
            WorldWork.queue(world, steps, () -> {
            });
        }
    }

    /** What the passing wave does to one column of ground (checked as it happens: the world may have changed). */
    private void soakColumn(ServerWorld level, int x, int z, boolean pool) {
        BlockPos top = new BlockPos(x, floorY + SURFACE_UP, z);
        if (!level.isChunkLoaded(top)) {
            return;
        }
        BlockPos ground = null;
        for (int down = 0; down <= SURFACE_UP + SURFACE_DOWN; down++) {
            BlockPos cell = top.down(down);
            if (level.getBlockState(cell).isSolidBlock(level, cell)
                    && !level.getBlockState(cell.up()).isSolidBlock(level, cell.up())) {
                ground = cell;
                break;
            }
        }
        if (ground == null) {
            return;
        }
        BlockPos above = ground.up();
        if (config.changeBlocks && BubbleTerrain.blocksAllowed(level)) {
            washAway(level, above);
            if (OceanWave.unit(seed, x, z, SALT_SOAK) < SOAK_SHARE) {
                BlockState state = level.getBlockState(ground);
                if (BubbleTerrain.mayChange(level, owner, ground, state)) {
                    BlockState soapy = SoapCraters.soaped(level, ground, state,
                            OceanWave.unit(seed, x, z, SALT_SOAK_LOOK));
                    if (soapy != null && soapy != state) {
                        level.setBlockState(ground, soapy, Block.NOTIFY_ALL);
                    }
                }
            }
        }
        if (UltimateConfig.get().world.puddles && OceanWave.unit(seed, x, z, SALT_FILM) < FILM_SHARE
                && level.canPlayerModifyAt(owner, above)) {
            SoapPuddles.placeFloor(level, above, true);
        }
        if (pool) {
            SolutionPools.place(level, owner, above);
        }
    }

    /** Washes a plant, a snow layer or anything else flimsy out of a surface cell, if it may be changed. */
    private void washAway(ServerWorld level, BlockPos cell) {
        BlockState state = level.getBlockState(cell);
        if (state.isAir() || state.isFullCube(level, cell) || !BubbleTerrain.mayChange(level, owner, cell, state)) {
            return;
        }
        if (UltimateConfig.get().world.dropBlocks) {
            Block.dropStacks(state, level, cell);
        }
        level.setBlockState(cell, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
    }

    // --------------------------------------------------------------------------------- Stage IV: the collapse.

    /** The front stops (its end or a wall): the wave rears; the crash and jets follow on the timeline. */
    private void stop(double distance) {
        stopTick = age;
        stopDistance = Math.max(0.0, Math.min(length, distance));
        Vec3d at = start.add(heading.multiply(stopDistance));
        crash = at;
        jets = OceanWave.jetOffsets(seed, config.jets, config.collapseRadius);
        settleTick = stopTick + OceanTimeline.settleDelay(config.jets, collapseTicks);
        endTick = Math.max(settleTick + residueTicks, stopTick + pressureTicks);
        send(UltimateStage.OCEAN_BREAK, at, heading, collapseTicks, (float) config.collapseRadius);
    }

    /** The collapse's timed parts: the crash, the jets, the settling. */
    private void collapse() {
        Vec3d at = crash;
        if (at == null) {
            return;
        }
        int since = age - stopTick;
        if (since == OceanTimeline.crashDelay(collapseTicks)) {
            crashDown(at);
        }
        for (int index = 0; index < jets.length; index++) {
            if (since == OceanTimeline.jetDelay(index, jets.length, collapseTicks)) {
                jet(at, index);
            }
        }
        if (age == settleTick) {
            send(UltimateStage.SETTLE, at, new Vec3d(0.0, 1.0, 0.0), 0, (float) config.collapseRadius);
        }
    }

    /** The crest crashes down: the shock of water, big bubbles, a soapy crater, pools and puddles. */
    private void crashDown(Vec3d at) {
        double radius = config.collapseRadius;
        Vec3d centre = at.add(0.0, 1.0, 0.0);
        int strike = newStrike();
        for (LivingEntity foe : RangerHits.around(world, owner, centre, radius)) {
            if (!ledger.first(strike, foe.getId())) {
                continue;
            }
            double falloff = falloff(foe, centre, radius);
            hurt(foe, (float) (config.collapseDamage * falloff));
            Vec3d outward = new Vec3d(foe.getX() - at.x, 0.0, foe.getZ() - at.z);
            Vec3d away = outward.lengthSquared() > 1.0e-6 ? outward.normalize() : heading;
            Vec3d direction = heading.multiply(CRASH_HEADING_MIX).add(away.multiply(1.0 - CRASH_HEADING_MIX));
            Vec3d level = direction.lengthSquared() > 1.0e-6 ? direction.normalize() : heading;
            push(foe, level, config.knockback * CRASH_PUSH_SHARE * falloff, CRASH_LIFT * falloff);
            slow(foe);
        }
        impact(at, radius);
        int thrown = launch(at, 1, CRASH_BUBBLES, BUBBLE_HORIZONTAL, BUBBLE_VERTICAL);
        if (thrown > 0) {
            send(UltimateStage.SHATTER_LAUNCH, at, new Vec3d(0.0, 1.0, 0.0), thrown, 0.0f);
        }
        Runnable afterCrater = () -> {
            if (UltimateConfig.get().world.puddles) {
                SoapPuddles.spread(world, at, radius * PUDDLE_SHARE);
                Spills.spill(world, at.add(0.0, 0.5, 0.0), SPILL_CELLS, radius);
            }
            SolutionPools.pour(world, owner, BlockPos.ofFloored(at), radius * POOL_SHARE, POOL_SOURCES);
        };
        BlockPos ground = world.isChunkLoaded(BlockPos.ofFloored(at)) ? Craters.ground(world, at.add(0.0, 2.0, 0.0))
                : null;
        if (config.changeBlocks && ground != null) {
            double crater = radius * CRATER_SHARE;
            CraterShape shape = new CraterShape(crater, crater * CRATER_DEPTH_SHARE, crater * CRATER_CEILING_SHARE,
                    CRATER_SPLASH, seed);
            Craters.blast(world, owner, ground, shape, SoapCraters::soaped, afterCrater);
        } else {
            afterCrater.run();
        }
    }

    /** A secondary jet of water bursts out of the ground round the crash. */
    private void jet(Vec3d crashAt, int index) {
        Point offset = jets[index];
        Vec3d over = new Vec3d(crashAt.x + offset.x(), crashAt.y + JET_PROBE, crashAt.z + offset.z());
        BlockPos ground = world.isChunkLoaded(BlockPos.ofFloored(over)) ? Craters.ground(world, over) : null;
        Vec3d at = ground == null ? new Vec3d(over.x, crashAt.y, over.z) : Vec3d.ofBottomCenter(ground.up());
        send(UltimateStage.OCEAN_JET, at, new Vec3d(0.0, 1.0, 0.0), index, (float) config.jetRadius);
        Vec3d centre = at.add(0.0, 1.0, 0.0);
        int strike = newStrike();
        for (LivingEntity foe : RangerHits.around(world, owner, centre, config.jetRadius)) {
            if (!ledger.first(strike, foe.getId())) {
                continue;
            }
            double falloff = falloff(foe, centre, config.jetRadius);
            hurt(foe, (float) (config.jetDamage * falloff));
            push(foe, Vec3d.ZERO, 0.0, JET_LIFT * falloff);
        }
        if (ground != null) {
            if (UltimateConfig.get().world.puddles) {
                SoapPuddles.spread(world, at, JET_PUDDLE);
            }
            // A small water formation where the jet broke out: one source that dries with the other pools.
            SolutionPools.place(world, owner, ground.up());
        }
    }

    // ------------------------------------------------------------------------------------------------ Blows.

    /** Hurts a foe, unless something of this cast already hurt it on this tick. */
    private void hurt(LivingEntity foe, float damage) {
        if (damage > 0.0f && tickHits.first(age, foe.getId())) {
            foe.damage(source(), damage);
        }
    }

    /**
     * Pushes a foe along a level direction and up, less the heavier it is and the more it resists knockback.
     *
     * @param base the push on a player-sized body, blocks per tick
     * @param lift the upward throw on a player-sized body, blocks per tick
     */
    private static void push(LivingEntity foe, Vec3d direction, double base, double lift) {
        double mass = MassKnockback.mass(foe.getWidth(), foe.getHeight());
        double share = MassKnockback.share(mass,
                foe.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE));
        if (!(share > 0.0)) {
            return;
        }
        double along = Math.max(0.0, base) * share;
        foe.addVelocity(direction.x * along, Math.max(0.0, lift) * share, direction.z * along);
        foe.velocityModified = true;
    }

    /** Slows a foe the wave struck. */
    private void slow(LivingEntity foe) {
        if (config.slowSeconds > 0.0) {
            foe.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                    UltimateConfig.ticks(config.slowSeconds), config.slowLevel), owner);
        }
    }

    /** A blow's share at a foe: full at the centre, 40 % at the edge (to the nearest point of its box). */
    private static double falloff(LivingEntity foe, Vec3d centre, double radius) {
        double distance = Math.sqrt(RangerHits.closestPoint(foe.getBoundingBox(), centre).squaredDistanceTo(centre));
        return 1.0 - 0.6 * Math.min(1.0, distance / Math.max(1.0e-6, radius));
    }

    @Override
    protected BurstRules rules(int tier) {
        double puddle = UltimateConfig.get().world.puddles ? BUBBLE_PUDDLE : 0.0;
        return new BurstRules(config.jetDamage * BUBBLE_DAMAGE_SHARE, BUBBLE_RADIUS, 0.0, puddle, 0, 0.0f);
    }
}
