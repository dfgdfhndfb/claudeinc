package com.example.bubblegun.item;

import com.example.bubblegun.entity.SoapGrenadeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/**
 * A grenade thrown with right click, see {@link SoapGrenadeEntity}.
 */
public class SoapGrenadeItem extends Item {

    private static final int COOLDOWN_TICKS = 20;
    private static final float THROW_SPEED = 1.1f;
    /** Negative values throw the grenade a little upwards, so it flies in a lob. */
    private static final float THROW_PITCH_OFFSET = -10.0f;
    private static final float THROW_DIVERGENCE = 1.0f;
    private static final float THROW_VOLUME = 0.5f;
    private static final float THROW_PITCH = 0.6f;

    public SoapGrenadeItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, THROW_VOLUME, THROW_PITCH);

        if (!world.isClient) {
            SoapGrenadeEntity grenade = new SoapGrenadeEntity(world, user);
            grenade.setItem(stack);
            grenade.setVelocity(user, user.getPitch(), user.getYaw(), THROW_PITCH_OFFSET, THROW_SPEED, THROW_DIVERGENCE);
            world.spawnEntity(grenade);
        }

        user.incrementStat(Stats.USED.getOrCreateStat(this));
        stack.decrementUnlessCreative(1, user);
        user.getItemCooldownManager().set(this, COOLDOWN_TICKS);
        return TypedActionResult.success(stack, world.isClient());
    }
}
