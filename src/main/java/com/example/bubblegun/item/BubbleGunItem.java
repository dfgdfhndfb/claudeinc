package com.example.bubblegun.item;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModComponents;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.BigBubbleEntity;
import com.example.bubblegun.entity.BubbleProjectileEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * A pistol that fires soap bubbles on right click. Sneak + right click switches the {@link FireMode}.
 */
public class BubbleGunItem extends Item {

    private static final String MODE_MESSAGE_KEY = "message." + BubbleGunMod.MOD_ID + ".mode";
    private static final String MODE_TOOLTIP_KEY = "tooltip." + BubbleGunMod.MOD_ID + ".mode";
    private static final String SWITCH_HINT_KEY = "tooltip." + BubbleGunMod.MOD_ID + ".switch_hint";

    // Single shot (also the speed of the bubbles in a burst).
    private static final int SINGLE_COOLDOWN_TICKS = 6;
    private static final float SINGLE_SPEED = 1.2f;
    private static final float SINGLE_DIVERGENCE = 2.0f;
    private static final int SINGLE_MUZZLE_PARTICLES = 28;
    private static final float SINGLE_SHOT_PITCH = 1.4f;
    private static final float SINGLE_SHOT_VOLUME = 0.6f;

    // Burst: several bubbles in a row, then a longer pause.
    /** Bubbles fired by one burst; public so that the client recoil animation kicks as many times. */
    public static final int BURST_SHOTS = 3;
    /** Ticks between the bubbles of a burst. */
    public static final int BURST_INTERVAL_TICKS = 2;
    private static final int BURST_PAUSE_TICKS = 14;
    private static final float BURST_DIVERGENCE = 3.5f;
    private static final int BURST_MUZZLE_PARTICLES = 12;

    // Big bubble: slow, costs more durability.
    private static final int BIG_DURABILITY_COST = 5;
    private static final int BIG_COOLDOWN_TICKS = 30;
    private static final float BIG_SPEED = 0.6f;
    private static final float BIG_DIVERGENCE = 0.5f;
    private static final int BIG_MUZZLE_PARTICLES = 45;
    private static final float BIG_SHOT_PITCH = 0.7f;
    private static final float BIG_SHOT_VOLUME = 0.9f;

    private static final float SHOT_PITCH_JITTER = 0.3f;
    private static final int SWITCH_COOLDOWN_TICKS = 6;
    private static final float SWITCH_VOLUME = 0.5f;
    private static final float SWITCH_PITCH = 1.4f;

    /** Standard deviation of the spawn offset of the muzzle bubbles, in blocks, see {@link #spawnMuzzleBurst}. */
    private static final double BURST_SPREAD = 0.1;
    /** Standard deviation of the velocity on every axis, so bubbles fly in all directions. */
    private static final double BURST_SPEED = 0.12;
    private static final double MUZZLE_DISTANCE = 0.9;
    private static final double MUZZLE_DROP = 0.15;

    public BubbleGunItem(Settings settings) {
        super(settings);
    }

    /** The fire mode stored in the gun. */
    public static FireMode getMode(ItemStack stack) {
        return FireMode.fromIndex(stack.getOrDefault(ModComponents.FIRE_MODE, FireMode.SINGLE.ordinal()));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (user.isSneaking()) {
            if (!world.isClient) {
                switchMode(world, user, stack);
            }
            user.getItemCooldownManager().set(this, SWITCH_COOLDOWN_TICKS);
            return TypedActionResult.consume(stack);
        }

        FireMode mode = getMode(stack);
        if (!world.isClient && user instanceof ServerPlayerEntity shooter) {
            fire(shooter, stack, hand, mode);
        }

        user.getItemCooldownManager().set(this, getCooldownTicks(mode));
        user.incrementStat(Stats.USED.getOrCreateStat(this));
        // Consume, not success: success swings the arm, which looks like a punch instead of a shot.
        return TypedActionResult.consume(stack);
    }

    /**
     * Every shot wears the gun out, which changes the stack; without this the game would lower and raise
     * the gun in the hand after each shot as if it had been swapped for another item.
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return !oldStack.isOf(this) || !newStack.isOf(this);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(Text.translatable(MODE_TOOLTIP_KEY, Text.translatable(getMode(stack).getTranslationKey()))
                .formatted(Formatting.AQUA));
        tooltip.add(Text.translatable(SWITCH_HINT_KEY).formatted(Formatting.GRAY));
    }

    private static int getCooldownTicks(FireMode mode) {
        return switch (mode) {
            case SINGLE -> SINGLE_COOLDOWN_TICKS;
            case BURST -> (BURST_SHOTS - 1) * BURST_INTERVAL_TICKS + BURST_PAUSE_TICKS;
            case BIG_BUBBLE -> BIG_COOLDOWN_TICKS;
        };
    }

    private static void switchMode(World world, PlayerEntity user, ItemStack stack) {
        FireMode next = getMode(stack).next();
        stack.set(ModComponents.FIRE_MODE, next.ordinal());
        user.sendMessage(Text.translatable(MODE_MESSAGE_KEY, Text.translatable(next.getTranslationKey())), true);
        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.PLAYERS, SWITCH_VOLUME, SWITCH_PITCH);
    }

    private static void fire(ServerPlayerEntity shooter, ItemStack stack, Hand hand, FireMode mode) {
        EquipmentSlot slot = LivingEntity.getSlotForHand(hand);
        switch (mode) {
            case SINGLE -> {
                launchBubble(shooter, SINGLE_DIVERGENCE, SINGLE_MUZZLE_PARTICLES);
                // Does nothing in creative mode; breaks the gun when durability runs out.
                stack.damage(1, shooter, slot);
            }
            case BURST -> fireBurst(shooter, stack, slot);
            case BIG_BUBBLE -> {
                launchBigBubble(shooter);
                stack.damage(BIG_DURABILITY_COST, shooter, slot);
            }
        }
    }

    /** The first bubble flies at once, the rest follow every {@link #BURST_INTERVAL_TICKS} ticks. */
    private static void fireBurst(ServerPlayerEntity shooter, ItemStack stack, EquipmentSlot slot) {
        int shots = getBurstSize(shooter, stack);

        launchBubble(shooter, BURST_DIVERGENCE, BURST_MUZZLE_PARTICLES);
        for (int shot = 1; shot < shots; shot++) {
            ShotScheduler.schedule(shooter, shot * BURST_INTERVAL_TICKS,
                    () -> launchBubble(shooter, BURST_DIVERGENCE, BURST_MUZZLE_PARTICLES));
        }

        // One durability point per bubble; the gun may break while the series is still flying.
        stack.damage(shots, shooter, slot);
    }

    /** A burst never has more bubbles than the gun has durability left (always at least one). */
    private static int getBurstSize(PlayerEntity shooter, ItemStack stack) {
        if (shooter.isCreative()) {
            return BURST_SHOTS;
        }
        int durabilityLeft = stack.getMaxDamage() - stack.getDamage();
        return Math.max(1, Math.min(BURST_SHOTS, durabilityLeft));
    }

    private static void launchBubble(ServerPlayerEntity shooter, float divergence, int muzzleParticles) {
        ServerWorld world = shooter.getServerWorld();
        BubbleProjectileEntity bubble = new BubbleProjectileEntity(world, shooter);
        bubble.setVelocity(shooter, shooter.getPitch(), shooter.getYaw(), 0.0f, SINGLE_SPEED, divergence);
        world.spawnEntity(bubble);

        spawnMuzzleBurst(world, shooter, muzzleParticles);
        playShotSound(world, shooter, SINGLE_SHOT_PITCH, SINGLE_SHOT_VOLUME);
    }

    private static void launchBigBubble(ServerPlayerEntity shooter) {
        ServerWorld world = shooter.getServerWorld();
        BigBubbleEntity bubble = new BigBubbleEntity(world, shooter);
        bubble.setVelocity(shooter, shooter.getPitch(), shooter.getYaw(), 0.0f, BIG_SPEED, BIG_DIVERGENCE);
        world.spawnEntity(bubble);

        spawnMuzzleBurst(world, shooter, BIG_MUZZLE_PARTICLES);
        playShotSound(world, shooter, BIG_SHOT_PITCH, BIG_SHOT_VOLUME);
    }

    private static void playShotSound(ServerWorld world, PlayerEntity shooter, float basePitch, float volume) {
        float pitch = basePitch + (world.getRandom().nextFloat() - 0.5f) * SHOT_PITCH_JITTER;
        world.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                SoundEvents.ENTITY_PUFFER_FISH_BLOW_OUT, SoundCategory.PLAYERS, volume, pitch);
    }

    /**
     * Sprays soap bubbles from the muzzle. With a positive particle count the client gives
     * every bubble a random velocity, which makes the burst scatter in all directions.
     */
    private static void spawnMuzzleBurst(ServerWorld world, PlayerEntity shooter, int count) {
        Vec3d muzzle = shooter.getEyePos()
                .add(shooter.getRotationVec(1.0f).multiply(MUZZLE_DISTANCE))
                .add(0.0, -MUZZLE_DROP, 0.0);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, muzzle.x, muzzle.y, muzzle.z,
                count, BURST_SPREAD, BURST_SPREAD, BURST_SPREAD, BURST_SPEED);
    }
}
