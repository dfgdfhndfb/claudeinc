package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.summoner.SummonerMaterials;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/**
 * The Pearl Turtle: a calm shore turtle with a mother-of-pearl shell and a big pearl on top. It ambles along
 * beaches; when hurt it pulls into its shell for a few seconds, standing still and taking far less damage. Every
 * now and then it sheds a pearl fragment, so it need not be killed for one; killed, it drops a few.
 */
public class PearlTurtleEntity extends WildCreatureEntity {

    private static final TrackedData<Boolean> HIDING =
            DataTracker.registerData(PearlTurtleEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final int HIDE_TICKS = 60;
    /** Share of the damage that gets through the shell while hiding. */
    private static final float SHELL_GUARD = 0.25f;
    private static final int SHED_MIN_TICKS = 6000;
    private static final int SHED_EXTRA_TICKS = 6000;
    /** Client: how fast the hiding animation runs, per tick. */
    private static final float HIDE_SPEED = 0.2f;
    private static final String NBT_SHED = "ShedTicks";

    private int hideLeft;
    private int shedTicks;
    /** Client: hiding amount, 0 out to 1 in the shell, this tick and last. */
    private float hide;
    private float lastHide;

    public PearlTurtleEntity(EntityType<? extends PearlTurtleEntity> type, World world) {
        super(type, world);
        this.shedTicks = SHED_MIN_TICKS + random.nextInt(SHED_EXTRA_TICKS);
    }

    /** The turtle's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 30.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.15)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(HIDING, false);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(5, new WanderAroundFarGoal(this, 1.0));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 6.0f));
        goalSelector.add(7, new LookAroundGoal(this));
    }

    /** Whether it is pulled into its shell. */
    public boolean isHiding() {
        return dataTracker.get(HIDING);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (hideLeft > 0 && --hideLeft == 0) {
            dataTracker.set(HIDING, false);
        }
        if (isHiding()) {
            getNavigation().stop();
        }
        if (--shedTicks <= 0 && getWorld() instanceof ServerWorld world) {
            shedTicks = SHED_MIN_TICKS + random.nextInt(SHED_EXTRA_TICKS);
            dropItem(SummonerMaterials.PEARL_FRAGMENT);
            world.playSound(null, getX(), getY(), getZ(), SummonerSounds.PEARL_TURTLE_HIDE,
                    getSoundCategory(), 0.6f, 1.6f);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean wasHiding = isHiding();
        boolean hurt = super.damage(source, wasHiding ? amount * SHELL_GUARD : amount);
        if (hurt && !getWorld().isClient() && isAlive()) {
            if (!wasHiding) {
                playSound(SummonerSounds.PEARL_TURTLE_HIDE, 1.0f, 1.0f);
            }
            dataTracker.set(HIDING, true);
            hideLeft = HIDE_TICKS;
        }
        return hurt;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            lastHide = hide;
            hide = isHiding() ? Math.min(1.0f, hide + HIDE_SPEED) : Math.max(0.0f, hide - HIDE_SPEED);
        }
    }

    /** The hiding amount, 0 out of the shell to 1 fully inside (used by the model in place of a special). */
    @Override
    public float specialProgress(float tickDelta) {
        return lastHide + (hide - lastHide) * tickDelta;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt(NBT_SHED, shedTicks);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains(NBT_SHED)) {
            shedTicks = Math.max(1, nbt.getInt(NBT_SHED));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isHiding() ? null : SummonerSounds.PEARL_TURTLE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.PEARL_TURTLE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.PEARL_TURTLE_DEATH;
    }
}
