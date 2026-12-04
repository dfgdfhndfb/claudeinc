package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.MinionProjectileEntity;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Celestial Spirit, summoned by the Celestial Soap Core: a radiant star spirit, the summoner's mightiest
 * minion. It fires star bolts that splash around the hit, and every few seconds calls down a starfall: stars
 * rain from the sky onto up to four enemies around its target, and its light mends its owner a little. Takes
 * three minion slots.
 */
public class CelestialSpiritEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(60.0f, 10.0f, 0.3f, 30, 20.0, 14.0, 3, 1.5f, MinionRole.AREA);
    private static final double KEEP_DISTANCE = 6.0;
    private static final float SHOT_SPEED = 1.0f;
    private static final float SPLASH_SHARE = 0.4f;
    private static final int STARFALL_INTERVAL_TICKS = 160;
    private static final double STARFALL_RADIUS = 8.0;
    private static final int STARFALL_TARGETS = 4;
    private static final int STARS_PER_TARGET = 2;
    private static final double STARFALL_HEIGHT = 9.0;
    private static final double STARFALL_SPREAD = 1.2;
    private static final float STARFALL_SPEED = 1.1f;
    private static final float OWNER_HEAL = 2.0f;

    /** Age at which it may call a starfall again (not saved). */
    private int nextStarfallAge;

    public CelestialSpiritEntity(EntityType<? extends CelestialSpiritEntity> type, World world) {
        super(type, world);
    }

    @Override
    public MinionStats stats() {
        return STATS;
    }

    @Override
    protected boolean flies() {
        return true;
    }

    @Override
    protected Vec3d combatGoal(PlayerEntity owner, LivingEntity target) {
        return standOff(target, KEEP_DISTANCE, 3.0);
    }

    @Override
    protected boolean inAttackRange(LivingEntity victim) {
        return squaredDistanceTo(victim) <= stats().attackRange() * stats().attackRange();
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!canSee(target)) {
            return false;
        }
        float splash = hitDamage(owner, true) * SPLASH_SHARE;
        MinionShots.fire(world, this, owner, target, MinionProjectileEntity.Kind.STAR, hitDamage(owner, false),
                splash, SHOT_SPEED);
        if (age >= nextStarfallAge) {
            nextStarfallAge = age + STARFALL_INTERVAL_TICKS;
            starfall(world, owner, target, splash);
        }
        return true;
    }

    /** The special ability: stars fall on the enemies around the target, and the owner is mended a little. */
    private void starfall(ServerWorld world, PlayerEntity owner, LivingEntity target, float splash) {
        List<LivingEntity> enemies = enemiesAround(owner, target.getPos(), STARFALL_RADIUS);
        float damage = hitDamage(owner, true);
        for (LivingEntity enemy : enemies.subList(0, Math.min(STARFALL_TARGETS, enemies.size()))) {
            Vec3d sky = skyAbove(world, enemy);
            for (int i = 0; i < STARS_PER_TARGET; i++) {
                Vec3d from = sky.add((random.nextDouble() - 0.5) * 2.0 * STARFALL_SPREAD, 0.0,
                        (random.nextDouble() - 0.5) * 2.0 * STARFALL_SPREAD);
                MinionShots.fireFrom(world, this, owner, from, enemy, MinionProjectileEntity.Kind.STAR, damage,
                        splash, STARFALL_SPEED);
            }
        }
        owner.heal(OWNER_HEAL);
        world.playSound(null, target.getX(), target.getY(), target.getZ(), SummonerSounds.CELESTIAL_SPIRIT_STARFALL,
                SoundCategory.PLAYERS, 1.0f, 1.0f);
        playSpecialAnimation();
    }

    /** The highest free point up to {@link #STARFALL_HEIGHT} blocks above an enemy (under any roof). */
    private Vec3d skyAbove(ServerWorld world, LivingEntity enemy) {
        Vec3d eyes = enemy.getEyePos();
        Vec3d top = eyes.add(0.0, STARFALL_HEIGHT, 0.0);
        BlockHitResult roof = world.raycast(new RaycastContext(eyes, top, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, this));
        return roof.getType() == HitResult.Type.MISS ? top : roof.getPos().subtract(0.0, 0.6, 0.0);
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.CELESTIAL_SPIRIT_BEAM;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.CELESTIAL_SPIRIT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.CELESTIAL_SPIRIT_DEATH;
    }
}
