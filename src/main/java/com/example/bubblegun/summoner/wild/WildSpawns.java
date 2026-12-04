package com.example.bubblegun.summoner.wild;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.WorldAccess;

/** Natural spawn rules of the wild bubble creatures. */
public final class WildSpawns {

    /** The Bubble Mimic only spawns this deep or deeper. */
    public static final int MIMIC_MAX_Y = 20;

    private WildSpawns() {
    }

    /** Shore creatures: on sand, gravel or grass, in daylight-level light. */
    public static boolean canSpawnOnShore(EntityType<? extends MobEntity> type, ServerWorldAccess world,
                                          SpawnReason reason, BlockPos pos, Random random) {
        BlockState ground = world.getBlockState(pos.down());
        boolean shoreGround = ground.isIn(BlockTags.SAND) || ground.isIn(BlockTags.ANIMALS_SPAWNABLE_ON)
                || ground.isOf(Blocks.GRAVEL);
        return shoreGround && world.getBaseLightLevel(pos, 0) > 8;
    }

    /** Hostile creatures: dark enough and not on peaceful, like vanilla monsters. */
    public static boolean canSpawnHostile(EntityType<? extends MobEntity> type, ServerWorldAccess world,
                                          SpawnReason reason, BlockPos pos, Random random) {
        return world.getDifficulty() != Difficulty.PEACEFUL && HostileEntity.isSpawnDark(world, pos, random)
                && MobEntity.canMobSpawn(type, world, reason, pos, random);
    }

    /** The Bubble Mimic: a hostile creature deep underground. */
    public static boolean canSpawnMimic(EntityType<? extends MobEntity> type, ServerWorldAccess world,
                                        SpawnReason reason, BlockPos pos, Random random) {
        return pos.getY() <= MIMIC_MAX_Y && canSpawnHostile(type, world, reason, pos, random);
    }

    /** The Soap Moth: at night, out under the open sky. */
    public static boolean canSpawnMoth(EntityType<? extends MobEntity> type, ServerWorldAccess world,
                                       SpawnReason reason, BlockPos pos, Random random) {
        if (reason == SpawnReason.SPAWNER || reason == SpawnReason.SPAWN_EGG) {
            return true;
        }
        return isNight(world) && world.isSkyVisible(pos)
                && pos.getY() >= world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1;
    }

    private static boolean isNight(WorldAccess world) {
        long time = world.getLevelProperties().getTimeOfDay() % 24000L;
        return time >= 13000L && time <= 23000L;
    }
}
