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
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Bubbleling, summoned by the Bubble Wand: a little flying bubble that keeps its distance and peppers enemies
 * with small bubbles. Quick to fire, light on damage.
 */
public class BubblelingEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(10.0f, 2.0f, 0.32f, 15, 14.0, 8.0, 1, 0.5f, MinionRole.RANGED);
    private static final double KEEP_DISTANCE = 5.0;
    private static final float SHOT_SPEED = 0.9f;

    public BubblelingEntity(EntityType<? extends BubblelingEntity> type, World world) {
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
        return standOff(target, KEEP_DISTANCE, 1.5);
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!canSee(target)) {
            return false;
        }
        MinionShots.fire(world, this, owner, target, MinionProjectileEntity.Kind.BUBBLE, hitDamage(owner, false),
                0.0f, SHOT_SPEED);
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.BUBBLELING_SHOOT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.BUBBLELING_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.BUBBLELING_DEATH;
    }
}
