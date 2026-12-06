package com.example.bubblegun.summoner.whip;

import com.example.bubblegun.summoner.SummonerMaterials;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.random.Random;

/**
 * Where the whips' rare materials come from beyond the creatures' loot tables: the Ender Dragon sheds
 * {@value #MIN_SCALES} to {@value #MAX_SCALES} Dragon Scales every time it dies (the first time and every time it is
 * summoned again), and an Elder Guardian leaves {@value #MIN_ESSENCE} to {@value #MAX_ESSENCE} Hydra Essences.
 *
 * <p>The dragon does not die like other creatures (it plays out its death over the exit portal and is then removed),
 * so the scales come when it is removed as killed. They are scattered in a ring round the place it vanished, wide
 * enough to land beside the exit portal rather than fall through it.
 */
public final class WhipDrops {

    private static final int MIN_SCALES = 5;
    private static final int MAX_SCALES = 8;
    /** How far from the dragon's last place the scales land, blocks (the exit portal is about 3 across). */
    private static final double SCATTER_MIN = 5.0;
    private static final double SCATTER_MAX = 7.0;
    private static final int MIN_ESSENCE = 2;
    private static final int MAX_ESSENCE = 3;

    private WhipDrops() {
    }

    /** Starts dropping the scales. Call once from the common entrypoint. */
    public static void initialize() {
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof EnderDragonEntity && entity.getRemovalReason() == Entity.RemovalReason.KILLED) {
                shed(world, entity);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ElderGuardianEntity) {
                Random random = entity.getRandom();
                int count = MIN_ESSENCE + random.nextInt(MAX_ESSENCE - MIN_ESSENCE + 1);
                entity.dropStack(new ItemStack(SummonerMaterials.HYDRA_ESSENCE, count));
            }
        });
    }

    private static void shed(ServerWorld world, Entity dragon) {
        Random random = dragon.getRandom();
        int count = MIN_SCALES + random.nextInt(MAX_SCALES - MIN_SCALES + 1);
        for (int index = 0; index < count; index++) {
            double angle = (index + random.nextDouble() * 0.5) * Math.PI * 2.0 / count;
            double distance = SCATTER_MIN + random.nextDouble() * (SCATTER_MAX - SCATTER_MIN);
            ItemEntity scale = new ItemEntity(world, dragon.getX() + Math.cos(angle) * distance, dragon.getY(),
                    dragon.getZ() + Math.sin(angle) * distance, new ItemStack(SummonerMaterials.DRAGON_SCALE), 0.0,
                    0.1, 0.0);
            scale.setToDefaultPickupDelay();
            world.spawnEntity(scale);
        }
    }
}
