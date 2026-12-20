package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * A test ground for the ultimates ({@code /bubblegun ultimate arena}): a field of natural terrain in front of the
 * player (grass over dirt over stone, sand and gravel patches, a hill, a pond's hollow, flowers), a small stone-brick
 * hut with a chest that the blasts must leave alone (it is not natural terrain, and the chest is a block entity),
 * training dummies that stand still but can be pulled and thrown, and a scatter of loose items for the singularity
 * to draw in. {@code /bubblegun ultimate demo <id>} then casts at its centre without cooldown.
 */
public final class UltimateArena {

    /** Command tag of the arena's dummies. */
    public static final String DUMMY_TAG = "bubblegun_ultimate_dummy";
    /** The arena's centre lies this far in front of where it is built. */
    public static final int CENTRE_AHEAD = 26;
    private static final int HALF_WIDTH = 30;
    private static final int CLEAR_HEIGHT = 24;
    private static final float DUMMY_HEALTH = 600.0f;

    /** The centre of the last arena built in each world. */
    private static final Map<String, BlockPos> CENTRES = new HashMap<>();

    private UltimateArena() {
    }

    /** Builds the arena in front of the player and places them at its near edge, facing it. */
    public static void build(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos origin = player.getBlockPos();
        BlockPos centre = origin.add(0, 0, CENTRE_AHEAD);
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        BlockState air = Blocks.AIR.getDefaultState();
        for (BlockPos pos : BlockPos.iterate(centre.add(-HALF_WIDTH, 0, -HALF_WIDTH),
                centre.add(HALF_WIDTH, CLEAR_HEIGHT, HALF_WIDTH))) {
            world.setBlockState(pos, air, flags);
        }
        for (BlockPos pos : BlockPos.iterate(centre.add(-HALF_WIDTH, -8, -HALF_WIDTH),
                centre.add(HALF_WIDTH, -1, HALF_WIDTH))) {
            int depth = -pos.getY() + centre.getY();
            BlockState ground = depth == 1 ? Blocks.GRASS_BLOCK.getDefaultState()
                    : depth <= 4 ? Blocks.DIRT.getDefaultState() : Blocks.STONE.getDefaultState();
            world.setBlockState(pos, ground, flags);
        }
        patch(world, centre.add(-12, -1, 6), 5, Blocks.SAND.getDefaultState(), flags);
        patch(world, centre.add(13, -1, -9), 4, Blocks.GRAVEL.getDefaultState(), flags);
        patch(world, centre.add(4, -1, 15), 4, Blocks.COARSE_DIRT.getDefaultState(), flags);
        hill(world, centre.add(-15, 0, -12), 6, 4, flags);
        // A shallow hollow for the spill to fill.
        for (BlockPos pos : BlockPos.iterate(centre.add(7, -2, 4), centre.add(11, -1, 8))) {
            world.setBlockState(pos, air, flags);
        }
        hut(world, centre.add(16, 0, 12), flags);
        for (BlockPos pos : BlockPos.iterate(centre.add(-HALF_WIDTH + 2, 0, -HALF_WIDTH + 2),
                centre.add(HALF_WIDTH - 2, 0, HALF_WIDTH - 2))) {
            int hash = Math.floorMod(pos.getX() * 73856093 ^ pos.getZ() * 19349663, 23);
            if (world.getBlockState(pos.down()).isOf(Blocks.GRASS_BLOCK) && world.getBlockState(pos).isAir()) {
                if (hash == 0) {
                    world.setBlockState(pos, Blocks.DANDELION.getDefaultState(), flags);
                } else if (hash == 1) {
                    world.setBlockState(pos, Blocks.CORNFLOWER.getDefaultState(), flags);
                } else if (hash < 6) {
                    world.setBlockState(pos, Blocks.SHORT_GRASS.getDefaultState(), flags);
                }
            }
        }
        for (LivingEntity old : world.getEntitiesByClass(LivingEntity.class, Box.of(Vec3d.ofCenter(centre),
                HALF_WIDTH * 3.0, 60.0, HALF_WIDTH * 3.0), entity -> entity.getCommandTags().contains(DUMMY_TAG))) {
            old.discard();
        }
        int[][] ring = {{0, 0}, {-5, 3}, {5, 3}, {-3, -6}, {4, -6}, {-10, 10}, {10, 10}, {-14, -2}, {14, -2},
                {0, 15}, {-8, 18}, {9, 19}};
        for (int[] spot : ring) {
            dummy(world, EntityType.HUSK.create(world), centre.add(spot[0], 0, spot[1]));
        }
        dummy(world, EntityType.RAVAGER.create(world), centre.add(-18, 0, 14));
        dummy(world, EntityType.SPIDER.create(world), centre.add(18, 0, -16));
        for (int index = 0; index < 10; index++) {
            double angle = index * Math.PI * 2.0 / 10.0;
            ItemEntity item = new ItemEntity(world, centre.getX() + 0.5 + Math.cos(angle) * 9.0, centre.getY() + 0.2,
                    centre.getZ() + 0.5 + Math.sin(angle) * 9.0, new ItemStack(Items.SLIME_BALL, 1 + index % 3));
            item.setPickupDelay(200);
            world.spawnEntity(item);
        }
        CENTRES.put(world.getRegistryKey().getValue().toString(), centre);
        player.networkHandler.requestTeleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0f, 12.0f);
        BubbleGunMod.LOGGER.info("Bubble Gun ultimate: arena built, centre {}", centre.toShortString());
    }

    /**
     * Where a demonstration lands: the centre of the arena in the player's world if they are near it, else where
     * they look.
     */
    public static Vec3d demoTarget(ServerPlayerEntity player) {
        BlockPos centre = CENTRES.get(player.getServerWorld().getRegistryKey().getValue().toString());
        if (centre != null && centre.isWithinDistance(player.getPos(), 96.0)) {
            return Vec3d.ofBottomCenter(centre);
        }
        return UltimateCommands.lookPoint(player);
    }

    /** The centre of the last arena built in a world (by its id), or null. */
    @Nullable
    public static BlockPos centre(String world) {
        return CENTRES.get(world);
    }

    private static void patch(ServerWorld world, BlockPos centre, int radius, BlockState state, int flags) {
        for (BlockPos pos : BlockPos.iterate(centre.add(-radius, 0, -radius), centre.add(radius, 0, radius))) {
            double dx = pos.getX() - centre.getX();
            double dz = pos.getZ() - centre.getZ();
            if (dx * dx + dz * dz <= radius * radius + Math.floorMod(pos.getX() * 31 + pos.getZ() * 17, 5)) {
                world.setBlockState(pos, state, flags);
            }
        }
    }

    private static void hill(ServerWorld world, BlockPos base, int radius, int height, int flags) {
        for (int up = 0; up < height; up++) {
            int layer = radius - up * radius / height;
            for (BlockPos pos : BlockPos.iterate(base.add(-layer, up, -layer), base.add(layer, up, layer))) {
                double dx = pos.getX() - base.getX();
                double dz = pos.getZ() - base.getZ();
                if (dx * dx + dz * dz <= layer * layer) {
                    world.setBlockState(pos, up == height - 1 ? Blocks.GRASS_BLOCK.getDefaultState()
                            : Blocks.DIRT.getDefaultState(), flags);
                }
            }
        }
    }

    private static void hut(ServerWorld world, BlockPos corner, int flags) {
        BlockState wall = Blocks.STONE_BRICKS.getDefaultState();
        for (BlockPos pos : BlockPos.iterate(corner, corner.add(4, 3, 4))) {
            int x = pos.getX() - corner.getX();
            int z = pos.getZ() - corner.getZ();
            boolean edge = x == 0 || x == 4 || z == 0 || z == 4 || pos.getY() == corner.getY() + 3;
            if (edge) {
                world.setBlockState(pos, wall, flags);
            }
        }
        world.setBlockState(corner.add(2, 0, 0), Blocks.AIR.getDefaultState(), flags);
        world.setBlockState(corner.add(2, 1, 0), Blocks.AIR.getDefaultState(), flags);
        world.setBlockState(corner.add(2, 0, 2), Blocks.CHEST.getDefaultState(), Block.NOTIFY_ALL);
    }

    private static void dummy(ServerWorld world, @Nullable MobEntity mob, BlockPos at) {
        if (mob == null) {
            return;
        }
        mob.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180.0f, 0.0f);
        mob.setPersistent();
        mob.setSilent(true);
        mob.addCommandTag(DUMMY_TAG);
        // Rooted rather than mindless: they cannot walk, but pulls and blasts still move them.
        mob.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, StatusEffectInstance.INFINITE, 9, false,
                false));
        mob.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, StatusEffectInstance.INFINITE, 9, false,
                false));
        EntityAttributeInstance health = mob.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(DUMMY_HEALTH);
        }
        mob.setHealth(mob.getMaxHealth());
        world.spawnEntity(mob);
    }
}
