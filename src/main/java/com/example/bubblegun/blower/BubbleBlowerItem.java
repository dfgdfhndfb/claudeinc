package com.example.bubblegun.blower;

import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModSounds;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * The bubble blower: hold right click to blow a soap bubble on its ring, which grows the longer you blow
 * ({@link BlowerMath}); let go and the bubble tears off and floats away as a {@link BlownBubbleEntity}.
 *
 * <p>The whole state of the bubble on the ring is the vanilla "using an item" state, which the game already
 * syncs to every client, so everyone sees it grow without extra packets. Only the server spawns the released
 * bubble. Every bubble uses soap (durability), more for longer blowing; slime balls refill it.
 */
public class BubbleBlowerItem extends Item {

    /** Ticks between two airflow sounds while blowing. */
    private static final int INFLATE_SOUND_INTERVAL = 12;
    /** Ticks between two hums of the taut film of a big bubble. */
    private static final int STRETCH_SOUND_INTERVAL = 30;
    /** From this growth on the bubble counts as big and hums. */
    private static final double STRETCH_FROM_GROWTH = 0.5;
    /** Ticks before the next bubble can be started. */
    private static final int COOLDOWN_TICKS = 4;
    /** Launch speed (blocks per tick) of a tiny bubble and of a giant one: blown off the ring with a puff. */
    private static final double LAUNCH_SPEED = 0.6;
    private static final double GIANT_LAUNCH_SPEED = 0.25;
    /** Share of the player's own movement the bubble takes along. */
    private static final double CARRY_PLAYER_VELOCITY = 0.6;

    public BubbleBlowerItem(Settings settings) {
        super(settings);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        // The blower's own poses bring it to the mouth (BlowerPoses, BlowerHandAnimation).
        return UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return BlowerConfig.get().maxHoldTicks();
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        user.setCurrentHand(hand);
        if (!world.isClient()) {
            playAt(world, user, ModSounds.BLOWER_START, 0.6f, 1.0f + world.random.nextFloat() * 0.2f);
        }
        return TypedActionResult.consume(stack);
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (world.isClient() || !(user instanceof PlayerEntity player)) {
            return;
        }
        int held = getMaxUseTime(stack, user) - remainingUseTicks;
        double growth = BlowerMath.growth(held, BlowerMath.sizeMultiplier(player));
        if (held > 0 && held % INFLATE_SOUND_INTERVAL == 0 && growth < 1.0) {
            // The airflow gets lower as the bubble grows.
            playAt(world, player, ModSounds.BLOWER_INFLATE, 0.35f + 0.25f * (float) growth,
                    1.4f - 0.6f * (float) growth);
        }
        if (growth >= STRETCH_FROM_GROWTH && held % STRETCH_SOUND_INTERVAL == 0) {
            playAt(world, player, ModSounds.BLOWER_STRETCH, 0.2f + 0.4f * (float) growth,
                    1.3f - 0.5f * (float) growth);
        }
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        release(stack, world, user, getMaxUseTime(stack, user) - remainingUseTicks);
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        // Held as long as allowed: the bubble lets go by itself.
        release(stack, world, user, getMaxUseTime(stack, user));
        return stack;
    }

    /** Lets the bubble go: spawns it, uses the soap and plays the tear-off. */
    private void release(ItemStack stack, World world, LivingEntity user, int heldTicks) {
        if (world.isClient() || !(user instanceof PlayerEntity player)) {
            return;
        }
        BlowerConfig config = BlowerConfig.get();
        if (heldTicks < config.minHoldTicks()) {
            return;
        }
        double sizeMultiplier = BlowerMath.sizeMultiplier(player);
        double radius = BlowerMath.radius(heldTicks, sizeMultiplier);
        double share = Math.min(1.0, radius / config.maxRadius());
        double lifetimeSeconds = (config.baseLifetimeSeconds() + config.extraLifetimeSecondsAtMax() * share)
                * player.getAttributeValue(ModAttributes.BUBBLE_LIFETIME);
        Vec3d center = BlowerMath.bubbleCenter(player, radius, 1.0f);
        Vec3d velocity = player.getRotationVec(1.0f).multiply(MathHelper.lerp(share, LAUNCH_SPEED, GIANT_LAUNCH_SPEED))
                .add(player.getVelocity().multiply(CARRY_PLAYER_VELOCITY));
        BlownBubbleEntity bubble = new BlownBubbleEntity(world, player, (float) radius,
                (int) Math.round(lifetimeSeconds * 20.0),
                (float) player.getAttributeValue(ModAttributes.BUBBLE_SHIMMER));
        bubble.setPosition(center.x, center.y - radius, center.z);
        bubble.setVelocity(velocity);
        world.spawnEntity(bubble);
        playAt(world, player, ModSounds.BLOWER_DETACH, 0.5f + 0.4f * (float) share, 1.5f - 0.7f * (float) share);

        if (!player.getAbilities().creativeMode) {
            int cost = config.soapPerBubble() + (int) (heldTicks / 20.0 / config.secondsPerExtraSoap());
            double saving = player.getAttributeValue(ModAttributes.SOAP_SAVING);
            int soap = 0;
            for (int i = 0; i < cost; i++) {
                if (player.getRandom().nextDouble() >= saving) {
                    soap++;
                }
            }
            if (soap > 0) {
                EquipmentSlot slot = LivingEntity.getSlotForHand(player.getActiveHand());
                stack.damage(soap, player, slot);
            }
        }
        player.getItemCooldownManager().set(this, COOLDOWN_TICKS);
    }

    private static void playAt(World world, PlayerEntity player, SoundEvent sound, float volume, float pitch) {
        world.playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundCategory.PLAYERS,
                volume, pitch);
    }

    @Override
    public boolean canRepair(ItemStack stack, ItemStack ingredient) {
        return ingredient.isOf(Items.SLIME_BALL);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.bubblegun.blower_hold").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.bubblegun.blower_release").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.bubblegun.blower_soap").formatted(Formatting.DARK_GRAY));
    }
}
