package com.example.bubblegun.summon;

import com.example.bubblegun.ModParticles;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import com.example.bubblegun.entity.SoapSplash;
import com.example.bubblegun.entity.SplashProfile;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;

/**
 * The kamikaze bubble jellyfish: dives into a target and bursts in a soapy explosion that hurts and soaps
 * everybody around it (never its owner). It then re-inflates next to its owner three seconds later, so it
 * keeps its minion slot and does not need to be summoned again.
 */
public class KamikazeJellyfishEntity extends BubbleJellyfishEntity {

    /** Damage of the burst before the summon damage multiplier. */
    public static final float BASE_DAMAGE = 7.0f;
    private static final int REFORM_TICKS = 60;
    private static final String NBT_REFORM = "ReformTicks";

    private static final double BURST_RADIUS = 3.0;
    private static final double BURST_KNOCKBACK = 0.5;
    private static final int BURST_DROPLETS = 40;
    private static final int BURST_BUBBLES = 25;
    private static final double BURST_PUDDLE_RADIUS = 1.2;
    private static final int BURST_BLOBS = 4;
    private static final int BURST_FOUNTAIN = 40;
    private static final int REFORM_PARTICLES = 12;

    /** Ticks until the jellyfish is whole again; 0 while it is ready to dive. */
    private int reformTicks;

    public KamikazeJellyfishEntity(EntityType<? extends KamikazeJellyfishEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected float baseDamage() {
        return BASE_DAMAGE;
    }

    @Override
    protected boolean isReady() {
        return reformTicks == 0;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (reformTicks > 0 && --reformTicks == 0 && getWorld() instanceof ServerWorld world) {
            setInvisible(false);
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(),
                    REFORM_PARTICLES, 0.3, 0.3, 0.3, 0.05);
            world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PUFFER_FISH_BLOW_UP,
                    SoundCategory.PLAYERS, 0.6f, 1.6f);
        }
    }

    @Override
    protected void strike(PlayerEntity owner, LivingEntity victim) {
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        SplashProfile burst = new SplashProfile(BURST_RADIUS, hitDamage(owner), 0, false, BURST_KNOCKBACK,
                BURST_DROPLETS, BURST_BUBBLES, BURST_PUDDLE_RADIUS, BURST_BLOBS);
        SoapSplash.splash(world, getPos(), burst, this, owner, null);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(),
                BURST_FOUNTAIN, 0.4, 0.4, 0.4, 0.3);
        world.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PUFFER_FISH_BLOW_OUT,
                SoundCategory.PLAYERS, 1.2f, 0.7f);
        // Burst: hide, drift back to the owner and grow again there.
        setInvisible(true);
        reformTicks = REFORM_TICKS;
        refreshPositionAndAngles(owner.getX(), owner.getY() + owner.getHeight(), owner.getZ(), getYaw(), getPitch());
        setVelocity(0.0, 0.0, 0.0);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt(NBT_REFORM, reformTicks);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        reformTicks = Math.max(0, nbt.getInt(NBT_REFORM));
        setInvisible(reformTicks > 0);
    }

    /** Fiery sparks fly off the kamikaze instead of bubbles. */
    @Override
    protected ParticleEffect ambientParticle() {
        return ParticleTypes.SMALL_FLAME;
    }
}
