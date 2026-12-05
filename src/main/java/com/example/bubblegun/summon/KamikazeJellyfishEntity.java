package com.example.bubblegun.summon;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.entity.SoapSplash;
import com.example.bubblegun.entity.SplashProfile;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import com.example.bubblegun.visual.VisualPalette;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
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
    /** Closer than this to its target, the diving kamikaze warns everyone around: it hisses and flashes. */
    private static final double WARN_DISTANCE = 4.0;
    /**
     * Entity status sent to clients when the warning starts. It must not be 21, 35 or 63: the game's client handles
     * those itself before the entity sees them (63 plays the sniffer's digging and breaks on anything else).
     */
    private static final byte WARN_STATUS = 80;
    /** Ticks the warning flash lasts on clients (the dive is usually over sooner). */
    private static final int WARN_TICKS = 24;
    private static final float FUSE_SPARK_CHANCE = 0.6f;
    private static final int BLAST_SPARKS = 16;
    private static final int BLAST_SHOCKWAVE = 12;

    /** Ticks until the jellyfish is whole again; 0 while it is ready to dive. */
    private int reformTicks;
    /** Server: whether this dive's warning was given. */
    private boolean warned;
    /** Client: ticks left of the warning flash. */
    private int warnTicks;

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
            appear(world);
            world.playSound(null, getX(), getY(), getZ(), ModSounds.KAMIKAZE_REFORM,
                    SoundCategory.PLAYERS, 0.6f, 1.6f);
        }
        warn();
    }

    /** Diving close to its target, the kamikaze hisses and flashes once, so everyone sees the burst coming. */
    private void warn() {
        LivingEntity target = diveTarget();
        if (target == null || !isReady()) {
            warned = false;
            return;
        }
        if (!warned && squaredDistanceTo(target) < WARN_DISTANCE * WARN_DISTANCE
                && getWorld() instanceof ServerWorld world) {
            warned = true;
            world.sendEntityStatus(this, WARN_STATUS);
            world.playSound(null, getX(), getY(), getZ(), ModSounds.KAMIKAZE_FUSE, SoundCategory.PLAYERS,
                    0.7f, 1.0f);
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
        blast(world);
        world.playSound(null, getX(), getY(), getZ(), ModSounds.GRENADE_BURST, SoundCategory.PLAYERS, 1.0f, 1.3f);
        // Burst: hide, drift back to the owner and grow again there.
        setInvisible(true);
        warned = false;
        reformTicks = REFORM_TICKS;
        refreshPositionAndAngles(owner.getX(), owner.getY() + owner.getHeight(), owner.getZ(), getYaw(), getPitch());
        setVelocity(0.0, 0.0, 0.0);
    }

    /** The look of the burst: a flash and rings of light, a shockwave of foam, embers, bubbles and smoke. */
    private void blast(ServerWorld world) {
        Vec3d center = getPos().add(0.0, getHeight() * 0.5, 0.0);
        VisualFx.burst(world, center, BubbleParticles.GLOWING_BUBBLE.of(VisualPalette.FOAM_WHITE, 5.0f), 1, 0.0,
                0.0);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(VisualPalette.EMBER, 4.0f), 1, 0.0, 0.0);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(VisualPalette.FOAM_WHITE, 2.4f), 1, 0.0, 0.0);
        VisualFx.ring(world, center, 0.5, BubbleParticles.FOAM_PUFF, BLAST_SHOCKWAVE, 0.3);
        VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(VisualPalette.EMBER), BLAST_SPARKS, 0.3,
                0.35);
        VisualFx.burst(world, center, BubbleParticles.IRIDESCENT_BUBBLE, 8, 0.6, 0.08);
        VisualFx.burst(world, center, BubbleParticles.SMOKE_WISP.of(0x8A8A9A), 6, 0.5, 0.04);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient()) {
            return;
        }
        if (warnTicks > 0) {
            warnTicks--;
            if (!isInvisible() && random.nextFloat() < FUSE_SPARK_CHANCE) {
                // The fuse spits sparks while the warning lasts.
                getWorld().addParticle(BubbleParticles.MAGIC_SPARK.of(VisualPalette.EMBER, 0.7f), getX(),
                        getY() + getHeight() + 0.1, getZ(), (random.nextFloat() - 0.5f) * 0.1, 0.08,
                        (random.nextFloat() - 0.5f) * 0.1);
            }
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (status == WARN_STATUS) {
            warnTicks = WARN_TICKS;
        } else {
            super.handleStatus(status);
        }
    }

    /**
     * Client: the white flash of the warning for the renderer, 0 (none) or a strength that grows as the burst
     * nears, blinking faster and faster like a lit fuse.
     */
    public float warningFlash(float tickDelta) {
        if (warnTicks <= 0) {
            return 0.0f;
        }
        float progress = MathHelper.clamp(1.0f - (warnTicks - tickDelta) / WARN_TICKS, 0.0f, 1.0f);
        return (int) (progress * progress * 12.0f) % 2 == 0 ? 0.0f : MathHelper.clamp(progress, 0.5f, 1.0f);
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

    /** Embers fly off the kamikaze's fuse instead of bubbles. */
    @Override
    protected ParticleEffect ambientParticle() {
        return BubbleParticles.MAGIC_SPARK.of(VisualPalette.EMBER, 0.6f);
    }
}
