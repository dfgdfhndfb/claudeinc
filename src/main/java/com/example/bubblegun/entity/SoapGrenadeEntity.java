package com.example.bubblegun.entity;

import com.example.bubblegun.ModEntities;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * A thrown soap grenade. It flies in an arc, tumbles, bounces off blocks and creatures,
 * and explodes into a wide soapy splash, a burst of bubbles and a geyser of hundreds more when the fuse runs out;
 * a {@link SoapZoneEntity} then keeps hurting everybody in the area for a few seconds.
 * The explosion never destroys blocks.
 */
public class SoapGrenadeEntity extends ThrownItemEntity {

    private static final String NBT_FUSE_TICKS = "FuseTicks";

    private static final int FUSE_TICKS = 40;
    /** A flying grenade sheds foam and bubbles (client side) when faster than this, at this chance per tick. */
    private static final double TRAIL_SPEED_SQUARED = 0.01;
    private static final float TRAIL_CHANCE = 0.5f;
    private static final int FOUNTAIN_BUBBLES = 90;

    /** Share of the speed kept (and reversed) along the axis of the surface that was hit. */
    private static final double RESTITUTION = 0.45;
    /** Share of the speed kept along the surface, so the grenade slows down on every bounce. */
    private static final double FRICTION = 0.8;
    /** A landing slower than this does not bounce any more: the grenade rests on the floor. */
    private static final double MIN_BOUNCE_SPEED = 0.08;
    private static final double ENTITY_BOUNCE_HORIZONTAL = -0.3;
    private static final double ENTITY_BOUNCE_VERTICAL = 0.5;
    private static final int ENTITY_BOUNCE_COOLDOWN_TICKS = 5;
    private static final double MIN_BOUNCE_SOUND_SPEED = 0.15;

    /** Initial tumbling speed in degrees per tick; only used for rendering. */
    private static final float INITIAL_SPIN_SPEED = 30.0f;
    private static final float SPIN_DECAY = 0.985f;
    private static final float SPIN_KEPT_ON_BOUNCE = 0.7f;

    private int fuseTicks;
    private int entityBounceCooldown;

    private float spin;
    private float previousSpin;
    private float spinSpeed = INITIAL_SPIN_SPEED;

    /** Constructor used by the entity type factory (and when the entity is loaded or synced). */
    public SoapGrenadeEntity(EntityType<? extends SoapGrenadeEntity> type, World world) {
        super(type, world);
    }

    /** Constructor used when a living entity throws a grenade. */
    public SoapGrenadeEntity(World world, LivingEntity owner) {
        super(ModEntities.SOAP_GRENADE, owner, world);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.SOAP_GRENADE;
    }

    /** Tumbling angle in degrees, smoothly interpolated between ticks for the renderer. */
    public float getSpin(float tickDelta) {
        return MathHelper.lerp(tickDelta, previousSpin, spin);
    }

    @Override
    public void tick() {
        previousSpin = spin;
        super.tick();

        if (entityBounceCooldown > 0) {
            entityBounceCooldown--;
        }
        spinSpeed *= SPIN_DECAY;
        spin += spinSpeed;

        if (!getWorld().isClient && !isRemoved()) {
            tickFuse();
        } else if (getWorld().isClient && VisualConfig.get().trails()
                && getVelocity().lengthSquared() > TRAIL_SPEED_SQUARED && random.nextFloat() < TRAIL_CHANCE) {
            getWorld().addParticle(random.nextBoolean() ? BubbleParticles.FOAM_FLAKE : BubbleParticles.TINY_BUBBLE,
                    prevX, prevY + 0.1, prevZ, 0.0, 0.0, 0.0);
        }
    }

    /** Right after bouncing off a creature the grenade ignores creatures, so it cannot hit the same one again. */
    @Override
    protected boolean canHit(Entity entity) {
        return entityBounceCooldown <= 0 && super.canHit(entity);
    }

    @Override
    protected void onBlockHit(BlockHitResult hitResult) {
        super.onBlockHit(hitResult);

        Direction side = hitResult.getSide();
        Direction.Axis axis = side.getAxis();
        Vec3d velocity = getVelocity();

        double x = axis == Direction.Axis.X ? -velocity.x * RESTITUTION : velocity.x * FRICTION;
        double y = axis == Direction.Axis.Y ? -velocity.y * RESTITUTION : velocity.y * FRICTION;
        double z = axis == Direction.Axis.Z ? -velocity.z * RESTITUTION : velocity.z * FRICTION;
        if (side == Direction.UP && Math.abs(velocity.y) < MIN_BOUNCE_SPEED) {
            y = 0.0;
        }
        setVelocity(x, y, z);
        spinSpeed *= SPIN_KEPT_ON_BOUNCE;

        if (!getWorld().isClient && velocity.length() > MIN_BOUNCE_SOUND_SPEED) {
            playSound(SoundEvents.BLOCK_SLIME_BLOCK_HIT, 0.5f, 1.3f);
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hitResult) {
        super.onEntityHit(hitResult);

        Vec3d velocity = getVelocity();
        setVelocity(velocity.x * ENTITY_BOUNCE_HORIZONTAL, velocity.y * ENTITY_BOUNCE_VERTICAL,
                velocity.z * ENTITY_BOUNCE_HORIZONTAL);
        entityBounceCooldown = ENTITY_BOUNCE_COOLDOWN_TICKS;
        spinSpeed *= SPIN_KEPT_ON_BOUNCE;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt(NBT_FUSE_TICKS, fuseTicks);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        fuseTicks = nbt.getInt(NBT_FUSE_TICKS);
    }

    private void tickFuse() {
        fuseTicks++;
        if (fuseTicks >= FUSE_TICKS) {
            explode();
        } else if (getWorld() instanceof ServerWorld serverWorld) {
            // A fizzing trail of tiny bubbles shows that the fuse is burning.
            serverWorld.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), 1, 0.05, 0.05, 0.05, 0.02);
        }
    }

    private void explode() {
        if (getWorld() instanceof ServerWorld serverWorld) {
            Vec3d center = new Vec3d(getX(), getBodyY(0.5), getZ());
            SoapSplash.splash(serverWorld, center, SplashProfile.GRENADE, this, getOwner(), null);
            SoapSplash.fountain(serverWorld, center, FOUNTAIN_BUBBLES);
            // The zone keeps hurting and soaping everybody around for a few more seconds.
            serverWorld.spawnEntity(new SoapZoneEntity(serverWorld, center.x, getY(), center.z, getOwner()));
            // The zone is filled with soap fog on the client for as long as it lasts.
            serverWorld.spawnParticles(ModParticles.SOAP_FOG_EMITTER, center.x, getY(), center.z, 1, 0.0, 0.0, 0.0, 0.0);
            // A single emitter: the client turns it into a two second geyser of hundreds of bubbles.
            serverWorld.spawnParticles(ModParticles.SOAP_GEYSER, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0);
            serverWorld.playSound(null, center.x, center.y, center.z,
                    SoundEvents.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, SoundCategory.PLAYERS, 1.5f, 0.8f);
            serverWorld.playSound(null, center.x, center.y, center.z,
                    SoundEvents.ENTITY_PUFFER_FISH_BLOW_UP, SoundCategory.PLAYERS, 1.2f, 0.5f);
        }
        discard();
    }
}
