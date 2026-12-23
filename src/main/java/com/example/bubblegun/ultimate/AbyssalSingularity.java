package com.example.bubblegun.ultimate;

import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.GravityPull;
import com.example.bubblegun.ultimate.core.SingularityTimeline;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.Spills;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * ABYSSAL SINGULARITY — THE WORLD DEVOURER. A dark seed appears over the target, swells into a huge unstable
 * bubble singularity, drags the caster's foes (and loose items) in on spiralling paths, collapses to a point and
 * erupts: a sphere of force that hurts and hurls everything outwards, bites a crater into the ground, floods it with
 * soap and throws a ring of small cascade bubbles. No cutscene: the caster keeps playing throughout.
 *
 * <p>Players are pulled only if the config allows it and the caster could hurt them anyway (PvP rules); tamed
 * animals, villagers and the like are never pulled. Timings come from {@link SingularityTimeline}, shared with the
 * clients.
 */
public final class AbyssalSingularity extends ActiveUltimate {

    /** Things inside this share of the singularity's radius are held in its core. */
    private static final double CORE_SHARE = 0.55;
    /** How often the core crushes what it holds, ticks. */
    private static final int CRUSH_EVERY = 10;
    /** How long after the eruption the residue stage comes, ticks. */
    private static final int RESIDUE_DELAY = 12;
    /** The longest the cascade may run after the eruption, ticks. */
    private static final int CASCADE_LIMIT = 20 * 20;

    private final UltimateConfig.Singularity config;
    private final SingularityTimeline timeline;
    private final Vec3d centre;
    private int settledAt = -1;
    private int crushStrike;

    public AbyssalSingularity(ServerPlayerEntity owner, int castId, Vec3d target, long seed) {
        super(owner, UltimateKind.ABYSSAL_SINGULARITY, castId, target, seed,
                UltimateConfig.get().singularity.secondaryCount, UltimateConfig.get().apocalypse.maxSwarm);
        this.config = UltimateConfig.get().singularity;
        this.timeline = new SingularityTimeline(UltimateConfig.ticks(config.seedSeconds),
                UltimateConfig.ticks(config.growSeconds), UltimateConfig.ticks(config.pullSeconds),
                UltimateConfig.ticks(config.collapseSeconds), config.radius);
        this.centre = target.add(0.0, config.hover, 0.0);
    }

    @Override
    protected int maxTicks() {
        return timeline.eruptionTick() + CASCADE_LIMIT + UltimateConfig.ticks(config.residueSeconds);
    }

    @Override
    public boolean cancellable() {
        return age < timeline.growTick();
    }

    @Override
    protected boolean step() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        if (age == 0) {
            Vec3d look = owner.getRotationVec(1.0f);
            sendTimed(UltimateStage.CAST, centre, look, 0, 0.0f, timeline.seedTicks(), timeline.growTicks(),
                    timeline.pullTicks(), timeline.collapseTicks(), (float) timeline.radius());
            send(UltimateStage.SEED, centre, up, 0, 0.0f);
        }
        if (age == timeline.growTick()) {
            send(UltimateStage.GROW, centre, up, 0, (float) timeline.radius());
        }
        if (age == timeline.pullTick()) {
            send(UltimateStage.PULL, centre, up, 0, (float) config.pullRadius);
        }
        if (age == timeline.collapseTick()) {
            send(UltimateStage.COLLAPSE, centre, up, 0, (float) timeline.radius());
        }
        if (age >= timeline.growTick() && age < timeline.eruptionTick()) {
            pull();
        }
        if (age == timeline.eruptionTick()) {
            erupt();
        }
        if (age == timeline.eruptionTick() + RESIDUE_DELAY) {
            send(UltimateStage.RESIDUE, target, up, 0, (float) config.blastRadius);
        }
        if (age > timeline.eruptionTick() + RESIDUE_DELAY && settledAt < 0 && cascadeDone()) {
            settledAt = age;
        }
        return settledAt >= 0 && age >= settledAt + UltimateConfig.ticks(config.residueSeconds);
    }

    /** One tick of the pull. */
    private void pull() {
        double strength = config.pullStrength * timeline.pullAt(age);
        double radius = config.pullRadius;
        if (!(strength > 0.0) || !(radius > 0.0)) {
            return;
        }
        double core = Math.max(1.0, timeline.radiusAt(age) * CORE_SHARE);
        boolean crush = age % CRUSH_EVERY == 0 && config.crushDamage > 0.0f;
        if (crush) {
            crushStrike = newStrike();
        }
        Box reach = Box.of(centre, radius * 2.0, radius * 2.0, radius * 2.0);
        for (Entity entity : world.getOtherEntities(owner, reach, this::pulled)) {
            Vec3d middle = entity.getPos().add(0.0, entity.getHeight() * 0.5, 0.0);
            Vec3d toCentre = centre.subtract(middle);
            double mass = Math.max(1.0, entity.getWidth() * entity.getWidth() * entity.getHeight() / 1.08);
            Vec3d velocity = entity.getVelocity();
            Point next = GravityPull.velocity(new Point(toCentre.x, toCentre.y, toCentre.z),
                    new Point(velocity.x, velocity.y, velocity.z), strength, radius, core, mass);
            entity.setVelocity(next.x(), next.y(), next.z());
            entity.velocityModified = true;
            entity.fallDistance = 0.0f;
            if (crush && entity instanceof LivingEntity living && toCentre.length() <= core + 0.5
                    && ledger.first(crushStrike, living.getId())) {
                living.damage(source(), config.crushDamage * CRUSH_EVERY / 20.0f);
            }
        }
    }

    /** Whether the singularity drags this along. */
    private boolean pulled(Entity entity) {
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrbEntity) {
            return config.pullItems;
        }
        if (entity instanceof EnderDragonEntity || entity instanceof WitherEntity) {
            return false;
        }
        if (entity instanceof PlayerEntity && !config.pullPlayers) {
            return false;
        }
        if (!(entity instanceof LivingEntity) || !RangerHits.isFoe(owner, entity)) {
            return false;
        }
        // Enemies only: monsters, anything after the caster, and players the caster may fight.
        return entity instanceof Monster || entity instanceof PlayerEntity
                || entity instanceof MobEntity mob && mob.getTarget() == owner;
    }

    /** The eruption. */
    private void erupt() {
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        send(UltimateStage.ERUPTION, centre, up, 0, (float) config.blastRadius);
        blast(newStrike(), centre, config.blastRadius, config.damage, config.knockback, 0.8);
        if (puddles()) {
            SoapPuddles.launchBlobs(world, centre, 10, owner);
        }
        double scale = puddles() ? config.puddleScale : 0.0;
        Runnable afterCrater = () -> {
            SoapPuddles.spread(world, target, 3.5 * scale);
            int wet = Spills.spill(world, target.add(0.0, 0.5, 0.0), (int) Math.round(config.spillCells * scale),
                    config.spillRadius);
            if (wet > 0) {
                send(UltimateStage.SPILL, target, up, wet, (float) config.spillRadius);
            }
        };
        BlockPos ground = Craters.ground(world, target);
        if (ground != null && config.craterRadius > 0.0) {
            CraterShape shape = new CraterShape(config.craterRadius, config.craterRadius * 0.4,
                    config.hover + 1.0, 0.65, seed);
            Craters.blast(world, owner, ground, shape, afterCrater);
        } else {
            afterCrater.run();
        }
        int thrown = launch(centre, 2, config.secondaryCount, new double[]{0.35, 0.7}, new double[]{0.2, 0.55});
        if (thrown > 0) {
            send(UltimateStage.MULTIPLY_LAUNCH, centre, up, thrown, 0.0f);
        }
    }

    @Override
    protected BurstRules rules(int tier) {
        return new BurstRules(config.secondaryDamage, 2.4, 1.0, 1.2 * config.puddleScale, 4,
                UltimateConfig.get().apocalypse.bloomDamage);
    }
}
