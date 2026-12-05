package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * Sparks of a hit landed with one of the mod's weapons: what flies off depends on what was struck (steel sparks
 * off armour, chips off bone, shards off crystal, bubbles and foam off soap creatures, energy off spirits, soapy
 * droplets off flesh), with a touch of the weapon's own family and colour on top (a streak for blades, a ring of
 * force for blunt weapons, motes for magic). Purely visual.
 */
public final class ImpactFx {

    /** What a struck creature is made of, as far as its sparks go. */
    public enum Material {
        ARMORED, BONE, CRYSTAL, BUBBLE, FOAM, ENERGY, FLESH
    }

    private static final int ARMORED_THRESHOLD = 8;
    private static final int BONE_COLOR = 0xE8E2D0;
    private static final int CRYSTAL_COLOR = 0xB8E8FF;
    private static final int ENERGY_COLOR = 0xCFE8FF;
    private static final double SLASH_LENGTH = 0.8;

    private ImpactFx() {
    }

    /**
     * Called after a living entity took damage. Shows the impact if a player struck it holding one of the mod's
     * weapons (directly or with its projectile).
     */
    public static void onDamaged(LivingEntity target, DamageSource source) {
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
        // The side of the target that was struck.
        Vec3d at = center.add(facing.multiply(target.getWidth() * 0.5));
        material(world, at, materialOf(target));
        family(world, at, facing, look);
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

    /** What flies off the struck material. */
    private static void material(ServerWorld world, Vec3d at, Material material) {
        switch (material) {
            case ARMORED -> {
                VisualFx.burst(world, at, BubbleParticles.METAL_SPARK, 7, 0.08, 0.28);
                VisualFx.burst(world, at, BubbleParticles.MAGIC_SPARK.of(VisualPalette.EMBER, 0.7f), 2, 0.1, 0.05);
            }
            case BONE -> VisualFx.burst(world, at, BubbleParticles.CRYSTAL_SHARD.of(BONE_COLOR, 0.8f), 4, 0.12,
                    0.15);
            case CRYSTAL -> {
                VisualFx.burst(world, at, BubbleParticles.CRYSTAL_SHARD.of(CRYSTAL_COLOR), 6, 0.12, 0.18);
                VisualFx.burst(world, at, BubbleParticles.MAGIC_SPARK.of(VisualPalette.FOAM_WHITE), 3, 0.15, 0.05);
            }
            case BUBBLE -> {
                VisualFx.burst(world, at, BubbleParticles.TINY_BUBBLE, 6, 0.15, 0.08);
                VisualFx.burst(world, at, BubbleParticles.BUBBLE_POP, 1, 0.05, 0.0);
            }
            case FOAM -> {
                VisualFx.burst(world, at, BubbleParticles.FOAM_FLAKE, 6, 0.15, 0.12);
                VisualFx.burst(world, at, BubbleParticles.SOAP_DROPLET, 4, 0.1, 0.2);
            }
            case ENERGY -> {
                VisualFx.burst(world, at, BubbleParticles.ENERGY_SHARD.of(ENERGY_COLOR), 5, 0.12, 0.12);
                VisualFx.burst(world, at, BubbleParticles.MAGIC_SPARK.of(VisualPalette.FOAM_WHITE), 3, 0.15, 0.05);
            }
            case FLESH -> VisualFx.burst(world, at, BubbleParticles.SOAP_DROPLET, 4, 0.1, 0.18);
        }
    }

    /** The weapon's own touch on the impact. */
    private static void family(ServerWorld world, Vec3d at, Vec3d facing, WeaponVisuals.Look look) {
        switch (look.family()) {
            case BLADE -> {
                // A thin streak across the target, square to the blow.
                Vec3d across = facing.lengthSquared() < 1.0e-6 ? new Vec3d(1.0, 0.0, 0.0)
                        : new Vec3d(-facing.z, 0.0, facing.x);
                Vec3d tilt = across.multiply(SLASH_LENGTH * 0.5).add(0.0, SLASH_LENGTH * 0.25, 0.0);
                VisualFx.line(world, at.subtract(tilt), at.add(tilt), BubbleParticles.MAGIC_SPARK.of(
                        look.legendary() ? VisualPalette.rainbow(world.getTime() * 0.05f) : look.accent(), 0.7f), 5);
            }
            case BLUNT -> {
                VisualFx.burst(world, at, BubbleParticles.LIGHT_RING.of(look.accent(), 0.8f), 1, 0.0, 0.0);
                VisualFx.burst(world, at, BubbleParticles.FOAM_PUFF, 2, 0.15, 0.02);
            }
            case MAGIC -> VisualFx.burst(world, at, BubbleParticles.ENERGY_MOTE.of(look.accent()), 4, 0.15, 0.04);
            case BUBBLE -> VisualFx.burst(world, at, BubbleParticles.GLOWING_BUBBLE.of(look.accent()), 3, 0.15,
                    0.04);
            case FOAM -> VisualFx.burst(world, at, BubbleParticles.FOAM_PUFF, 2, 0.12, 0.02);
        }
    }
}
