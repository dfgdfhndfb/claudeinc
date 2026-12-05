package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.BreezeEntity;
import net.minecraft.entity.mob.ShulkerEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Hits landed with one of the mod's weapons: the server works out what was struck (steel, bone, crystal, bubble,
 * foam, energy or flesh), where and how hard, and sends that to the players around ({@link ImpactPayload}); each
 * client draws the impact itself (see {@code ImpactRenderer}). Purely visual.
 */
public final class ImpactFx {

    /** What a struck creature is made of, as far as its sparks go. */
    public enum Material {
        ARMORED, BONE, CRYSTAL, BUBBLE, FOAM, ENERGY, FLESH
    }

    private static final int ARMORED_THRESHOLD = 8;
    /** Damage of a blow shown at full strength; lighter blows show less, heavier ones more. */
    private static final float FULL_STRENGTH_DAMAGE = 10.0f;
    private static final float MIN_STRENGTH = 0.3f;
    private static final float MAX_STRENGTH = 1.5f;
    /** Players this close to an impact are sent it. */
    private static final double VIEW_DISTANCE = 64.0;

    private ImpactFx() {
    }

    /**
     * Called after a living entity took {@code amount} damage. If a player struck it holding one of the mod's
     * weapons (directly or with its projectile), every player near enough is told to show the impact.
     */
    public static void onDamaged(LivingEntity target, DamageSource source, float amount) {
        if (!(target.getWorld() instanceof ServerWorld world) || !(source.getAttacker() instanceof PlayerEntity player)
                || player == target) {
            return;
        }
        WeaponVisuals.Look look = WeaponVisuals.of(player.getMainHandStack());
        if (look == null) {
            return;
        }
        Vec3d center = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
        Vec3d from = source.getPosition() != null ? source.getPosition() : player.getEyePos();
        Vec3d toward = from.subtract(center).multiply(1.0, 0.0, 1.0);
        Vec3d facing = toward.lengthSquared() < 1.0e-6 ? Vec3d.ZERO : toward.normalize();
        // The side of the target that was struck, and the way the blow went (into the target, a little down).
        Vec3d at = center.add(facing.multiply(target.getWidth() * 0.5));
        Vec3d direction = facing.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, -1.0, 0.0)
                : facing.multiply(-1.0).add(0.0, -0.15, 0.0).normalize();
        float strength = MathHelper.clamp(amount / FULL_STRENGTH_DAMAGE, MIN_STRENGTH, MAX_STRENGTH);
        ImpactPayload payload = new ImpactPayload(at, direction, (float) (at.y - target.getY()),
                Math.max(0.3f, target.getWidth()), materialOf(target), look.family(), look.accent(),
                look.secondary(), strength, look.legendary(), player.getId());
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, VIEW_DISTANCE)) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }

    /** What a creature is made of: the mod's own by their names, vanilla ones by their kind and armour. */
    public static Material materialOf(LivingEntity target) {
        Identifier id = Registries.ENTITY_TYPE.getId(target.getType());
        if (BubbleGunMod.MOD_ID.equals(id.getNamespace())) {
            String name = id.getPath();
            if (name.contains("foam") || name.contains("soap") || name.contains("slug") || name.contains("slime")) {
                return Material.FOAM;
            }
            if (name.contains("crystal") || name.contains("pearl") || name.contains("amber")) {
                return Material.CRYSTAL;
            }
            if (name.contains("astral") || name.contains("storm") || name.contains("spirit")) {
                return Material.ENERGY;
            }
            return Material.BUBBLE;
        }
        if (target instanceof SlimeEntity) {
            return Material.FOAM;
        }
        if (target instanceof BlazeEntity || target instanceof BreezeEntity || target instanceof VexEntity
                || target instanceof AllayEntity || target instanceof WitherEntity) {
            return Material.ENERGY;
        }
        if (target instanceof IronGolemEntity || target instanceof ShulkerEntity
                || target.getArmor() >= ARMORED_THRESHOLD) {
            return Material.ARMORED;
        }
        if (target instanceof AbstractSkeletonEntity) {
            return Material.BONE;
        }
        return Material.FLESH;
    }
}
