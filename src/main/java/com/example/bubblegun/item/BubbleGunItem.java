package com.example.bubblegun.item;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.BubbleProjectileEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * A pistol that fires {@link BubbleProjectileEntity} on right click.
 */
public class BubbleGunItem extends Item {

    private static final int COOLDOWN_TICKS = 6;
    private static final float PROJECTILE_SPEED = 1.2f;
    private static final float DIVERGENCE = 2.0f;
    private static final float SHOT_VOLUME = 0.6f;
    private static final float SHOT_BASE_PITCH = 1.4f;
    private static final float SHOT_PITCH_JITTER = 0.3f;

    /** Number of soap bubbles that scatter around the muzzle on every shot. */
    private static final int BURST_PARTICLE_COUNT = 28;
    /** Standard deviation of the spawn offset, in blocks. */
    private static final double BURST_SPREAD = 0.1;
    /** Standard deviation of the velocity on every axis, so bubbles fly in all directions. */
    private static final double BURST_SPEED = 0.12;
    private static final double MUZZLE_DISTANCE = 0.9;
    private static final double MUZZLE_DROP = 0.15;

    public BubbleGunItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (!world.isClient) {
            BubbleProjectileEntity bubble = new BubbleProjectileEntity(world, user);
            bubble.setVelocity(user, user.getPitch(), user.getYaw(), 0.0f, PROJECTILE_SPEED, DIVERGENCE);
            world.spawnEntity(bubble);

            if (world instanceof ServerWorld serverWorld) {
                spawnMuzzleBurst(serverWorld, user);
            }

            float pitch = SHOT_BASE_PITCH + (world.getRandom().nextFloat() - 0.5f) * SHOT_PITCH_JITTER;
            world.playSound(null, user.getX(), user.getY(), user.getZ(),
                    SoundEvents.ENTITY_PUFFER_FISH_BLOW_OUT, SoundCategory.PLAYERS, SHOT_VOLUME, pitch);

            // Does nothing in creative mode; breaks the gun when durability runs out.
            stack.damage(1, user, LivingEntity.getSlotForHand(hand));
        }

        user.getItemCooldownManager().set(this, COOLDOWN_TICKS);
        user.incrementStat(Stats.USED.getOrCreateStat(this));
        return TypedActionResult.success(stack, world.isClient());
    }

    /**
     * Sprays soap bubbles from the muzzle. With a positive particle count the client gives
     * every bubble a random velocity, which makes the burst scatter in all directions.
     */
    private static void spawnMuzzleBurst(ServerWorld world, PlayerEntity user) {
        Vec3d muzzle = user.getEyePos()
                .add(user.getRotationVec(1.0f).multiply(MUZZLE_DISTANCE))
                .add(0.0, -MUZZLE_DROP, 0.0);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, muzzle.x, muzzle.y, muzzle.z,
                BURST_PARTICLE_COUNT, BURST_SPREAD, BURST_SPREAD, BURST_SPREAD, BURST_SPEED);
    }
}
