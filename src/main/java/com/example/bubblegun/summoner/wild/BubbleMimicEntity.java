package com.example.bubblegun.summoner.wild;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.summoner.SummonerSounds;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.VisualFx;
import com.example.bubblegun.visual.VisualPalette;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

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
    /** Ticks before a volley at which the mimic visibly gathers it in its maw (does not change the timing). */
    private static final int TELEGRAPH_TICKS = 12;
    private static final int TELEGRAPH_MOTES = 10;
    private static final double TELEGRAPH_RADIUS = 1.2;
    /** Below this share of its health the mimic is enraged: a roar and a redder aura (looks only). */
    private static final float RAGE_SHARE = 0.35f;
    private static final int RAGE_COLOR = 0xE0408A;
    /** Its health bar shows to players this close while it is revealed, and goes beyond the far distance. */
    private static final double BAR_NEAR = 24.0;
    private static final double BAR_FAR = 32.0;
    private static final int BAR_REFRESH_TICKS = 10;
    private static final float AURA_CHANCE = 0.2f;
    private static final float RAGE_AURA_CHANCE = 0.45f;

    /** Age at which the next volley starts, and shots left in the current one (not saved). */
    private int nextVolleyAge;
    private int volleyShotsLeft;

    /** Server: its health bar, shown to players nearby while it is revealed. */
    private final ServerBossBar healthBar = new ServerBossBar(getDisplayName(), BossBar.Color.PURPLE,
            BossBar.Style.NOTCHED_10);
    /** Server: whether it has roared in rage (not saved; a loaded mimic that is already hurt does not roar). */
    private boolean enraged;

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
            updateHealthBar();
            rage();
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
        if (volleyShotsLeft == 0 && age == nextVolleyAge - TELEGRAPH_TICKS
                && squaredDistanceTo(target) <= VOLLEY_RANGE * VOLLEY_RANGE && canSee(target)) {
            telegraph(world);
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

    /** The warning before a volley: motes stream into its maw with a rising hum. */
    private void telegraph(ServerWorld world) {
        Vec3d mouth = getPos().add(getRotationVector().multiply(getWidth() * 0.5)).add(0.0, getHeight() * 0.5, 0.0);
        int motes = VisualConfig.get().count(TELEGRAPH_MOTES);
        for (int i = 0; i < motes; i++) {
            double angle = Math.PI * 2.0 * i / motes;
            Vec3d from = mouth.add(Math.cos(angle) * TELEGRAPH_RADIUS, (random.nextDouble() - 0.5) * TELEGRAPH_RADIUS,
                    Math.sin(angle) * TELEGRAPH_RADIUS);
            VisualFx.launch(world, from, BubbleParticles.ENERGY_MOTE.of(i % 2 == 0 ? VisualPalette.UNSTABLE_VIOLET
                    : VisualPalette.TURQUOISE), mouth.subtract(from).multiply(0.09));
        }
        playSound(ModSounds.MOP_CHARGE, 0.7f, 1.5f);
    }

    /** Badly hurt, it roars once: dark mist and a ring of light, and its aura and health bar turn red. */
    private void rage() {
        if (enraged || getHealth() >= getMaxHealth() * RAGE_SHARE || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        enraged = true;
        healthBar.setColor(BossBar.Color.RED);
        Vec3d center = getPos().add(0.0, getHeight() * 0.5, 0.0);
        VisualFx.burst(world, center, BubbleParticles.SMOKE_WISP.of(RAGE_COLOR), 10, 0.6, 0.05);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(RAGE_COLOR, 3.0f), 1, 0.0, 0.0);
        VisualFx.burst(world, center, BubbleParticles.MAGIC_SPARK.of(RAGE_COLOR), 12, 0.5, 0.2);
        playSound(SummonerSounds.BUBBLE_MIMIC_REVEAL, 1.4f, 0.7f);
    }

    /** Shows its health bar to the players near it and hides it from those who left. */
    private void updateHealthBar() {
        healthBar.setPercent(getHealth() / getMaxHealth());
        if (age % BAR_REFRESH_TICKS != 0 || !(getWorld() instanceof ServerWorld world)) {
            return;
        }
        for (ServerPlayerEntity player : List.copyOf(healthBar.getPlayers())) {
            if (player.isRemoved() || player.getWorld() != world
                    || player.squaredDistanceTo(this) > BAR_FAR * BAR_FAR) {
                healthBar.removePlayer(player);
            }
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isSpectator() && player.squaredDistanceTo(this) <= BAR_NEAR * BAR_NEAR) {
                healthBar.addPlayer(player);
            }
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        healthBar.clearPlayers();
    }

    @Override
    public void setCustomName(@Nullable Text name) {
        super.setCustomName(name);
        healthBar.setName(getDisplayName());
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
            Vec3d center = getPos().add(0.0, getHeight() * 0.5, 0.0);
            VisualFx.burst(world, center, BubbleParticles.SMOKE_WISP.of(VisualPalette.UNSTABLE_VIOLET), 8, 0.4, 0.02);
            VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(VisualPalette.UNSTABLE_VIOLET, 3.0f), 1, 0.0,
                    0.0);
            VisualFx.burst(world, center, BubbleParticles.BUBBLE_POP, 4, 0.5, 0.0);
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
            aura();
        }
    }

    /** Client: revealed, a dark mist curls round its base, with motes; enraged, redder, thicker and sparking. */
    private void aura() {
        if (!isRevealed() || !isAlive() || !VisualConfig.get().auras()) {
            return;
        }
        boolean angry = getHealth() < getMaxHealth() * RAGE_SHARE;
        World world = getWorld();
        if (random.nextFloat() < (angry ? RAGE_AURA_CHANCE : AURA_CHANCE)) {
            world.addParticle(BubbleParticles.SMOKE_WISP.of(angry ? RAGE_COLOR : VisualPalette.UNSTABLE_VIOLET,
                    0.8f), getParticleX(0.8), getY() + 0.1, getParticleZ(0.8), 0.0, 0.02, 0.0);
        }
        if (random.nextFloat() < AURA_CHANCE) {
            world.addParticle(BubbleParticles.ENERGY_MOTE.of(angry ? RAGE_COLOR : VisualPalette.TURQUOISE),
                    getParticleX(0.7), getY() + random.nextDouble() * getHeight(), getParticleZ(0.7), 0.0, 0.02, 0.0);
        }
        if (angry && random.nextFloat() < AURA_CHANCE) {
            world.addParticle(BubbleParticles.MAGIC_SPARK.of(RAGE_COLOR, 0.7f), getParticleX(0.6),
                    getY() + random.nextDouble() * getHeight(), getParticleZ(0.6), 0.0, 0.05, 0.0);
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
