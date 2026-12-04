package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summoner.SummonerSounds;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * The Bubble Mimic: a deep-cave ambusher. It sits perfectly still looking like a big shimmering soap bubble with
 * a bubble crystal inside, hidden among the harmless bubbles drifting around it, until a player comes close or
 * hits it; then it splits open into a toothy maw, glares with stalked eyes and attacks: bursts of little bubbles
 * from a distance, bites up close. Tough and dangerous, a mini-boss of the caves. Drops abyssal gel,
 * bubble crystals and, rarely, a celestial droplet.
 */
public class BubbleMimicEntity extends WildCreatureEntity implements Monster {

    private static final TrackedData<Boolean> REVEALED =
            DataTracker.registerData(BubbleMimicEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** A player this close wakes it. */
    private static final double WAKE_DISTANCE = 4.0;
    private static final int EXPERIENCE = 20;
    /** Client: how fast it opens up, per tick. */
    private static final float REVEAL_SPEED = 0.12f;
    private static final String NBT_REVEALED = "Revealed";
    private static final int DECOY_INTERVAL_TICKS = 8;
    private static final double VOLLEY_RANGE = 10.0;
    private static final int VOLLEY_INTERVAL_TICKS = 60;
    private static final int VOLLEY_SHOTS = 3;
    private static final int VOLLEY_SHOT_GAP_TICKS = 4;
    private static final float VOLLEY_DAMAGE = 3.0f;

    /** Age at which the next volley starts, and shots left in the current one (not saved). */
    private int nextVolleyAge;
    private int volleyShotsLeft;

    /** Client: reveal amount, 0 disguised to 1 open, this tick and last. */
    private float reveal;
    private float lastReveal;

    public BubbleMimicEntity(EntityType<? extends BubbleMimicEntity> type, World world) {
        super(type, world);
        this.experiencePoints = EXPERIENCE;
    }

    /** The mimic's attributes. */
    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 60.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 9.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(REVEALED, false);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(2, new RevealedMeleeGoal());
        targetSelector.add(1, new RevengeGoal(this));
        targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, 10, true, false,
                player -> isRevealed()));
    }

    /** Whether it has dropped its disguise. */
    public boolean isRevealed() {
        return dataTracker.get(REVEALED);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        if (isRevealed()) {
            volley();
            return;
        }
        getNavigation().stop();
        if (age % DECOY_INTERVAL_TICKS == 0 && getWorld() instanceof ServerWorld world) {
            // Harmless bubbles drift around it, so it hides among them.
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.5), getZ(), 1, 2.0, 1.0, 2.0, 0.01);
        }
        PlayerEntity near = getWorld().getClosestPlayer(this, WAKE_DISTANCE);
        if (near != null && !near.isSpectator() && !near.isCreative()) {
            reveal(near);
        }
    }

    /** Revealed, it fires its little bubbles in quick bursts at a target that is not right next to it. */
    private void volley() {
        LivingEntity target = getTarget();
        if (target == null || !(getWorld() instanceof ServerWorld world)) {
            volleyShotsLeft = 0;
            return;
        }
        if (volleyShotsLeft == 0 && age >= nextVolleyAge && squaredDistanceTo(target) <= VOLLEY_RANGE * VOLLEY_RANGE
                && squaredDistanceTo(target) > 4.0 && canSee(target)) {
            volleyShotsLeft = VOLLEY_SHOTS;
            nextVolleyAge = age + VOLLEY_INTERVAL_TICKS;
        }
        if (volleyShotsLeft > 0 && age % VOLLEY_SHOT_GAP_TICKS == 0) {
            volleyShotsLeft--;
            WildShots.bubble(world, this, target, VOLLEY_DAMAGE, 0.25);
            playAttackAnimation();
            playSound(SummonerSounds.BUBBLELING_SHOOT, 1.0f, 0.8f);
        }
    }

    /** Drops the disguise and goes for {@code prey}. */
    private void reveal(@Nullable LivingEntity prey) {
        dataTracker.set(REVEALED, true);
        if (prey != null) {
            setTarget(prey);
        }
        playSound(SummonerSounds.BUBBLE_MIMIC_REVEAL, 1.2f, 1.0f);
        if (getWorld() instanceof ServerWorld world) {
            world.spawnParticles(ModParticles.SOAP_BUBBLE, getX(), getBodyY(0.6), getZ(), 30, 0.6, 0.4, 0.6, 0.15);
            world.spawnParticles(ParticleTypes.SQUID_INK, getX(), getBodyY(0.5), getZ(), 8, 0.4, 0.3, 0.4, 0.02);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        boolean hurt = super.damage(source, amount);
        if (hurt && !isRevealed() && !getWorld().isClient() && isAlive()) {
            reveal(source.getAttacker() instanceof LivingEntity attacker ? attacker : null);
        }
        return hurt;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient()) {
            lastReveal = reveal;
            reveal = isRevealed() ? Math.min(1.0f, reveal + REVEAL_SPEED) : 0.0f;
        }
    }

    /** The reveal amount, 0 disguised to 1 open (used by the model in place of a special). */
    @Override
    public float specialProgress(float tickDelta) {
        return lastReveal + (reveal - lastReveal) * tickDelta;
    }

    @Override
    public boolean isDisallowedInPeaceful() {
        return true;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putBoolean(NBT_REVEALED, isRevealed());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(REVEALED, nbt.getBoolean(NBT_REVEALED));
    }

    @Override
    protected SoundEvent attackSound() {
        return SummonerSounds.BUBBLE_MIMIC_CHOMP;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isRevealed() ? SummonerSounds.BUBBLE_MIMIC_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SummonerSounds.BUBBLE_MIMIC_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SummonerSounds.BUBBLE_MIMIC_DEATH;
    }

    /** Melee only once revealed: a disguised mimic sits still. */
    private final class RevealedMeleeGoal extends MeleeAttackGoal {

        RevealedMeleeGoal() {
            super(BubbleMimicEntity.this, 1.15, true);
        }

        @Override
        public boolean canStart() {
            return isRevealed() && super.canStart();
        }

        @Override
        public boolean shouldContinue() {
            return isRevealed() && super.shouldContinue();
        }
    }
}
