package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.List;

/**
 * A single weapon with two forms. Sneak-use folds the blade into a ranged emitter (and back).
 * Its form is stored on the stack; both mastery tracks use the same stable item id.
 */
public final class TideboundArcItem extends Item {
    public static final String ID = "tidebound_arc";
    private static final String FORM_KEY = "TideboundArcRanged";
    private static final float MELEE_BASE = 9.0f;
    private static final float SHOT_BASE = 7.0f;
    private static final double SHOT_RANGE = 28.0;

    public TideboundArcItem() {
        super(new Settings().maxDamage(2400).fireproof()
                .attributeModifiers(net.minecraft.component.type.AttributeModifiersComponent.builder()
                        .add(EntityAttributes.GENERIC_ATTACK_DAMAGE,
                                new EntityAttributeModifier(BASE_ATTACK_DAMAGE_MODIFIER_ID, MELEE_BASE - 1.0f,
                                        EntityAttributeModifier.Operation.ADD_VALUE),
                                net.minecraft.component.type.AttributeModifierSlot.MAINHAND)
                        .add(EntityAttributes.GENERIC_ATTACK_SPEED,
                                new EntityAttributeModifier(BASE_ATTACK_SPEED_MODIFIER_ID, -2.4,
                                        EntityAttributeModifier.Operation.ADD_VALUE),
                                net.minecraft.component.type.AttributeModifierSlot.MAINHAND)
                        .build()));
    }

    public static boolean ranged(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
                .getNbt().getBoolean(FORM_KEY);
    }

    private static void setRanged(ItemStack stack, boolean ranged) {
        var nbt = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        nbt.putBoolean(FORM_KEY, ranged);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking()) {
            if (!world.isClient) {
                boolean next = !ranged(stack);
                setRanged(stack, next);
                world.playSound(null, user.getBlockPos(), next ? SoundEvents.BLOCK_BEACON_POWER_SELECT
                        : SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.9f, next ? 1.35f : 0.8f);
                if (world instanceof ServerWorld server) {
                    Vec3d center = user.getEyePos().add(user.getRotationVec(1.0f).multiply(0.7));
                    server.spawnParticles(ParticleTypes.END_ROD, center.x, center.y, center.z,
                            14, 0.22, 0.22, 0.22, 0.035);
                    server.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y, center.z,
                            9, 0.18, 0.18, 0.18, 0.015);
                }
                user.sendMessage(Text.literal(next ? "TIDEBOUND ARC  //  RANGED FORM"
                        : "TIDEBOUND ARC  //  BLADE FORM").formatted(Formatting.AQUA), true);
            }
            return TypedActionResult.success(stack, world.isClient);
        }
        if (ranged(stack)) {
            if (!world.isClient && user instanceof ServerPlayerEntity player) {
                fire(player, stack);
            }
            return TypedActionResult.success(stack, world.isClient);
        }
        return TypedActionResult.pass(stack);
    }

    private static void fire(ServerPlayerEntity player, ItemStack stack) {
        ServerWorld world = player.getServerWorld();
        Vec3d start = player.getEyePos();
        Vec3d direction = player.getRotationVec(1.0f);
        Vec3d end = start.add(direction.multiply(SHOT_RANGE));
        Box search = player.getBoundingBox().stretch(direction.multiply(SHOT_RANGE)).expand(1.2);
        LivingEntity target = world.getOtherEntities(player, search,
                        entity -> entity instanceof LivingEntity living && living.isAlive())
                .stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(entity -> entity.getBoundingBox().expand(0.25).raycast(start, end).isPresent())
                .min(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(start))).orElse(null);
        Vec3d hit = target == null ? end : target.getBoundingBox().expand(0.25).raycast(start, end).orElse(end);
        double dx = hit.x - start.x, dy = hit.y - start.y, dz = hit.z - start.z;
        int steps = Math.max(8, (int) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 3));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            world.spawnParticles(ParticleTypes.END_ROD, start.x + dx * t, start.y + dy * t,
                    start.z + dz * t, 1, 0.015, 0.015, 0.015, 0.0);
            if (i % 3 == 0) {
                world.spawnParticles(ParticleTypes.BUBBLE, start.x + dx * t, start.y + dy * t,
                        start.z + dz * t, 1, 0.025, 0.025, 0.025, 0.005);
            }
        }
        world.spawnParticles(ParticleTypes.FLASH, hit.x, hit.y, hit.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, hit.x, hit.y, hit.z, 16, 0.25, 0.25, 0.25, 0.04);
        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_GUARDIAN_ATTACK,
                SoundCategory.PLAYERS, 0.8f, 1.25f);
        if (target != null) {
            int level = DualFormMastery.effectiveLevel(player, ID, DualFormMastery.Form.RANGED);
            float damage = SHOT_BASE + Math.max(0, level) * 0.45f;
            target.damage(world.getDamageSources().playerAttack(player), damage);
            target.takeKnockback(0.45, -direction.x, -direction.z);
            DualFormMastery.award(player, ID, DualFormMastery.Form.RANGED, 12);
            stack.damage(1, player);
        }
        player.getItemCooldownManager().set(stack, 9);
    }

    /** Registers melee mastery tracking for this exact item; the ranged form tracks its own hits above. */
    public static void initialize() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!stack.isOf(com.example.bubblegun.warrior.weapon.WarriorWeapons.TIDEBOUND_ARC)
                    || ranged(stack) || world.isClient || !(player instanceof ServerPlayerEntity serverPlayer)
                    || !(entity instanceof LivingEntity)) {
                return ActionResult.PASS;
            }
            DualFormMastery.award(serverPlayer, ID, DualFormMastery.Form.MELEE, 8);
            return ActionResult.PASS;
        });
        BubbleGunMod.LOGGER.debug("Registered Tidebound Arc dual-form weapon");
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        boolean ranged = ranged(stack);
        DualFormMastery.Progress progress = context instanceof TooltipContext ? null : null;
        tooltip.add(Text.literal(ranged ? "RANGED FORM" : "BLADE FORM").formatted(Formatting.AQUA));
        tooltip.add(Text.literal("Sneak + right click: transform").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Melee and ranged mastery are shared by this weapon").formatted(Formatting.DARK_GRAY));
    }
}
