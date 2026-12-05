package com.example.bubblegun.warrior.weapon;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import com.example.bubblegun.visual.VisualPalette;
import com.example.bubblegun.warrior.WarriorFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A mote of energy reaped by Eclipse Harvest: it rises from a cut foe, then curves back to the wielder, leaving a
 * violet and turquoise trail, and heals them by its share when it arrives. Seen only through its particles; never
 * saved.
 */
public class HarvestWispEntity extends Entity {

    private static final int MAX_AGE = 60;
    private static final double RISE = 0.25;
    private static final double ACCELERATION = 0.12;
    private static final double MAX_SPEED = 1.1;
    private static final double ARRIVE_DISTANCE = 0.8;
    private static final int VIOLET = 0x9A4BE0;
    private static final int TURQUOISE = 0x40E8D8;

    @Nullable
    private UUID owner;
    private float heal;

    public HarvestWispEntity(EntityType<? extends HarvestWispEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /** Sends a mote from {@code from} to {@code owner}, to heal them {@code heal} health on arrival. */
    public static void send(ServerWorld world, PlayerEntity owner, Vec3d from, float heal) {
        HarvestWispEntity wisp = new HarvestWispEntity(WarriorWeapons.HARVEST_WISP, world);
        wisp.owner = owner.getUuid();
        wisp.heal = heal;
        wisp.setPosition(from);
        wisp.setVelocity(world.random.nextGaussian() * 0.1, RISE, world.random.nextGaussian() * 0.1);
        world.spawnEntity(wisp);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        // Nothing to sync: clients see the particles.
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (owner == null || !(world.getEntity(owner) instanceof PlayerEntity player) || !player.isAlive()
                || age > MAX_AGE) {
            discard();
            return;
        }
        Vec3d target = player.getPos().add(0.0, player.getHeight() * 0.6, 0.0);
        Vec3d toTarget = target.subtract(getPos());
        double distance = toTarget.length();
        if (distance < ARRIVE_DISTANCE) {
            arrive(world, player);
            return;
        }
        Vec3d velocity = getVelocity().multiply(0.9).add(toTarget.multiply(ACCELERATION / distance));
        if (velocity.length() > MAX_SPEED) {
            velocity = velocity.normalize().multiply(MAX_SPEED);
        }
        Vec3d next = getPos().add(velocity);
        ParticleEffect trail = WarriorFx.dust(age % 2 == 0 ? VIOLET : TURQUOISE, 0.9f);
        WarriorFx.line(world, getPos(), next, trail, 2);
        setVelocity(velocity);
        setPosition(next);
    }

    /** Reaches the wielder: heals them, with a soft chime and a flicker. */
    private void arrive(ServerWorld world, PlayerEntity player) {
        player.heal(heal);
        world.spawnParticles(ParticleTypes.HEART, player.getX(), player.getBodyY(0.8), player.getZ(), 1, 0.2, 0.1,
                0.2, 0.0);
        WarriorFx.burst(world, getPos(), WarriorFx.dust(TURQUOISE, 1.0f), 4, 0.15, 0.02);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.FX_HEAL,
                SoundCategory.PLAYERS, 0.6f, 1.0f);
        VisualFx.spiral(world, player.getPos(), 0.6, player.getHeight(),
                BubbleParticles.GLOWING_BUBBLE.of(VisualPalette.PASTEL_MINT, 0.7f), 8);
        discard();
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A mote is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A mote is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
