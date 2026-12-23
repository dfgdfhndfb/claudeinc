package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.HeavenTimeline;
import com.example.bubblegun.ultimate.core.MeteorRain;
import com.example.bubblegun.ultimate.core.MeteorRain.Meteor;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * HEAVEN'S DROP — THE FALL OF A THOUSAND HEAVENS. A dome of light rises over the area, its lights align into meteor
 * cores, and waves of meteors rain down: many fast small ones, slower medium ones with a local blast, rare large
 * ones with a shock wave and a push, and rainbow cores whose impact sets off a chain of small follow-up strikes and
 * leaves a hazard zone. Then the dome gathers what is left into one divine meteor that forms at its centre, falls
 * and crashes: a sphere of force, a crater lined with bubble blocks, a basin of soap solution, spilled foam and big
 * bubbles flying out, which burst into smaller ones (the shared cascade).
 *
 * <p>Meteors are never entities. Each wave is planned at its start ({@link MeteorRain}: biased towards where foes
 * stand then, density kept in hand), sent to clients as one plan payload ({@link UltimatePlanPayload#CHANNEL_METEORS},
 * {@link UltimatePlanPayload#METEOR_FIELDS} numbers a meteor), and each meteor strikes at its impact tick: every foe
 * once, less towards its edge. Large meteors show their mark at least {@code heaven.largeWarningSeconds} before they
 * land, so they can be dodged. Small and medium meteors never change blocks; large ones dig a small crater (at most
 * {@link #MAX_LARGE_CRATERS} a cast) and the divine meteor a big one, all through the world rules
 * ({@code BubbleTerrain}). Timings come from {@link HeavenTimeline}, shared with the clients.
 */
public final class HeavensDrop extends ActiveUltimate {

    /** How much of the push and lift each size gives, against {@code heaven.knockback}. */
    private static final double MEDIUM_KNOCKBACK_SHARE = 0.2;
    private static final double LARGE_KNOCKBACK_SHARE = 0.65;
    private static final double SPECIAL_KNOCKBACK_SHARE = 0.25;
    private static final double MEDIUM_LIFT = 0.2;
    private static final double LARGE_LIFT = 0.55;
    private static final double SPECIAL_LIFT = 0.3;
    /** A special meteor's follow-up strikes hurt for this share of its damage. */
    private static final float FOLLOW_UP_SHARE = 0.5f;
    /** Strikes hurt round this point over the ground: a body's middle. */
    private static final double STRIKE_LIFT = 0.6;
    /** Large meteors dig craters of this share of {@code heaven.craterRadius}, no more than so wide, blocks. */
    private static final double LARGE_CRATER_SHARE = 0.45;
    private static final double LARGE_CRATER_MAX = 2.4;
    /** The most craters large meteors may dig in one cast. */
    private static final int MAX_LARGE_CRATERS = 6;
    /** The puddles meteors leave, as a share of their radius (small ones leave none). */
    private static final double MEDIUM_PUDDLE_SHARE = 0.35;
    private static final double LARGE_PUDDLE_SHARE = 0.4;
    private static final double SPECIAL_PUDDLE_SHARE = 0.45;
    /** Hazard zones: how often they hurt, ticks, and how many there may be at once (the oldest gives way). */
    private static final int HAZARD_PULSE_TICKS = 10;
    private static final int MAX_HAZARDS = 12;
    /** Ground is looked for from this high over the area's centre, then from this low, blocks. */
    private static final double GROUND_PROBE_HIGH = 8.0;
    private static final double GROUND_PROBE_LOW = -4.0;
    /** The divine impact: soap thrown, the spill, the basin of solution and the bubbles that fly out. */
    private static final int DIVINE_BLOBS = 16;
    private static final int DIVINE_SPILL_CELLS = 260;
    private static final double DIVINE_POOL_SHARE = 0.8;
    private static final int DIVINE_POOL_SOURCES = 28;
    private static final double DIVINE_PUDDLE_SHARE = 0.35;
    private static final int DIVINE_BUBBLES = 10;
    /** The crater a large cascade bubble's burst bites, blocks. */
    private static final double CASCADE_CRATER = 1.2;
    private static final int BUBBLES_PER_BURST = 3;
    private static final int SWARM_PER_BURST = 4;
    private static final float SWARM_DAMAGE = 1.5f;
    /** The crater's depth and the height it clears, as shares of its radius; and its splash ring. */
    private static final double CRATER_DEPTH_SHARE = 0.45;
    private static final double CRATER_CEILING_SHARE = 0.6;
    private static final double CRATER_SPLASH = 0.6;
    /** How long after the divine impact its bubbles fly out, ticks. */
    private static final int SHATTER_DELAY = 4;
    /** The longest the cascade may run after the divine impact, ticks. */
    private static final int CASCADE_LIMIT = 20 * 20;
    /** After everything is over the area settles at least this long before the end, ticks. */
    private static final int MIN_SETTLE = 30;

    private final UltimateConfig.Heaven config;
    private final HeavenTimeline timeline;
    private final MeteorRain.Settings settings;
    private final int planSeed;
    private final Vec3d domeCentre;
    private final boolean puddles;
    private final List<Hazard> hazards = new ArrayList<>();
    private int largeCraters;
    private int settledAt = -1;

    /**
     * A hazard zone a meteor left: it hurts every foe inside once a pulse.
     *
     * @param centre    where, on the ground
     * @param untilTick the cast tick it is gone
     */
    private record Hazard(Vec3d centre, int untilTick) {
    }

    public HeavensDrop(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.HEAVENS_DROP, castId, target, seed, DIVINE_BUBBLES * (1 + BUBBLES_PER_BURST),
                DIVINE_BUBBLES * BUBBLES_PER_BURST * SWARM_PER_BURST);
        this.config = UltimateConfig.get().heaven;
        this.timeline = new HeavenTimeline(UltimateConfig.ticks(config.domeSeconds),
                UltimateConfig.ticks(config.alignSeconds), config.waves, UltimateConfig.ticks(config.waveSeconds),
                UltimateConfig.ticks(config.divineFormSeconds), UltimateConfig.ticks(config.divineFallSeconds));
        this.settings = new MeteorRain.Settings(config.smallPerWave, config.mediumPerWave, config.largePerWave,
                config.specialPerWave, config.smallRadius, config.mediumRadius, config.largeRadius,
                config.specialRadius, UltimateConfig.ticks(config.largeWarningSeconds), config.areaRadius,
                UltimatePlanPayload.MAX_VALUES / UltimatePlanPayload.METEOR_FIELDS);
        this.planSeed = (int) (seed ^ (seed >>> 32));
        this.domeCentre = target.add(0.0, config.domeHeight, 0.0);
        this.puddles = UltimateConfig.get().world.puddles;
    }

    @Override
    protected int maxTicks() {
        return timeline.divineImpactTick() + CASCADE_LIMIT + UltimateConfig.ticks(config.hazardSeconds)
                + UltimateConfig.ticks(config.residueSeconds) + MIN_SETTLE;
    }

    @Override
    public boolean cancellable() {
        return age < timeline.alignTick();
    }

    @Override
    protected boolean step() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        Vec3d down = new Vec3d(0.0, -1.0, 0.0);
        if (age == 0) {
            sendTimed(UltimateStage.CAST, target, up, planSeed, 0.0f, timeline.domeTicks(), timeline.alignTicks(),
                    timeline.waves(), timeline.waveTicks(), timeline.formTicks());
            // The dome's centre is at + direction: up, as high as the dome hangs.
            send(UltimateStage.HEAVEN_DOME, target, new Vec3d(0.0, config.domeHeight, 0.0), 0,
                    (float) config.domeRadius);
        }
        if (age == timeline.alignTick()) {
            send(UltimateStage.HEAVEN_ALIGN, domeCentre, down, 0, timeline.alignTicks() / 20.0f);
        }
        int wave = timeline.waveAt(age);
        if (wave >= 0 && age == timeline.waveTick(wave)) {
            wave(wave);
        }
        double divineRadius = HeavenTimeline.divineRadius(config.divineRadius);
        if (age == timeline.divineFormTick()) {
            send(UltimateStage.HEAVEN_DIVINE_FORM, domeCentre, down, timeline.formTicks(), (float) divineRadius);
        }
        if (age == timeline.divineFallTick()) {
            Vec3d landing = target.add(0.0, divineRadius * HeavenTimeline.LANDING_LIFT, 0.0);
            send(UltimateStage.HEAVEN_DIVINE_FALL, domeCentre, landing.subtract(domeCentre).normalize(), 0,
                    timeline.fallTicks() / 20.0f);
        }
        if (age == timeline.divineImpactTick()) {
            divineImpact();
        }
        if (age == timeline.divineImpactTick() + SHATTER_DELAY) {
            int thrown = launch(target, 1, DIVINE_BUBBLES, new double[]{0.42, 0.9}, new double[]{0.6, 1.0});
            if (thrown > 0) {
                send(UltimateStage.SHATTER_LAUNCH, target, up, thrown, 0.0f);
            }
        }
        tickHazards();
        if (age > timeline.divineImpactTick() + SHATTER_DELAY + MIN_SETTLE && settledAt < 0 && cascadeDone()
                && hazards.isEmpty()) {
            settledAt = age;
            send(UltimateStage.SETTLE, target, up, 0, (float) config.areaRadius);
        }
        return settledAt >= 0 && age >= settledAt + Math.max(MIN_SETTLE, UltimateConfig.ticks(config.residueSeconds));
    }

    // ---------------------------------------------------------------------------------------------- The waves.

    /** Plans a wave, tells clients (its stage, then its meteors in one payload) and sets each meteor's strike. */
    private void wave(int wave) {
        List<Point> foes = new ArrayList<>();
        for (LivingEntity foe : RangerHits.targets(world, owner, target, config.areaRadius)) {
            foes.add(new Point(foe.getX(), foe.getY(), foe.getZ()));
        }
        List<Meteor> meteors = MeteorRain.wave(seed, wave, timeline.waves(), age, timeline.waveTicks(),
                new Point(target.x, target.y, target.z), foes, settings);
        int fields = UltimatePlanPayload.METEOR_FIELDS;
        float[] records = new float[meteors.size() * fields];
        for (int index = 0; index < meteors.size(); index++) {
            Meteor meteor = meteors.get(index);
            Vec3d landing = new Vec3d(meteor.x(), groundY(meteor.x(), meteor.z()), meteor.z());
            int at = index * fields;
            records[at] = (float) landing.x;
            records[at + 1] = (float) landing.y;
            records[at + 2] = (float) landing.z;
            records[at + 3] = meteor.size().ordinal();
            records[at + 4] = meteor.spawnTick();
            records[at + 5] = meteor.impactTick();
            records[at + 6] = (float) meteor.radius();
            records[at + 7] = meteor.variant();
            later(meteor.impactTick() - age, () -> strike(meteor, landing));
        }
        send(UltimateStage.HEAVEN_WAVE, target, new Vec3d(0.0, 1.0, 0.0), wave, meteors.size());
        sendPlan(UltimatePlanPayload.CHANNEL_METEORS, records);
    }

    /**
     * The top of the ground under a point of the area: looked for from a little over the area's centre, then
     * from a little under it; the centre's height if there is none or its chunk is not loaded.
     */
    private double groundY(double x, double z) {
        BlockPos column = BlockPos.ofFloored(x, target.y, z);
        if (!world.isChunkLoaded(column)) {
            return target.y;
        }
        BlockPos ground = Craters.ground(world, new Vec3d(x, target.y + GROUND_PROBE_HIGH, z));
        if (ground == null) {
            ground = Craters.ground(world, new Vec3d(x, target.y + GROUND_PROBE_LOW, z));
        }
        return ground == null ? target.y : ground.getY() + 1.0;
    }

    /** A meteor lands: its blast (falling off towards its edge), and what its size leaves behind. */
    private void strike(Meteor meteor, Vec3d landing) {
        Vec3d centre = landing.add(0.0, STRIKE_LIFT, 0.0);
        int strike = newStrike();
        double radius = meteor.radius();
        switch (meteor.size()) {
            case SMALL -> blast(strike, centre, radius, meteor.followUp()
                    ? config.specialDamage * FOLLOW_UP_SHARE : config.smallDamage, 0.0, 0.0);
            case MEDIUM -> {
                blast(strike, centre, radius, config.mediumDamage, config.knockback * MEDIUM_KNOCKBACK_SHARE,
                        MEDIUM_LIFT);
                puddle(landing, radius * MEDIUM_PUDDLE_SHARE);
            }
            case LARGE -> {
                blast(strike, centre, radius, config.largeDamage, config.knockback * LARGE_KNOCKBACK_SHARE,
                        LARGE_LIFT);
                impact(landing, radius);
                openHazard(landing);
                double crater = Math.min(LARGE_CRATER_MAX, config.craterRadius * LARGE_CRATER_SHARE);
                BlockPos ground = Craters.ground(world, landing);
                if (ground != null && crater >= 1.0 && largeCraters < MAX_LARGE_CRATERS) {
                    largeCraters++;
                    CraterShape shape = new CraterShape(crater, crater * CRATER_DEPTH_SHARE,
                            crater * CRATER_CEILING_SHARE, CRATER_SPLASH * 0.5, seed ^ meteor.impactTick() * 31L
                            ^ Double.doubleToLongBits(landing.x));
                    Craters.blast(world, owner, ground, shape, () -> puddle(landing, radius * LARGE_PUDDLE_SHARE));
                } else {
                    puddle(landing, radius * LARGE_PUDDLE_SHARE);
                }
            }
            case SPECIAL -> {
                blast(strike, centre, radius, config.specialDamage, config.knockback * SPECIAL_KNOCKBACK_SHARE,
                        SPECIAL_LIFT);
                impact(landing, radius);
                openHazard(landing);
                puddle(landing, radius * SPECIAL_PUDDLE_SHARE);
            }
        }
    }

    private void puddle(Vec3d at, double radius) {
        if (puddles && radius > 0.0) {
            SoapPuddles.spread(world, at, radius);
        }
    }

    // ------------------------------------------------------------------------------------------- Hazard zones.

    private void openHazard(Vec3d at) {
        if (config.hazardSeconds <= 0.0 || config.hazardDamage <= 0.0f) {
            return;
        }
        if (hazards.size() >= MAX_HAZARDS) {
            hazards.remove(0);
        }
        hazards.add(new Hazard(at, age + UltimateConfig.ticks(config.hazardSeconds)));
    }

    /** Each hazard zone hurts the foes inside once a pulse ({@code heaven.hazardDamage} a second) until it is gone. */
    private void tickHazards() {
        Iterator<Hazard> iterator = hazards.iterator();
        while (iterator.hasNext()) {
            Hazard hazard = iterator.next();
            if (age >= hazard.untilTick()) {
                iterator.remove();
                continue;
            }
            if ((hazard.untilTick() - age) % HAZARD_PULSE_TICKS != 0) {
                continue;
            }
            Vec3d centre = hazard.centre().add(0.0, STRIKE_LIFT, 0.0);
            float damage = config.hazardDamage * HAZARD_PULSE_TICKS / 20.0f;
            blast(newStrike(), centre, config.hazardRadius, damage, 0.0, 0.0);
            VisualFx.burst(world, hazard.centre().add(0.0, 0.3, 0.0),
                    BubbleParticles.GLOWING_BUBBLE.of(Element.RAINBOW.color()), 6, config.hazardRadius * 0.5, 0.04);
            VisualFx.burst(world, hazard.centre().add(0.0, 0.2, 0.0), BubbleParticles.FOAM_PUFF, 4,
                    config.hazardRadius * 0.45, 0.02);
        }
    }

    // ------------------------------------------------------------------------------------- The divine meteor.

    /** The divine meteor lands: the sphere of force, the crater, the basin of solution and the spilled foam. */
    private void divineImpact() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        send(UltimateStage.HEAVEN_DIVINE_IMPACT, target, up, 0, (float) config.divineRadius);
        blast(newStrike(), target.add(0.0, 1.0, 0.0), config.divineRadius, config.divineDamage, config.knockback,
                1.0);
        impact(target, config.divineRadius);
        if (puddles) {
            SoapPuddles.launchBlobs(world, target.add(0.0, 1.0, 0.0), DIVINE_BLOBS, owner);
        }
        BlockPos ground = Craters.ground(world, target);
        Runnable afterCrater = () -> flood(ground, up);
        if (ground != null && config.craterRadius > 0.0) {
            CraterShape shape = new CraterShape(config.craterRadius, config.craterRadius * CRATER_DEPTH_SHARE,
                    config.craterRadius * CRATER_CEILING_SHARE, CRATER_SPLASH, seed);
            Craters.blast(world, owner, ground, shape, afterCrater);
        } else {
            afterCrater.run();
        }
    }

    /** The crater fills: a basin of soap solution at its bottom, puddles round it, soap spilling over the area. */
    private void flood(@Nullable BlockPos ground, Vec3d up) {
        double basin = Math.max(1.0, config.craterRadius * DIVINE_POOL_SHARE);
        if (ground != null) {
            // Pools settle into the lowest open cells under the old surface: the crater's floor.
            SolutionPools.pour(world, owner, ground.up(), basin, DIVINE_POOL_SOURCES);
        }
        if (!puddles) {
            return;
        }
        SoapPuddles.spread(world, target, config.divineRadius * DIVINE_PUDDLE_SHARE);
        int wet = Spills.spill(world, target.add(0.0, 0.5, 0.0), DIVINE_SPILL_CELLS, config.divineRadius);
        if (wet > 0) {
            send(UltimateStage.SPILL, target, up, wet, (float) config.divineRadius);
        }
    }

    @Override
    protected BurstRules rules(int tier) {
        double puddle = puddles ? 1.0 : 0.0;
        if (tier == 1) {
            // The large bubbles bite small craters only where the divine meteor may dig at all.
            double crater = config.craterRadius > 0.0 ? CASCADE_CRATER : 0.0;
            return new BurstRules(config.mediumDamage, config.mediumRadius, crater, puddle * 2.0, BUBBLES_PER_BURST,
                    SWARM_DAMAGE);
        }
        return new BurstRules(config.smallDamage, config.smallRadius, 0.0, puddle * 1.1, SWARM_PER_BURST,
                SWARM_DAMAGE);
    }
}
