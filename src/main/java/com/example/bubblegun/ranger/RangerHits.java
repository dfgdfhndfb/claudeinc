package com.example.bubblegun.ranger;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.ranger.armor.RangerArmorTier;
import com.example.bubblegun.ranger.armor.RangerSetBonus;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.RangerStats;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summoner.SummonerEffects;
import com.example.bubblegun.summoner.whip.WhipEffects;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.CritFx;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Tameable;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.SnowGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Every hit of the ranger class goes through here, on the server: one damage source per hit
 * ({@link RangerDamage#shot}), critical hits, marks, set bonuses, elements, knockback, and the shared pieces built
 * on hits: explosions (which never break blocks), chains of lightning and pulls. Projectiles, fields and critters
 * call these; nothing here spawns anything.
 */
public final class RangerHits {

    /** Slowness of a frost hit, ticks (before the frost set's bonus). */
    private static final int FROST_TICKS = 60;
    /** How much longer frost lasts with the frost set. */
    private static final float FROST_SET_DURATION = 1.5f;
    private static final float EMBER_SECONDS = 3.0f;
    private static final int VENOM_TICKS = 80;
    private static final int SHOCK_TICKS = 60;
    private static final int GLOW_TICKS = 40;
    /** Explosion damage at the edge, as a share of its centre damage. */
    private static final float EXPLOSION_EDGE_SHARE = 0.5f;
    private static final float EXPLOSION_KNOCKBACK = 0.6f;
    private static final float HIT_VOLUME = 0.55f;

    private RangerHits() {
    }

    /**
     * Where a hit comes from.
     *
     * @param world     the world
     * @param owner     the shooter, credited with the hit
     * @param entity    what strikes (projectile, field, critter), or {@code null} for the shooter's own hand
     * @param origin    where the blow comes from (knockback pushes away from it)
     * @param weaponId  the weapon that fired it
     * @param traits    the traits of what strikes (element, marks, crits, knockback)
     * @param knockback base knockback
     */
    public record HitSource(ServerWorld world, ServerPlayerEntity owner, @Nullable Entity entity, Vec3d origin,
                            String weaponId, ProjectileTraits traits, float knockback) {

        /** This source pushing away from another point. */
        public HitSource at(Vec3d point) {
            return new HitSource(world, owner, entity, point, weaponId, traits, knockback);
        }

        /** This source with other traits. */
        public HitSource with(ProjectileTraits other) {
            return new HitSource(world, owner, entity, origin, weaponId, other, knockback);
        }
    }

    /**
     * Whether a ranger shot of {@code owner} may hurt {@code entity} when it strikes it: a living, attackable
     * creature that is not the owner, nor what they ride or what rides them, nor their pet, mount or minion, nor a
     * player they may not hurt (or one in creative mode).
     */
    public static boolean canHurt(PlayerEntity owner, @Nullable Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity == owner || !living.isAlive()
                || !living.isAttackable() || living.isInvulnerable() || living.isSpectator()) {
            return false;
        }
        if (living == owner.getVehicle() || living.hasPassenger(owner) || owner.hasPassenger(living)) {
            return false;
        }
        if (living instanceof MinionEntity minion && minion.isOwnedBy(owner)) {
            return false;
        }
        if (living instanceof PlayerEntity other && (!owner.shouldDamagePlayer(other) || other.isCreative())) {
            return false;
        }
        return !(living instanceof Tameable pet && owner.getUuid().equals(pet.getOwnerUuid()));
    }

    /**
     * Whether {@code entity} is an enemy the owner's shots go after by themselves and their blasts, fields and
     * chains reach: a creature they may hurt ({@link #canHurt}) that is not an armour stand, anyone's tamed animal
     * or mount, a villager or trader, or a golem a player made. The owner can still shoot those on purpose.
     */
    public static boolean isFoe(PlayerEntity owner, @Nullable Entity entity) {
        if (!canHurt(owner, entity)) {
            return false;
        }
        if (entity instanceof ArmorStandEntity || entity instanceof MerchantEntity
                || entity instanceof SnowGolemEntity) {
            return false;
        }
        if (entity instanceof IronGolemEntity golem && golem.isPlayerCreated()) {
            return false;
        }
        return !(entity instanceof Tameable pet && pet.getOwnerUuid() != null);
    }

    /**
     * Strikes a creature once.
     *
     * @param damage the hit's damage before marks, set bonuses and critical hits
     * @param direct whether the weapon's own projectile struck (only those can be critical and wake the weapon's
     *               on-hit mechanic); explosions, chains, fields and critters are not direct
     * @return whether it was hurt
     */
    public static boolean strike(HitSource source, LivingEntity target, float damage, boolean direct) {
        ServerPlayerEntity owner = source.owner();
        if (!(damage > 0.0f) || !Float.isFinite(damage) || !canHurt(owner, target)) {
            return false;
        }
        ProjectileTraits traits = source.traits();
        RangerArmorTier set = RangerSetBonus.fullSet(owner);
        float amount = damage;
        float mark = RangerEffects.markBonus(target);
        if (mark > 0.0f) {
            amount *= 1.0f + mark + (set != null ? set.markedBonus() : 0.0f);
        }
        if (set != null && traits.element() != Element.NONE) {
            amount *= 1.0f + set.elementalBonus();
        }
        boolean critical = false;
        if (direct) {
            RangerStats stats = RangerAttributes.of(owner);
            critical = owner.getRandom().nextFloat() < stats.critChance() + traits.critBonus();
            if (critical) {
                amount *= RangerLimits.CRIT_MULTIPLIER;
            }
        }
        // Each projectile keeps its own pace (and its own once-per-ten-ticks rule); a fast rifle must not bounce
        // off the target's brief invulnerability after the previous round.
        int invulnerability = target.timeUntilRegen;
        target.timeUntilRegen = 0;
        if (!target.damage(RangerDamage.shot(source.world(), source.entity(), owner), amount)) {
            // The blow did not land (a shield, a totem-less immunity): the target keeps its invulnerability.
            target.timeUntilRegen = invulnerability;
            return false;
        }
        knockAway(target, source.origin(), source.knockback() + traits.knockback());
        applyElement(owner, target, traits.element(), traits.elementLevel(), set);
        if (traits.markLevel() >= 0) {
            target.addStatusEffect(new StatusEffectInstance(RangerEffects.MARK, traits.markTicks(),
                    traits.markLevel()), owner);
        }
        if (critical) {
            CritFx.play(owner, target);
            play(source.world(), target.getPos(), RangerSounds.CRIT, 0.9f);
            RangerNetworking.event(owner, source.weaponId(), RangerEvent.CRITICAL, 1.0f, 0);
        } else if (direct) {
            play(source.world(), target.getPos(), RangerSounds.HIT, HIT_VOLUME);
        }
        if (direct) {
            RangerCombat.onDirectHit(owner, source.weaponId(), target, amount);
        }
        return true;
    }

    /**
     * What an element does to a creature it hits.
     *
     * @param level how much stronger than usual (amplifiers)
     * @param set   the shooter's full ranger set, or {@code null}
     */
    public static void applyElement(ServerPlayerEntity owner, LivingEntity target, Element element, int level,
                                    @Nullable RangerArmorTier set) {
        ServerWorld world = owner.getServerWorld();
        Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
        switch (element) {
            case FROST -> {
                int frost = set != null ? set.frostLevel() : 0;
                int ticks = Math.round(FROST_TICKS * (frost > 0 ? FROST_SET_DURATION : 1.0f));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 1 + level + frost),
                        owner);
                VisualFx.burst(world, at, ParticleTypes.SNOWFLAKE, 6, 0.25, 0.04);
            }
            case EMBER -> {
                target.setOnFireFor(EMBER_SECONDS + level);
                VisualFx.burst(world, at, ParticleTypes.FLAME, 5, 0.2, 0.03);
            }
            case VENOM -> {
                int venom = set != null ? set.venomLevel() : 0;
                target.addStatusEffect(new StatusEffectInstance(WhipEffects.SOAP_VENOM, VENOM_TICKS, level + venom),
                        owner);
                VisualFx.burst(world, at, ParticleTypes.ITEM_SLIME, 4, 0.2, 0.03);
            }
            case ELECTRIC -> {
                target.addStatusEffect(new StatusEffectInstance(SummonerEffects.SHOCKED, SHOCK_TICKS, level), owner);
                VisualFx.burst(world, at, ParticleTypes.ELECTRIC_SPARK, 6, 0.25, 0.15);
            }
            case CELESTIAL -> {
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, GLOW_TICKS, 0), owner);
                VisualFx.burst(world, at, ParticleTypes.END_ROD, 4, 0.2, 0.05);
            }
            case ABYSSAL -> VisualFx.burst(world, at, ParticleTypes.REVERSE_PORTAL, 6, 0.25, 0.05);
            case NONE, RAINBOW -> {
            }
        }
    }

    /**
     * An explosion of foam and bubbles: hurts everything in {@code radius} (less towards the edge), pushes it out
     * and shows the blast. Never breaks or changes a block.
     *
     * @param damage damage at the centre
     * @param spared a creature left out (the one the projectile already struck), or {@code null}
     */
    public static void explode(HitSource source, Vec3d center, float radius, float damage, @Nullable Entity spared) {
        if (!(radius > 0.0f)) {
            return;
        }
        HitSource blast = source.at(center);
        for (LivingEntity target : around(source.world(), source.owner(), center, radius)) {
            if (target == spared) {
                continue;
            }
            double distance = Math.sqrt(closestPoint(target.getBoundingBox(), center).squaredDistanceTo(center));
            float falloff = 1.0f - (1.0f - EXPLOSION_EDGE_SHARE) * (float) MathHelper.clamp(distance / radius, 0, 1);
            if (strike(blast, target, damage * falloff, false)) {
                knockAway(target, center, EXPLOSION_KNOCKBACK);
            }
        }
        int color = source.traits().element().color();
        ServerWorld world = source.world();
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(color, radius), 1, 0.0, 0.0);
        VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(color), Math.round(6 * radius), radius * 0.4,
                0.15);
        VisualFx.burst(world, center, BubbleParticles.FOAM_PUFF, Math.round(5 * radius), radius * 0.35, 0.05);
        VisualFx.burst(world, center, ModParticles.SOAP_BUBBLE, Math.round(8 * radius), radius * 0.5, 0.2);
        play(world, center, RangerSounds.EXPLOSION, Math.min(1.5f, 0.5f + radius * 0.2f));
    }

    /**
     * Lightning leaps from {@code first} to up to {@link ProjectileTraits#chain()} more creatures, each the nearest
     * not yet struck within {@link ProjectileTraits#chainRange()} of the last.
     *
     * @param damage the damage of the hit the chain starts from
     * @return the creatures the chain struck (not {@code first}), so a piercing projectile does not strike them
     *         again as it flies on
     */
    public static List<LivingEntity> chain(HitSource source, LivingEntity first, float damage) {
        ProjectileTraits traits = source.traits();
        if (traits.chain() <= 0) {
            return List.of();
        }
        List<LivingEntity> chained = new ArrayList<>();
        Set<LivingEntity> struck = new HashSet<>();
        struck.add(first);
        LivingEntity current = first;
        for (int jump = 0; jump < traits.chain(); jump++) {
            Vec3d from = current.getPos().add(0.0, current.getHeight() * 0.5, 0.0);
            LivingEntity next = null;
            for (LivingEntity candidate : around(source.world(), source.owner(), from, traits.chainRange())) {
                if (!struck.contains(candidate)) {
                    next = candidate;
                    break;
                }
            }
            if (next == null) {
                return chained;
            }
            Vec3d to = next.getPos().add(0.0, next.getHeight() * 0.5, 0.0);
            VisualFx.line(source.world(), from, to, ParticleTypes.ELECTRIC_SPARK, 6);
            if (strike(source.at(from), next, damage * traits.chainShare(), false)) {
                chained.add(next);
            }
            struck.add(next);
            current = next;
        }
        return chained;
    }

    /** Pulls a creature towards a point by {@code strength} blocks per tick at most. */
    public static void pull(LivingEntity target, Vec3d center, double strength) {
        Vec3d toCenter = center.subtract(target.getPos().add(0.0, target.getHeight() * 0.5, 0.0));
        double distance = toCenter.length();
        if (distance < 0.3) {
            return;
        }
        Vec3d push = toCenter.multiply(Math.min(strength, distance * 0.5) / distance);
        target.setVelocity(target.getVelocity().multiply(0.6).add(push));
        target.velocityModified = true;
    }

    /** Pushes a creature away from a point. */
    public static void knockAway(LivingEntity target, Vec3d from, float strength) {
        if (!(strength > 0.0f)) {
            return;
        }
        double dx = from.x - target.getX();
        double dz = from.z - target.getZ();
        if (dx * dx + dz * dz < 1.0e-6) {
            dx = 0.01;
        }
        target.takeKnockback(strength, dx, dz);
    }

    /**
     * The owner's foes ({@link #isFoe}) within {@code radius} of a point (to the nearest point of their box), nearest
     * first: what blasts, fields and chains reach.
     */
    public static List<LivingEntity> around(ServerWorld world, PlayerEntity owner, Vec3d center, double radius) {
        if (!(radius > 0.0)) {
            return List.of();
        }
        List<LivingEntity> found = new ArrayList<>(world.getEntitiesByClass(LivingEntity.class,
                Box.of(center, radius * 2, radius * 2, radius * 2), entity -> isFoe(owner, entity)
                        && closestPoint(entity.getBoundingBox(), center).squaredDistanceTo(center) <= radius * radius));
        found.sort(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(center)));
        return found;
    }

    /**
     * The owner's foes within {@code radius} of a point, best target first: creatures going for the owner, then
     * monsters, then the rest, each group nearest first. What homing shots, critters and portals pick from.
     */
    public static List<LivingEntity> targets(ServerWorld world, PlayerEntity owner, Vec3d center, double radius) {
        List<LivingEntity> found = new ArrayList<>(around(world, owner, center, radius));
        found.sort(Comparator.<LivingEntity>comparingInt(entity -> threat(owner, entity))
                .thenComparingDouble(entity -> entity.squaredDistanceTo(center)));
        return found;
    }

    /** 0 for a creature going for the owner, 1 for another monster, 2 for anything else. */
    private static int threat(PlayerEntity owner, LivingEntity entity) {
        if (entity instanceof MobEntity mob && mob.getTarget() == owner) {
            return 0;
        }
        return entity instanceof Monster ? 1 : 2;
    }

    /** The point of a box nearest to another point. */
    public static Vec3d closestPoint(Box box, Vec3d point) {
        return new Vec3d(MathHelper.clamp(point.x, box.minX, box.maxX), MathHelper.clamp(point.y, box.minY,
                box.maxY), MathHelper.clamp(point.z, box.minZ, box.maxZ));
    }

    /** Plays a sound at a point for everyone around. */
    public static void play(ServerWorld world, Vec3d at, @Nullable SoundEvent sound, float volume) {
        if (sound != null) {
            world.playSound(null, at.x, at.y, at.z, sound, SoundCategory.PLAYERS, volume,
                    0.92f + world.getRandom().nextFloat() * 0.16f);
        }
    }
}
