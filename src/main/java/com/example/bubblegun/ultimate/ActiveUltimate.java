package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.RangerHits;
import com.example.bubblegun.ranger.core.HitLedger;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.CascadeBudget;
import com.example.bubblegun.ultimate.core.CraterShape;
import com.example.bubblegun.ultimate.core.GravityPull;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.entity.CascadeBubbleEntity;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import com.example.bubblegun.ultimate.net.UltimateSwarmPayload;
import com.example.bubblegun.ultimate.world.Craters;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * One ultimate running on the server: its timeline, the stages it tells nearby players about, its blows (each
 * foe hurt at most once per blow, {@link HitLedger}), the bubbles of its cascade and what their bursts do. It ends
 * by itself, when its caster leaves, dies or changes world, or after {@link #maxTicks()} at the latest; ending
 * always tells clients.
 *
 * <p>The cascade is shared by both ultimates: a large bubble (tier 1) bursts with damage, a small crater, puddles
 * and, budget allowing, small bubbles (tier 2); a small one bursts with a smaller blast and, budget allowing, throws
 * the final swarm, which is drawn by clients only and leaves droplet puddles where it lands. Budgets
 * ({@link CascadeBudget}) cap how many bubbles of each a cast can ever make.
 */
public abstract class ActiveUltimate {

    /** The ultimates' own damage type (knockback is theirs, not the hurt animation's). */
    public static final RegistryKey<DamageType> DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE,
            Identifier.of(BubbleGunMod.MOD_ID, "ultimate"));

    /** How long the final swarm's bubbles fly at least, ticks. */
    private static final int SWARM_MIN_TICKS = 10;
    private static final int SWARM_EXTRA_TICKS = 6;
    /** The final swarm lands between these distances from its burst, blocks. */
    private static final double SWARM_MIN_REACH = 1.4;
    private static final double SWARM_EXTRA_REACH = 3.4;
    /** A final-swarm pop hurts within this radius. */
    private static final double BLOOM_RADIUS = 1.3;

    protected final ServerPlayerEntity owner;
    protected final ServerWorld world;
    protected final UltimateKind kind;
    protected final int castId;
    protected final Vec3d target;
    protected final long seed;
    protected final Random random;
    protected final HitLedger ledger = new HitLedger();
    protected final CascadeBudget bubbles;
    protected final CascadeBudget swarm;
    /** Ticks since the cast (0 on its first tick). */
    protected int age = -1;
    /** Cascade bubbles of this cast still flying. */
    protected int flying;
    private int nextStrike = 1;
    private boolean ended;
    private final List<Later> later = new ArrayList<>();

    private record Later(int at, Runnable action) {
    }

    protected ActiveUltimate(ServerPlayerEntity owner, UltimateKind kind, int castId, Vec3d target, long seed,
                             int maxBubbles, int maxSwarm) {
        this.owner = owner;
        this.world = owner.getServerWorld();
        this.kind = kind;
        this.castId = castId;
        this.target = target;
        this.seed = seed;
        this.random = Random.create(seed);
        this.bubbles = new CascadeBudget(maxBubbles);
        this.swarm = new CascadeBudget(maxSwarm);
    }

    /** The longest it may run, ticks. */
    protected abstract int maxTicks();

    /** One tick of it (age already advanced); true once it is done. */
    protected abstract boolean step();

    /** Whether it can still be called off (and its cooldown given back). */
    public abstract boolean cancellable();

    /** What a large bubble's burst does beyond the common cascade (its damage and sizes). */
    protected abstract BurstRules rules(int tier);

    /**
     * How one level of the cascade bursts.
     *
     * @param damage      damage at the centre of the burst
     * @param radius      how far the burst hurts, blocks
     * @param crater      the burst's crater radius, blocks (0: none)
     * @param puddle      the burst's puddle radius, blocks
     * @param children    how many bubbles of the next level it wants to throw
     * @param swarmDamage damage of each final-swarm pop (if it throws the swarm)
     */
    protected record BurstRules(float damage, double radius, double crater, double puddle, int children,
                                float swarmDamage) {
    }

    /** Advances it one tick; true once it has ended (and told clients). */
    public final boolean tick() {
        if (ended) {
            return true;
        }
        if (owner.isRemoved() || !owner.isAlive() || owner.getServerWorld() != world) {
            end();
            return true;
        }
        age++;
        runLater();
        boolean done = step();
        if (age == 0 && !ended) {
            UltimateEvents.CAST.invoker().onCast(this);
        }
        if (done || age >= maxTicks()) {
            end();
        }
        return ended;
    }

    /** Ends it now: tells clients once. Bubbles already flying burst harmlessly. */
    public final void end() {
        if (ended) {
            return;
        }
        ended = true;
        later.clear();
        send(UltimateStage.END, target, Vec3d.ZERO, 0, 0.0f);
        UltimateEvents.END.invoker().onEnd(this);
    }

    /** Where it was cast. */
    public final Vec3d target() {
        return target;
    }

    /** Ticks since the cast (0 on its first tick). */
    public final int age() {
        return age;
    }

    /** Whether the ultimates may leave soap puddles ({@link UltimateConfig.World#puddles}). */
    protected static boolean puddles() {
        return UltimateConfig.get().world.puddles;
    }

    /** Tells listeners ({@link UltimateEvents#IMPACT}) that it struck hard somewhere. */
    protected final void impact(Vec3d at, double radius) {
        UltimateEvents.IMPACT.invoker().onImpact(this, at, radius);
    }

    /** Whether it has ended. */
    public final boolean ended() {
        return ended;
    }

    /** Whose it is. */
    public final ServerPlayerEntity owner() {
        return owner;
    }

    /** Its id. */
    public final int castId() {
        return castId;
    }

    /** Which ultimate. */
    public final UltimateKind kind() {
        return kind;
    }

    /** Whether the cascade is over: nothing flying, nothing waiting to land. */
    protected final boolean cascadeDone() {
        return flying <= 0 && later.isEmpty();
    }

    /** Runs {@code action} {@code delay} ticks from now (unless it ends first). */
    protected final void later(int delay, Runnable action) {
        later.add(new Later(age + Math.max(1, delay), action));
    }

    private void runLater() {
        if (later.isEmpty()) {
            return;
        }
        List<Runnable> due = new ArrayList<>();
        Iterator<Later> iterator = later.iterator();
        while (iterator.hasNext()) {
            Later entry = iterator.next();
            if (entry.at <= age) {
                due.add(entry.action);
                iterator.remove();
            }
        }
        due.forEach(Runnable::run);
    }

    // -------------------------------------------------------------------------------------------- Telling clients.

    /** Tells everyone near the cast about a stage. */
    protected final void send(UltimateStage stage, Vec3d at, Vec3d direction, int index, float value) {
        sendTimed(stage, at, direction, index, value, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    /** Tells everyone near the cast about a stage that carries timings ({@link UltimateStage#CAST}). */
    protected final void sendTimed(UltimateStage stage, Vec3d at, Vec3d direction, int index, float value, float a,
                                   float b, float c, float d, float e) {
        broadcast(new UltimateStagePayload(castId, kind.ordinal(), stage.ordinal(), owner.getId(), at.x, at.y, at.z,
                (float) direction.x, (float) direction.y, (float) direction.z, index, value, a, b, c, d, e));
    }

    /**
     * Tells everyone near the cast about a batch of planned pieces ({@link UltimatePlanPayload}): once per batch,
     * never per tick.
     */
    protected final void sendPlan(int channel, float[] values) {
        broadcast(new UltimatePlanPayload(castId, kind.ordinal(), channel, Math.max(0, age), values));
    }

    private void broadcast(CustomPayload payload) {
        double range = UltimateConfig.get().viewDistance;
        double reach = range * range;
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            if (viewer == owner || viewer.squaredDistanceTo(target) <= reach
                    || viewer.squaredDistanceTo(owner) <= reach) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------- Blows.

    /** A fresh blow: every foe can be hurt by it once. */
    protected final int newStrike() {
        return nextStrike++;
    }

    /** The source of the ultimate's blows. */
    protected final DamageSource source() {
        return new DamageSource(world.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DAMAGE), owner,
                owner);
    }

    /**
     * Hurts every foe within {@code radius} of a point once for this blow, less towards the edge, and throws them
     * outwards.
     *
     * @param knockback the push at the centre, blocks per tick (0 for none)
     * @param lift      the upward throw at the centre, blocks per tick
     * @return how many were hurt
     */
    protected final int blast(int strike, Vec3d centre, double radius, float damage, double knockback,
                              double lift) {
        int hurt = 0;
        for (LivingEntity foe : RangerHits.around(world, owner, centre, radius)) {
            if (!ledger.first(strike, foe.getId())) {
                continue;
            }
            double distance = foe.getPos().add(0.0, foe.getHeight() * 0.5, 0.0).distanceTo(centre);
            double falloff = 1.0 - 0.6 * Math.min(1.0, distance / radius);
            if (damage > 0.0f && foe.damage(source(), (float) (damage * falloff))) {
                hurt++;
            }
            if (knockback > 0.0) {
                Vec3d from = foe.getPos().add(0.0, foe.getHeight() * 0.5, 0.0).subtract(centre);
                Point push = GravityPull.blast(new Point(from.x, from.y, from.z), knockback, radius, lift);
                double resistance = 1.0
                        - Math.min(1.0, foe.getAttributeValue(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE));
                foe.addVelocity(push.x() * resistance, push.y() * resistance, push.z() * resistance);
                foe.velocityModified = true;
            }
        }
        return hurt;
    }

    // -------------------------------------------------------------------------------------------- The cascade.

    /**
     * Throws bubbles of a cascade level out of a point, as many as the budget still allows.
     *
     * @param tier       1 (large) or 2 (small)
     * @param wanted     how many it would like
     * @param horizontal horizontal speed range: min, max (blocks per tick)
     * @param vertical   upward speed range: min, max
     * @return how many were thrown
     */
    protected final int launch(Vec3d from, int tier, int wanted, double[] horizontal, double[] vertical) {
        int count = bubbles.take(wanted);
        float turn = random.nextFloat() * MathHelper.TAU;
        for (int index = 0; index < count; index++) {
            // Spread round evenly, each knocked a little off its slot, so they fly everywhere but never in clumps.
            float angle = turn + MathHelper.TAU * index / count + (random.nextFloat() - 0.5f) * 0.6f;
            double speed = horizontal[0] + random.nextDouble() * (horizontal[1] - horizontal[0]);
            double up = vertical[0] + random.nextDouble() * (vertical[1] - vertical[0]);
            Vec3d velocity = new Vec3d(MathHelper.cos(angle) * speed, up, MathHelper.sin(angle) * speed);
            float size = tier == 1 ? 1.5f + random.nextFloat() * 0.9f : 0.7f + random.nextFloat() * 0.4f;
            double gravity = tier == 1 ? 0.034 : 0.042;
            CascadeBubbleEntity bubble = CascadeBubbleEntity.create(world, owner, castId, kind, tier,
                    random.nextInt(4), size, gravity, from.add(0.0, tier == 1 ? 1.2 : 0.6, 0.0), velocity);
            if (world.spawnEntity(bubble)) {
                flying++;
            }
        }
        return count;
    }

    /** A bubble of this cast burst. */
    final void onBurst(CascadeBubbleEntity bubble, Vec3d at, Vec3d normal, @Nullable LivingEntity struck) {
        flying = Math.max(0, flying - 1);
        if (ended) {
            return;
        }
        int tier = bubble.tier();
        BurstRules rules = rules(tier);
        UltimateStage stage = tier == 1 ? UltimateStage.SHATTER_HIT : UltimateStage.MULTIPLY_HIT;
        send(stage, at, normal, bubble.variant(), bubble.size());
        int strike = newStrike();
        blast(strike, at, rules.radius(), rules.damage(), tier == 1 ? 0.9 : 0.45, tier == 1 ? 0.45 : 0.25);
        if (struck != null && ledger.first(strike, struck.getId()) && rules.damage() > 0.0f) {
            struck.damage(source(), rules.damage());
        }
        BlockPos ground = Craters.ground(world, at);
        if (ground != null && rules.crater() > 0.0) {
            CraterShape shape = new CraterShape(rules.crater(), rules.crater() * 0.55, rules.crater() * 0.6,
                    tier == 1 ? 0.7 : 0.9, random.nextLong());
            Craters.blast(world, owner, ground, shape, () -> {
                if (puddles()) {
                    SoapPuddles.spread(world, at, rules.puddle());
                }
            });
        } else if (rules.puddle() > 0.0 && puddles()) {
            SoapPuddles.spread(world, at, rules.puddle());
        }
        if (rules.children() <= 0) {
            return;
        }
        if (tier == 1) {
            int thrown = launch(at, 2, rules.children(), new double[]{0.22, 0.48}, new double[]{0.32, 0.6});
            if (thrown > 0) {
                send(UltimateStage.MULTIPLY_LAUNCH, at, new Vec3d(0.0, 1.0, 0.0), thrown, 0.0f);
            }
        } else {
            bloom(at, rules.children(), rules.swarmDamage());
        }
    }

    /** Throws the final swarm out of a point: drawn by clients, with a droplet puddle and a sting where each lands. */
    protected final void bloom(Vec3d from, int wanted, float damage) {
        int count = Math.min(UltimateSwarmPayload.MAX_BUBBLES, swarm.take(wanted));
        if (count <= 0) {
            return;
        }
        int ticks = SWARM_MIN_TICKS + random.nextInt(SWARM_EXTRA_TICKS + 1);
        List<Vec3d> spots = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            float angle = random.nextFloat() * MathHelper.TAU;
            double reach = SWARM_MIN_REACH + random.nextDouble() * SWARM_EXTRA_REACH;
            Vec3d over = from.add(MathHelper.cos(angle) * reach, 1.5, MathHelper.sin(angle) * reach);
            BlockPos ground = Craters.ground(world, over);
            spots.add(ground == null ? over.add(0.0, -1.5, 0.0) : Vec3d.ofBottomCenter(ground.up()));
        }
        float[] landing = new float[spots.size() * 3];
        for (int index = 0; index < spots.size(); index++) {
            landing[index * 3] = (float) spots.get(index).x;
            landing[index * 3 + 1] = (float) spots.get(index).y;
            landing[index * 3 + 2] = (float) spots.get(index).z;
        }
        broadcast(new UltimateSwarmPayload(castId, kind.ordinal(), from.x, from.y, from.z, ticks, random.nextInt(),
                landing));
        later(ticks, () -> {
            int strike = newStrike();
            for (Vec3d spot : spots) {
                blast(strike, spot.add(0.0, 0.3, 0.0), BLOOM_RADIUS, damage, 0.0, 0.0);
                if (puddles()) {
                    SoapPuddles.placeTrail(world, BlockPos.ofFloored(spot));
                }
            }
        });
    }
}
