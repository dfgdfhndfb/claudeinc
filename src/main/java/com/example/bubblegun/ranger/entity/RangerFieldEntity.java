package com.example.bubblegun.ranger.entity;

import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.RangerHits.HitSource;
import com.example.bubblegun.ranger.RangerSounds;
import com.example.bubblegun.ranger.RangerSummons;
import com.example.bubblegun.ranger.armor.RangerArmorTier;
import com.example.bubblegun.ranger.armor.RangerSetBonus;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileTraits.FieldSpawn;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.summoner.whip.WhipEffects;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualFx;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A lingering area a ranger shot leaves: a frost zone, a venom cloud, a rift, a portal, a singularity, a time mark
 * on a creature, a burst of burning bubbles or a pulsing giant bubble. The server runs it; clients draw it by its
 * tracked {@link #kind()}, {@link #radius()}, {@link #duration()}, {@link #element()}, {@link #weaponId()} and
 * {@link #attachedId()}. Each player may have {@link RangerLimits#MAX_FIELDS} at once (the oldest pops first); it
 * strikes a creature at most once every {@link RangerLimits#REHIT_TICKS} ticks, pops when its owner leaves, and is
 * never saved.
 */
public class RangerFieldEntity extends ProjectileEntity implements RangerSummons.Poppable {

    private static final TrackedData<Integer> KIND =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> RADIUS =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> DURATION =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ELEMENT =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> WEAPON =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> ATTACHED =
            DataTracker.registerData(RangerFieldEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final int FROST_SLOW_TICKS = 30;
    private static final int VENOM_TICKS = 40;
    private static final float EMBER_SECONDS = 3.0f;
    private static final double RIFT_PULL = 0.12;
    private static final double SINGULARITY_PULL_MIN = 0.05;
    private static final double SINGULARITY_PULL_MAX = 0.3;
    /** A singularity's final blast reaches this share of its pull radius. */
    private static final float SINGULARITY_BLAST_SHARE = 2.0f / 3.0f;
    /** A portal's second shot comes out this many ticks after it opens. */
    private static final int PORTAL_SHOT_TICK = 6;
    private static final double PORTAL_SEEK_RANGE = 16.0;
    private static final double PORTAL_SHOT_SPEED = 2.2;
    private static final int PORTAL_SHOT_LIFETIME = 20;
    /** A pulsing giant bubble waits this long before its first pulse. */
    private static final int PULSE_DELAY_TICKS = 20;
    /** How high above and below a ground field (zone, cloud) still reaches, blocks. */
    private static final double GROUND_REACH = 1.5;

    private float pulseDamage;
    private final Map<Integer, Integer> lastHit = new HashMap<>();
    private boolean finished;

    public RangerFieldEntity(EntityType<? extends RangerFieldEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    /**
     * Opens a field and counts it against its owner's limit.
     *
     * @param spawn       which field, how big and for how long
     * @param pulseDamage damage of each of its strikes (0 for fields that only slow, pull or show)
     * @param attach      the creature a time mark sits on, or {@code null}
     */
    public static RangerFieldEntity open(ServerWorld world, ServerPlayerEntity owner, FieldSpawn spawn, Vec3d at,
                                         float pulseDamage, Element element, String weapon,
                                         @Nullable LivingEntity attach) {
        RangerFieldEntity field = new RangerFieldEntity(RangerEntities.FIELD, world);
        field.setOwner(owner);
        field.pulseDamage = Float.isFinite(pulseDamage) ? Math.max(0.0f, pulseDamage) : 0.0f;
        field.dataTracker.set(KIND, spawn.kind().ordinal());
        field.dataTracker.set(RADIUS, spawn.radius());
        field.dataTracker.set(DURATION, spawn.ticks());
        field.dataTracker.set(ELEMENT, element.ordinal());
        field.dataTracker.set(WEAPON, weapon);
        field.dataTracker.set(ATTACHED, attach == null ? -1 : attach.getId());
        field.setPosition(attach != null ? attach.getPos().add(0.0, attach.getHeight() * 0.5, 0.0) : at);
        world.spawnEntity(field);
        RangerSummons.add(owner.getUuid(), RangerSummons.fieldKind(spawn.ticks()), field);
        RangerHits.play(world, at, RangerSounds.field(spawn.kind()), 0.8f);
        return field;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, FieldKind.FROST_ZONE.ordinal());
        builder.add(RADIUS, 1.0f);
        builder.add(DURATION, 1);
        builder.add(ELEMENT, Element.NONE.ordinal());
        builder.add(WEAPON, "");
        builder.add(ATTACHED, -1);
    }

    /** Which field it is. */
    public FieldKind kind() {
        FieldKind kind = FieldKind.byIndex(dataTracker.get(KIND));
        return kind == null ? FieldKind.FROST_ZONE : kind;
    }

    /** Its radius, blocks. */
    public float radius() {
        return dataTracker.get(RADIUS);
    }

    /** How long it lasts in all, ticks (its age tells how far along it is). */
    public int duration() {
        return Math.max(1, dataTracker.get(DURATION));
    }

    /** Its element. */
    public Element element() {
        return Element.byIndex(dataTracker.get(ELEMENT));
    }

    /** Id of the weapon whose shot made it (without the namespace). */
    public String weaponId() {
        return dataTracker.get(WEAPON);
    }

    /** Entity id of the creature a time mark sits on, or -1. */
    public int attachedId() {
        return dataTracker.get(ATTACHED);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!(getOwner() instanceof ServerPlayerEntity owner) || owner.isRemoved() || owner.getWorld() != world) {
            discard();
            return;
        }
        LivingEntity attached = null;
        if (attachedId() >= 0) {
            if (world.getEntityById(attachedId()) instanceof LivingEntity living && living.isAlive()) {
                attached = living;
                setPosition(living.getPos().add(0.0, living.getHeight() * 0.5, 0.0));
            } else {
                discard();
                return;
            }
        }
        if (age >= duration()) {
            finish(world, owner, attached);
            return;
        }
        switch (kind()) {
            case FROST_ZONE -> frost(world, owner);
            case VENOM_CLOUD -> venom(world, owner);
            case RIFT -> rift(world, owner);
            case PORTAL -> portal(world, owner);
            case SINGULARITY -> singularity(world, owner);
            case TIME_MARK -> timeMark(world);
            case EMBER_BURST -> ember(world, owner);
            case PULSE_BUBBLE -> pulseBubble(world, owner);
        }
    }

    private boolean pulse() {
        return age % kind().pulseTicks() == 0;
    }

    private HitSource source(ServerWorld world, ServerPlayerEntity owner) {
        return new HitSource(world, owner, this, getPos(), weaponId(),
                ProjectileTraits.builder().element(element()).build(), 0.1f);
    }

    /** Strikes a creature, at most once every {@link RangerLimits#REHIT_TICKS} ticks. */
    private void strike(HitSource source, LivingEntity target, float amount) {
        Integer last = lastHit.get(target.getId());
        if (last != null && age - last < RangerLimits.REHIT_TICKS) {
            return;
        }
        if (RangerHits.strike(source, target, amount, false)) {
            lastHit.put(target.getId(), age);
        }
    }

    private List<LivingEntity> inside(ServerWorld world, ServerPlayerEntity owner, boolean ground) {
        List<LivingEntity> found = RangerHits.around(world, owner, getPos(), radius());
        if (ground) {
            found.removeIf(entity -> Math.abs(entity.getY() - getY()) > GROUND_REACH);
        }
        return found;
    }

    private void frost(ServerWorld world, ServerPlayerEntity owner) {
        if (!pulse()) {
            return;
        }
        RangerArmorTier set = RangerSetBonus.fullSet(owner);
        int level = 1 + (set != null ? set.frostLevel() : 0);
        for (LivingEntity target : inside(world, owner, true)) {
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, FROST_SLOW_TICKS, level), owner);
        }
        VisualFx.ring(world, getPos().add(0.0, 0.1, 0.0), radius(), ParticleTypes.SNOWFLAKE, 16, 0.01);
    }

    private void venom(ServerWorld world, ServerPlayerEntity owner) {
        if (!pulse()) {
            return;
        }
        RangerArmorTier set = RangerSetBonus.fullSet(owner);
        int level = set != null ? set.venomLevel() : 0;
        for (LivingEntity target : inside(world, owner, true)) {
            target.addStatusEffect(new StatusEffectInstance(WhipEffects.SOAP_VENOM, VENOM_TICKS, level), owner);
        }
        VisualFx.burst(world, getPos(), BubbleParticles.SMOKE_WISP.of(Element.VENOM.color()), 6, radius() * 0.5,
                0.01);
    }

    private void rift(ServerWorld world, ServerPlayerEntity owner) {
        HitSource source = source(world, owner);
        for (LivingEntity target : inside(world, owner, false)) {
            RangerHits.pull(target, getPos(), RIFT_PULL);
            if (pulse() && pulseDamage > 0.0f) {
                strike(source, target, pulseDamage);
            }
        }
        if (age % 2 == 0) {
            VisualFx.burst(world, getPos(), ParticleTypes.REVERSE_PORTAL, 4, radius() * 0.4, 0.05);
        }
    }

    private void portal(ServerWorld world, ServerPlayerEntity owner) {
        if (age != PORTAL_SHOT_TICK || pulseDamage <= 0.0f) {
            return;
        }
        List<LivingEntity> targets = RangerHits.targets(world, owner, getPos(), PORTAL_SEEK_RANGE);
        if (targets.isEmpty()) {
            return;
        }
        LivingEntity target = targets.get(0);
        Vec3d aim = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0).subtract(getPos());
        if (aim.lengthSquared() < 1.0e-6) {
            return;
        }
        ProjectileTraits shotTraits = ProjectileTraits.builder().element(element()).build();
        RangerProjectileEntity.launch(world, owner, getPos(), aim.normalize().multiply(PORTAL_SHOT_SPEED),
                new RangerProjectileEntity.Launch(weaponId(), null, pulseDamage, 0.0f, shotTraits,
                        ProjectileVisual.BUBBLE, 1.0f, PORTAL_SHOT_LIFETIME, 0.1f, 1.0f, SplitBudget.none(), 1),
                null);
    }

    private void singularity(ServerWorld world, ServerPlayerEntity owner) {
        double progress = age / (double) duration();
        double strength = SINGULARITY_PULL_MIN + (SINGULARITY_PULL_MAX - SINGULARITY_PULL_MIN) * progress;
        for (LivingEntity target : inside(world, owner, false)) {
            RangerHits.pull(target, getPos(), strength);
        }
        if (age % 3 == 0) {
            VisualFx.ring(world, getPos(), radius() * (1.0 - progress * 0.7), BubbleParticles.GLOWING_BUBBLE
                    .of(Element.RAINBOW.color()), 10, -0.08);
        }
    }

    private void timeMark(ServerWorld world) {
        if (age % 10 == 0) {
            VisualFx.burst(world, getPos(), BubbleParticles.LIGHT_RING.of(0xFFD45A, 0.8f), 1, 0.0, 0.0);
        }
    }

    private void ember(ServerWorld world, ServerPlayerEntity owner) {
        if (age != 1) {
            return;
        }
        HitSource source = source(world, owner);
        for (LivingEntity target : inside(world, owner, false)) {
            if (pulseDamage > 0.0f) {
                strike(source, target, pulseDamage);
            }
            target.setOnFireFor(EMBER_SECONDS);
        }
        VisualFx.burst(world, getPos(), ParticleTypes.FLAME, Math.round(10 * radius()), radius() * 0.4, 0.08);
        VisualFx.burst(world, getPos(), BubbleParticles.GLOWING_BUBBLE.of(Element.EMBER.color()),
                Math.round(6 * radius()), radius() * 0.4, 0.1);
    }

    private void pulseBubble(ServerWorld world, ServerPlayerEntity owner) {
        if (age < PULSE_DELAY_TICKS || !pulse() || pulseDamage <= 0.0f) {
            return;
        }
        HitSource source = source(world, owner);
        for (LivingEntity target : inside(world, owner, false)) {
            strike(source, target, pulseDamage);
            RangerHits.knockAway(target, getPos(), 0.4f);
        }
        VisualFx.burst(world, getPos(), BubbleParticles.LIGHT_RING.of(0xFFFFFF, radius()), 1, 0.0, 0.0);
        RangerHits.play(world, getPos(), RangerSounds.EXPLOSION, 0.6f);
    }

    /** Its time is up: a singularity bursts, a time mark strikes again; then it is gone. */
    private void finish(ServerWorld world, ServerPlayerEntity owner, @Nullable LivingEntity attached) {
        if (finished) {
            return;
        }
        finished = true;
        HitSource source = source(world, owner);
        if (kind() == FieldKind.SINGULARITY && pulseDamage > 0.0f) {
            RangerHits.explode(source.with(ProjectileTraits.builder().element(Element.RAINBOW).build()), getPos(),
                    radius() * SINGULARITY_BLAST_SHARE, pulseDamage, null);
        } else if (kind() == FieldKind.TIME_MARK && attached != null && pulseDamage > 0.0f) {
            RangerHits.strike(source, attached, pulseDamage, false);
            VisualFx.burst(world, getPos(), BubbleParticles.LIGHT_RING.of(0xFFD45A, 2.0f), 1, 0.0, 0.0);
            VisualFx.burst(world, getPos(), BubbleParticles.MAGIC_SPARK.of(0xFFD45A), 10, 0.3, 0.2);
            RangerHits.play(world, getPos(), RangerSounds.field(FieldKind.TIME_MARK), 0.9f);
        }
        discard();
    }

    @Override
    public void popEarly() {
        if (getWorld() instanceof ServerWorld world) {
            VisualFx.burst(world, getPos(), BubbleParticles.BUBBLE_POP, 6, 0.3, 0.0);
        }
        finished = true;
        discard();
    }

    @Override
    protected boolean canHit(Entity entity) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 96.0 * 96.0;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        // A field is never saved.
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        // A field is never saved.
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
