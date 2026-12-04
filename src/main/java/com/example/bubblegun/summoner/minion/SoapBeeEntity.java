package com.example.bubblegun.summoner.minion;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.CombatMinionEntity;
import com.example.bubblegun.summon.MinionRole;
import com.example.bubblegun.summon.MinionStats;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A Soap Bee of the swarm summoned by the Bubble Hive. Each bee hunts on its own, stings fast with a little soap
 * flash, and after a few stings flies back to its owner to rest before the next run. The hive summons a swarm of
 * three for one minion slot: the first bee leads and takes the slot, the others follow it and pop when it is
 * gone.
 */
public class SoapBeeEntity extends CombatMinionEntity {

    public static final MinionStats STATS =
            new MinionStats(6.0f, 1.5f, 0.45f, 10, 14.0, 0.4, 1, 0.3f, MinionRole.MELEE);
    /** Bees in one swarm. */
    public static final int SWARM_SIZE = 3;
    private static final int STINGS_PER_RUN = 3;
    private static final int REST_TICKS = 40;
    private static final String NBT_LEADER = "SwarmLeader";
    /** Whether this bee follows a leader; synced, so clients count the swarm's slots right. */
    private static final TrackedData<Boolean> FOLLOWER =
            DataTracker.registerData(SoapBeeEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    @Nullable
    private UUID leader;
    private int stings;
    private int restLeft;

    public SoapBeeEntity(EntityType<? extends SoapBeeEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(FOLLOWER, false);
    }

    /** Makes this bee follow {@code leaderBee}: it takes no slot and pops when the leader is gone. */
    public void followLeader(SoapBeeEntity leaderBee) {
        this.leader = leaderBee.getUuid();
        dataTracker.set(FOLLOWER, true);
    }

    @Override
    public int slotCost() {
        return dataTracker.get(FOLLOWER) ? 0 : stats().slotCost();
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
    protected boolean canFight() {
        return restLeft <= 0;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (restLeft > 0) {
            restLeft--;
        }
        if (leader != null && age % 20 == 0 && getWorld() instanceof ServerWorld world) {
            Entity leaderBee = world.getEntity(leader);
            if (leaderBee == null || !leaderBee.isAlive()) {
                pop();
            }
        }
    }

    @Override
    protected boolean attack(ServerWorld world, PlayerEntity owner, LivingEntity target) {
        if (!hurt(world, owner, target, hitDamage(owner, false))) {
            return false;
        }
        world.spawnParticles(ModParticles.SOAP_BUBBLE, target.getX(), target.getBodyY(0.6), target.getZ(), 5,
                0.2, 0.2, 0.2, 0.08);
        world.spawnParticles(ParticleTypes.FLASH, target.getX(), target.getBodyY(0.6), target.getZ(), 1,
                0.0, 0.0, 0.0, 0.0);
        if (++stings >= STINGS_PER_RUN) {
            stings = 0;
            restLeft = REST_TICKS;
        }
        return true;
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.SOAP_BEE_STING;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.SOAP_BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.SOAP_BEE_DEATH;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (leader != null) {
            nbt.putUuid(NBT_LEADER, leader);
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        leader = nbt.containsUuid(NBT_LEADER) ? nbt.getUuid(NBT_LEADER) : null;
        dataTracker.set(FOLLOWER, leader != null);
    }
}
