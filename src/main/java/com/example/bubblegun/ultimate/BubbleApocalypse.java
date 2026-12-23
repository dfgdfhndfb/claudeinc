package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.Spills;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * BUBBLE APOCALYPSE — THE CASCADE OF DOOM. The caster gathers power, a giant bubble meteor forms high above the
 * target and falls on it, faster and faster; its blast blows a crater lined with bubble blocks, floods the ground
 * with soap and throws the first cascade of large bubbles, whose bursts throw small ones, whose bursts throw the
 * final swarm: four levels of destruction from one cast.
 *
 * <p>Timings come from {@link ApocalypseTimeline}, shared with the clients (the cutscene and the meteor are worked
 * out from the {@link UltimateStage#CAST} stage's numbers). Everything is capped by the config.
 */
public final class BubbleApocalypse extends ActiveUltimate {

    /** How long after the impact the first cascade flies out, ticks. */
    private static final int SHATTER_DELAY = 4;
    /** Soap blobs the blast throws (the mod's own flying soap, which splats where it lands). */
    private static final int BLAST_BLOBS = 14;
    /** The longest the cascade may run after the impact, ticks. */
    private static final int CASCADE_LIMIT = 30 * 20;
    /** After the cascade is over, the area settles for this long before the end, at least, ticks. */
    private static final int MIN_SETTLE = 30;

    private final UltimateConfig.Apocalypse config;
    private final ApocalypseTimeline timeline;
    private final Vec3d start;
    private final Vec3d away;
    private int settledAt = -1;

    public BubbleApocalypse(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.BUBBLE_APOCALYPSE, castId, target, seed,
                UltimateConfig.get().apocalypse.maxCascadeBubbles, UltimateConfig.get().apocalypse.maxSwarm);
        this.config = UltimateConfig.get().apocalypse;
        this.timeline = new ApocalypseTimeline(UltimateConfig.ticks(config.prepareSeconds),
                UltimateConfig.ticks(config.formSeconds), UltimateConfig.ticks(config.fallSeconds),
                config.meteorHeight, config.meteorRadius);
        Vec3d flat = new Vec3d(target.x - owner.getX(), 0.0, target.z - owner.getZ());
        this.away = flat.lengthSquared() > 1.0e-6 ? flat.normalize() : new Vec3d(1.0, 0.0, 0.0);
        Point from = timeline.start(new Point(target.x, target.y, target.z), away.x, away.z);
        this.start = new Vec3d(from.x(), from.y(), from.z());
    }

    @Override
    protected int maxTicks() {
        return timeline.impactTick() + CASCADE_LIMIT + UltimateConfig.ticks(config.residueSeconds) + MIN_SETTLE;
    }

    @Override
    public boolean cancellable() {
        return age < timeline.formTick();
    }

    @Override
    protected boolean step() {
        if (age == 0) {
            sendTimed(UltimateStage.CAST, target, away, 0, 0.0f, timeline.prepareTicks(), timeline.formTicks(),
                    timeline.fallTicks(), (float) timeline.height(), (float) timeline.radius());
            send(UltimateStage.PREPARE, owner.getPos(), new Vec3d(0.0, 1.0, 0.0), 0,
                    timeline.prepareTicks() / 20.0f);
        }
        if (age == timeline.prepareTicks() / 2) {
            send(UltimateStage.MARK, target, new Vec3d(0.0, 1.0, 0.0), 0, (float) config.blastRadius);
        }
        if (age == timeline.formTick()) {
            send(UltimateStage.FORM, start, new Vec3d(0.0, -1.0, 0.0), 0, (float) timeline.radius());
        }
        if (age == timeline.fallTick()) {
            Vec3d landing = target.add(0.0, timeline.radius() * ApocalypseTimeline.LANDING_LIFT, 0.0);
            send(UltimateStage.FALL, start, landing.subtract(start).normalize(), 0, timeline.fallTicks() / 20.0f);
        }
        if (age == timeline.approachTick()) {
            send(UltimateStage.APPROACH, target, new Vec3d(0.0, 1.0, 0.0), 0, (float) config.blastRadius);
        }
        if (age == timeline.impactTick()) {
            impact();
        }
        if (age == timeline.impactTick() + SHATTER_DELAY && config.cascadeLevels >= 1) {
            int thrown = launch(target, 1, config.shatterCount, new double[]{0.42, 0.95},
                    new double[]{0.6, 1.05});
            if (thrown > 0) {
                send(UltimateStage.SHATTER_LAUNCH, target, new Vec3d(0.0, 1.0, 0.0), thrown, 0.0f);
            }
        }
        if (age > timeline.impactTick() + SHATTER_DELAY + MIN_SETTLE && settledAt < 0 && cascadeDone()) {
            settledAt = age;
            send(UltimateStage.SETTLE, target, new Vec3d(0.0, 1.0, 0.0), 0, (float) config.blastRadius);
        }
        return settledAt >= 0 && age >= settledAt + Math.max(MIN_SETTLE, UltimateConfig.ticks(config.residueSeconds));
    }

    /** The main blast. */
    private void impact() {
        send(UltimateStage.IMPACT, target, new Vec3d(0.0, 1.0, 0.0), 0, (float) config.blastRadius);
        blast(newStrike(), target.add(0.0, 1.0, 0.0), config.blastRadius, config.damage, config.knockback, 1.0);
        if (puddles()) {
            SoapPuddles.launchBlobs(world, target.add(0.0, 1.0, 0.0), BLAST_BLOBS, owner);
        }
        double scale = puddles() ? config.puddleScale : 0.0;
        Runnable afterCrater = () -> {
            SoapPuddles.spread(world, target, 4.5 * scale);
            // Satellite pools round the rim, some joined to the centre by the spill.
            for (int index = 0; index < 5; index++) {
                float angle = random.nextFloat() * MathHelper.TAU;
                double reach = config.craterRadius * (0.6 + random.nextDouble() * 0.7);
                Vec3d at = target.add(MathHelper.cos(angle) * reach, 2.0, MathHelper.sin(angle) * reach);
                SoapPuddles.spread(world, at, (1.4 + random.nextDouble() * 1.4) * scale);
            }
            int wet = Spills.spill(world, target.add(0.0, 0.5, 0.0), (int) Math.round(config.spillCells * scale),
                    config.spillRadius);
            if (wet > 0) {
                send(UltimateStage.SPILL, target, new Vec3d(0.0, 1.0, 0.0), wet, (float) config.spillRadius);
            }
        };
        BlockPos ground = Craters.ground(world, target);
        if (ground != null && config.craterRadius > 0.0) {
            CraterShape shape = new CraterShape(config.craterRadius, config.craterDepth, config.craterRadius * 0.7,
                    0.55, seed);
            Craters.blast(world, owner, ground, shape, afterCrater);
        } else {
            afterCrater.run();
        }
    }

    @Override
    protected BurstRules rules(int tier) {
        if (tier == 1) {
            int children = config.cascadeLevels >= 2 ? config.multiplyPerShatter : 0;
            return new BurstRules(config.shatterDamage, config.shatterRadius, config.shatterCrater,
                    2.2 * config.puddleScale, children, config.bloomDamage);
        }
        int children = config.cascadeLevels >= 3 ? config.bloomPerMultiply : 0;
        return new BurstRules(config.multiplyDamage, config.multiplyRadius, config.multiplyCrater,
                1.2 * config.puddleScale, children, config.bloomDamage);
    }
}
