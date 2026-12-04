package com.example.bubblegun.mop;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModItems;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.ModSounds;
import com.example.bubblegun.summon.MinionEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The server side of the Bubble Mop Spear's combat: every move is decided and dealt here, from the player's
 * {@link MopAction}s and vanilla attacks; clients only animate (see {@link MopAnimation}).
 *
 * <ul>
 *   <li><b>Swing</b> (vanilla left click): a wide arc also grazes everyone else in front; hits in quick
 *       succession build a combo whose last hit is a finisher; random critical hits.</li>
 *   <li><b>Thrust</b> (hold right click): charges up to a limit while the player slows down; on release a long,
 *       precise jab hits the first creature in line, harder and further the longer it was charged.</li>
 *   <li><b>Slam</b> (attack in a jump): the player plunges and the mop slams the ground on landing, hurting,
 *       throwing up and slowing everyone around.</li>
 *   <li><b>Bubble Sweep</b> (tap the ability key): a spin that hits everyone around a few times and ends in a
 *       finishing blow; has a cooldown.</li>
 *   <li><b>Soap Strike</b> (hold the ability key): charges a bubble on the mop head, then a lunge launches it
 *       as a {@link SoapStrikeEntity}; has a cooldown.</li>
 * </ul>
 *
 * <p>Amulets act on the real numbers: attack damage and attack speed (also charge speed), bubble size (radius
 * of slam, sweep and strike), soap saving (durability) and thrust reach.
 */
public final class MopCombat {

    private static final Identifier CHARGE_SLOWDOWN_ID = Identifier.of(BubbleGunMod.MOD_ID, "mop.charging");
    private static final int SLAM_TIMEOUT_TICKS = 60;
    private static final double SLAM_PLUNGE_SPEED = -0.8;
    private static final int CHARGE_SOUND_INTERVAL = 10;
    private static final int SWEEP_PASSES = 4;
    private static final double ARC_HALF_ANGLE_COS = Math.cos(Math.toRadians(60.0));
    private static final double MIN_SPEED_FACTOR = 0.5;

    private static final Map<UUID, State> STATES = new HashMap<>();

    private MopCombat() {
    }

    /** One player's mop state. Ticks are server ticks. */
    private static final class State {
        /** {@link MopAction#THRUST_START} or {@link MopAction#STRIKE_START} while charging, else null. */
        MopAction charging;
        int chargeStart;
        boolean slamPending;
        int slamStart;
        int slamReadyAt;
        /** Ticks into the running sweep, or -1. */
        int sweepTick = -1;
        int sweepReadyAt;
        int strikeReadyAt;
        int combo;
        int lastHit = Integer.MIN_VALUE / 2;
    }

    /** Starts the combat tick. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(MopCombat::onServerTick);
    }

    /** Handles an action sent by a player's client. */
    public static void handle(ServerPlayerEntity player, MopAction action) {
        ItemStack mop = player.getMainHandStack();
        if (!mop.isOf(ModItems.BUBBLE_MOP) || player.isSpectator()) {
            return;
        }
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        int now = player.getServer().getTicks();
        switch (action) {
            case THRUST_START -> startCharge(player, state, MopAction.THRUST_START, MopAnimation.THRUST_CHARGE, now);
            case THRUST_RELEASE -> {
                if (state.charging == MopAction.THRUST_START) {
                    thrust(player, mop, chargeOf(player, state, now, MopConfig.get().thrustMinChargeTicks(),
                            MopConfig.get().thrustFullChargeTicks()));
                    state.charging = null;
                }
            }
            case STRIKE_START -> {
                if (now >= state.strikeReadyAt) {
                    startCharge(player, state, MopAction.STRIKE_START, MopAnimation.STRIKE_CHARGE, now);
                }
            }
            case STRIKE_RELEASE -> {
                if (state.charging == MopAction.STRIKE_START) {
                    strike(player, mop, chargeOf(player, state, now, 0, MopConfig.get().strikeFullChargeTicks()));
                    state.charging = null;
                    state.strikeReadyAt = now + MopConfig.get().strikeCooldownTicks();
                    sendCooldowns(player, state, now);
                }
            }
            case SWEEP -> {
                if (now >= state.sweepReadyAt && state.charging == null && state.sweepTick < 0) {
                    state.sweepTick = 0;
                    state.sweepReadyAt = now + MopConfig.get().sweepCooldownTicks();
                    BubbleMopItem.wear(mop, player, 3);
                    play(player, ModSounds.MOP_SWEEP, 1.0f, 1.0f);
                    toOthers(player, MopAnimation.SWEEP, MopConfig.get().sweepTicks());
                    sendCooldowns(player, state, now);
                }
            }
            case SLAM -> {
                if (!player.isOnGround() && now >= state.slamReadyAt && !state.slamPending) {
                    state.slamPending = true;
                    state.slamStart = now;
                    Vec3d velocity = player.getVelocity();
                    player.setVelocity(velocity.x * 0.5, Math.min(velocity.y, SLAM_PLUNGE_SPEED), velocity.z * 0.5);
                    player.velocityModified = true;
                    toOthers(player, MopAnimation.SLAM_RAISE, 0.0f);
                } else if (!state.slamPending) {
                    // Refused (landed already, or too soon): the player's own client raised the mop at once.
                    ServerPlayNetworking.send(player, new MopAnimationPayload(player.getId(),
                            MopAnimation.CANCEL.ordinal(), 0.0f));
                }
            }
            case CANCEL -> {
                if (state.charging != null) {
                    state.charging = null;
                    toOthers(player, MopAnimation.CANCEL, 0.0f);
                }
            }
            default -> throw new IllegalStateException("unhandled mop action " + action);
        }
    }

    private static void startCharge(ServerPlayerEntity player, State state, MopAction kind, MopAnimation animation,
                                    int now) {
        if (state.charging != null || state.sweepTick >= 0) {
            return;
        }
        state.charging = kind;
        state.chargeStart = now;
        toOthers(player, animation, 0.0f);
    }

    /** Charge 0..1: attack speed (the speed amulet) charges faster; full charge is the limit. */
    private static float chargeOf(PlayerEntity player, State state, int now, int minTicks, int fullTicks) {
        double speed = Math.max(MIN_SPEED_FACTOR,
                player.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED) / BubbleMopItem.BASE_ATTACK_SPEED);
        double charged = (now - state.chargeStart) * speed;
        return (float) MathHelper.clamp((charged - minTicks) / Math.max(1, fullTicks - minTicks), 0.0, 1.0);
    }

    /** Attack damage of the player with the mop, softened when the mop is worn. */
    private static float baseDamage(PlayerEntity player, ItemStack mop) {
        return (float) (player.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                * BubbleMopItem.efficiency(mop) * (1.0f + MopFury.DAMAGE_PER_FURY * MopFury.of(player)));
    }

    /** Called by the mop after a vanilla swing hit {@code target}: arc, combo and critical hit. */
    static void onSwingHit(PlayerEntity player, ItemStack mop, LivingEntity target) {
        if (!(player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        MopConfig config = MopConfig.get();
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        int now = serverPlayer.getServer().getTicks();
        float damage = baseDamage(player, mop);
        Vec3d look = horizontalLook(player);

        // The wide arc grazes everyone else in front.
        for (LivingEntity other : targetsAround(player, player.getPos(), config.arcRadius())) {
            if (other == target) {
                continue;
            }
            Vec3d toOther = other.getPos().subtract(player.getPos()).multiply(1.0, 0.0, 1.0);
            if (toOther.lengthSquared() < 1.0E-6 || toOther.normalize().dotProduct(look) < ARC_HALF_ANGLE_COS) {
                continue;
            }
            if (other.damage(attack(player), (float) (damage * config.arcDamage()))) {
                knockAway(other, player.getPos(), 0.3);
            }
        }

        state.combo = now - state.lastHit <= config.comboWindowTicks() ? state.combo + 1 : 1;
        state.lastHit = now;
        boolean finisher = state.combo >= config.comboFinisherHit();
        if (finisher) {
            state.combo = 0;
            knockAway(target, player.getPos(), 0.8);
            burst(serverPlayer.getServerWorld(), target.getPos().add(0.0, target.getHeight() * 0.6, 0.0),
                    MopFury.bubbles(player, 24), 0.25);
            play(player, ModSounds.MOP_SWING_FAST, 1.0f, 0.9f);
        }
        boolean vanillaCrit = player.fallDistance > 0.0f && !player.isOnGround() && !player.isClimbing()
                && !player.isTouchingWater();
        boolean luckyCrit = player.getRandom().nextDouble() < config.critChance();
        if (luckyCrit && target.isAlive()) {
            target.timeUntilRegen = 0;
            target.damage(attack(player), (float) (damage * config.critBonusDamage()));
        }
        if (vanillaCrit || luckyCrit) {
            critical(serverPlayer, target);
        }
        play(player, ModSounds.MOP_HIT, 0.9f, 1.0f);
        burst(serverPlayer.getServerWorld(), target.getPos().add(0.0, target.getHeight() * 0.6, 0.0),
                MopFury.bubbles(player, 8), 0.12);
        toAll(serverPlayer, MopAnimation.HIT, finisher ? 1.0f : 0.0f);
    }

    /** The thrust on release: a long jab at the first creature in line. */
    private static void thrust(ServerPlayerEntity player, ItemStack mop, float charge) {
        MopConfig config = MopConfig.get();
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0f);
        double reach = config.thrustReach() + config.thrustChargeReach() * charge
                + player.getAttributeValue(ModAttributes.THRUST_REACH);
        Vec3d end = eye.add(look.multiply(reach));
        BlockHitResult block = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        Box area = player.getBoundingBox().stretch(look.multiply(reach)).expand(1.0);
        EntityHitResult hit = ProjectileUtil.raycast(player, eye, end, area,
                entity -> entity instanceof LivingEntity living && isTarget(player, living),
                eye.squaredDistanceTo(end));
        play(player, ModSounds.MOP_THRUST, 0.8f + 0.4f * charge, 1.2f - 0.2f * charge);
        toOthers(player, MopAnimation.THRUST, charge);
        Vec3d tip = hit != null ? hit.getPos() : end;
        // Soap droplets fly along the jab.
        for (int i = 1; i <= 6; i++) {
            Vec3d at = eye.lerp(tip, i / 6.0).add(0.0, -0.2, 0.0);
            world.spawnParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.1);
        }
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target)) {
            return;
        }
        float damage = (float) (baseDamage(player, mop)
                * MathHelper.lerp(charge, config.thrustDamage(), config.thrustFullDamage()));
        boolean crit = player.getRandom().nextDouble() < config.critChance();
        if (crit) {
            damage *= (float) (1.0 + config.critBonusDamage());
        }
        if (target.damage(attack(player), damage)) {
            knockAway(target, player.getPos(), 0.5 + 0.9 * charge);
            burst(world, hit.getPos(), MopFury.bubbles(player, 10 + Math.round(12 * charge)), 0.2);
            play(player, ModSounds.MOP_HIT, 1.0f, 0.9f);
            if (crit) {
                critical(player, target);
            }
            BubbleMopItem.wear(mop, player, 1);
            toAll(player, MopAnimation.HIT, charge >= 1.0f ? 1.0f : 0.0f);
        }
    }

    /** The Soap Strike on release: a lunge that launches the charged bubble. */
    private static void strike(ServerPlayerEntity player, ItemStack mop, float charge) {
        MopConfig config = MopConfig.get();
        Vec3d look = player.getRotationVec(1.0f);
        double size = player.getAttributeValue(ModAttributes.BUBBLE_SIZE);
        float damage = (float) (baseDamage(player, mop)
                * MathHelper.lerp(charge, config.strikeDamage(), config.strikeFullDamage()));
        float radius = (float) (MathHelper.lerp(charge, config.strikeRadius(), config.strikeFullRadius()) * size);
        SoapStrikeEntity bubble = new SoapStrikeEntity(player.getWorld(), player, charge, damage, radius,
                (float) player.getAttributeValue(ModAttributes.BUBBLE_SHIMMER));
        Vec3d start = player.getEyePos().add(look.multiply(1.6)).add(0.0, -0.2, 0.0);
        bubble.setPosition(start.x, start.y - bubble.getHeight() / 2.0, start.z);
        bubble.setVelocity(look.multiply(0.9 + 0.5 * charge));
        player.getWorld().spawnEntity(bubble);
        player.addVelocity(look.x * (0.3 + 0.4 * charge), 0.05, look.z * (0.3 + 0.4 * charge));
        player.velocityModified = true;
        play(player, ModSounds.MOP_STRIKE, 0.8f + 0.4f * charge, 1.1f - 0.2f * charge);
        BubbleMopItem.wear(mop, player, 3);
        toOthers(player, MopAnimation.STRIKE, charge);
    }

    private static void onServerTick(MinecraftServer server) {
        int now = server.getTicks();
        STATES.keySet().removeIf(id -> server.getPlayerManager().getPlayer(id) == null);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            State state = STATES.get(player.getUuid());
            boolean holding = player.getMainHandStack().isOf(ModItems.BUBBLE_MOP);
            if (state == null) {
                setSlowdown(player, false);
                continue;
            }
            if (!holding) {
                if (state.charging != null) {
                    state.charging = null;
                    toOthers(player, MopAnimation.CANCEL, 0.0f);
                }
                state.sweepTick = -1;
                state.slamPending = false;
            }
            setSlowdown(player, state.charging != null);
            if (state.charging == MopAction.STRIKE_START && (now - state.chargeStart) % CHARGE_SOUND_INTERVAL == 0) {
                float charge = chargeOf(player, state, now, 0, MopConfig.get().strikeFullChargeTicks());
                play(player, ModSounds.MOP_CHARGE, 0.4f + 0.5f * charge, 0.8f + 0.8f * charge);
            }
            if (state.sweepTick >= 0) {
                tickSweep(player, state);
            }
            if (state.slamPending) {
                player.fallDistance = 0.0f;
                if (player.isOnGround()) {
                    state.slamPending = false;
                    state.slamReadyAt = now + MopConfig.get().slamCooldownTicks();
                    slamImpact(player);
                } else if (now - state.slamStart > SLAM_TIMEOUT_TICKS) {
                    state.slamPending = false;
                    toAll(player, MopAnimation.CANCEL, 0.0f);
                }
            }
        }
    }

    private static void tickSweep(ServerPlayerEntity player, State state) {
        MopConfig config = MopConfig.get();
        ServerWorld world = player.getServerWorld();
        int length = config.sweepTicks();
        state.sweepTick++;
        double radius = config.sweepRadius() * player.getAttributeValue(ModAttributes.BUBBLE_SIZE);
        // A whirl of bubbles around the player.
        double angle = state.sweepTick * MathHelper.TAU / (length / 2.0);
        for (int i = 0; i < 3; i++) {
            double a = angle + i * MathHelper.TAU / 3.0;
            world.spawnParticles(ModParticles.SOAP_BUBBLE, player.getX() + Math.cos(a) * radius * 0.8,
                    player.getY() + 1.0, player.getZ() + Math.sin(a) * radius * 0.8, 3, 0.2, 0.2, 0.2, 0.05);
        }
        int passEvery = Math.max(1, length / SWEEP_PASSES);
        boolean finisher = state.sweepTick >= length;
        if (state.sweepTick % passEvery != 0 && !finisher) {
            return;
        }
        ItemStack mop = player.getMainHandStack();
        float damage = (float) (baseDamage(player, mop)
                * (finisher ? config.sweepFinisherDamage() : config.sweepDamage()));
        for (LivingEntity target : targetsAround(player, player.getPos(), radius)) {
            target.timeUntilRegen = 0;
            if (target.damage(attack(player), damage)) {
                knockAway(target, player.getPos(), finisher ? 1.2 : 0.4);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, finisher ? 40 : 30,
                        finisher ? 1 : 0), player);
            }
        }
        play(player, finisher ? ModSounds.MOP_SWING_FAST : ModSounds.MOP_SWING, 1.0f, finisher ? 0.8f : 1.2f);
        if (finisher) {
            state.sweepTick = -1;
            burst(world, player.getPos().add(0.0, 1.0, 0.0), MopFury.bubbles(player, 30), 0.35);
        }
    }

    private static void slamImpact(ServerPlayerEntity player) {
        MopConfig config = MopConfig.get();
        ServerWorld world = player.getServerWorld();
        ItemStack mop = player.getMainHandStack();
        Vec3d center = player.getPos().add(horizontalLook(player).multiply(1.2));
        float fury = MopFury.of(player);
        double radius = config.slamRadius() * player.getAttributeValue(ModAttributes.BUBBLE_SIZE)
                * (1.0f + MopFury.SLAM_RADIUS_PER_FURY * fury);
        float damage = (float) (baseDamage(player, mop) * config.slamDamage()
                * (1.0f + MopFury.SLAM_DAMAGE_PER_FURY * fury));
        for (LivingEntity target : targetsAround(player, center, radius)) {
            if (target.damage(attack(player), damage)) {
                knockAway(target, center, 0.9 + 0.4 * fury);
                target.addVelocity(0.0, 0.35 + 0.35 * fury, 0.0);
                target.velocityModified = true;
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40 + Math.round(30 * fury),
                        1), player);
            }
        }
        // A ring of bubbles running out over the ground; with fury a second, wider ring and a fountain.
        int ring = MopFury.bubbles(player, 24);
        for (int i = 0; i < ring; i++) {
            double a = i * MathHelper.TAU / ring;
            double x = Math.cos(a);
            double z = Math.sin(a);
            world.spawnParticles(ModParticles.SOAP_BUBBLE, center.x + x * 0.5, center.y + 0.15, center.z + z * 0.5,
                    0, x, 0.05, z, 0.35 + 0.2 * fury);
            world.spawnParticles(ParticleTypes.SPLASH, center.x + x * radius * 0.6, center.y + 0.1,
                    center.z + z * radius * 0.6, 2, 0.1, 0.0, 0.1, 0.1);
        }
        if (fury > 0.0f) {
            int fountain = Math.round(30 * fury);
            world.spawnParticles(ModParticles.SOAP_BUBBLE, center.x, center.y + 0.3, center.z, fountain,
                    0.3, 0.6 * fury, 0.3, 0.25);
            world.spawnParticles(ParticleTypes.SPLASH, center.x, center.y + 0.2, center.z, Math.round(40 * fury),
                    radius * 0.4, 0.1, radius * 0.4, 0.3);
            // The shockwave bounces the player back up.
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x, 0.25 + 0.45 * fury, velocity.z);
            player.velocityModified = true;
        }
        play(player, ModSounds.MOP_SLAM, 1.0f + 0.4f * fury, 0.9f - 0.15f * fury);
        BubbleMopItem.wear(mop, player, 2);
        toAll(player, MopAnimation.SLAM_IMPACT, 1.0f);
    }

    private static void critical(ServerPlayerEntity player, LivingEntity target) {
        ServerWorld world = player.getServerWorld();
        Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
        world.spawnParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 14, 0.3, 0.3, 0.3, 0.3);
        world.spawnParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.08);
        burst(world, at, MopFury.bubbles(player, 16), 0.3);
        knockAway(target, player.getPos(), 0.5);
        play(player, ModSounds.MOP_CRIT, 1.0f, 1.0f);
        toAll(player, MopAnimation.CRIT, 1.0f);
    }

    /** Living creatures near a point the player may hit with the mop. */
    static List<LivingEntity> targetsAround(PlayerEntity player, Vec3d center, double radius) {
        Box box = new Box(center, center).expand(radius, 1.5, radius);
        return player.getWorld().getEntitiesByClass(LivingEntity.class, box, living -> isTarget(player, living)
                && living.squaredDistanceTo(center.x, living.getY(), center.z) <= radius * radius);
    }

    /** Whether the mop may hurt this creature: not the player, their team, their pets or their minions. */
    static boolean isTarget(PlayerEntity player, LivingEntity living) {
        if (living == player || !living.isAlive() || living.isSpectator() || !living.isAttackable()
                || player.isTeammate(living) || living instanceof ArmorStandEntity) {
            return false;
        }
        if (living instanceof MinionEntity minion && minion.isOwnedBy(player)) {
            return false;
        }
        return !(living instanceof TameableEntity pet && pet.isOwner(player));
    }

    private static DamageSource attack(PlayerEntity player) {
        return player.getDamageSources().playerAttack(player);
    }

    /** Pushes the creature away from a point. */
    static void knockAway(LivingEntity target, Vec3d from, double strength) {
        double dx = from.x - target.getX();
        double dz = from.z - target.getZ();
        if (dx * dx + dz * dz < 1.0E-6) {
            dx = 0.01;
        }
        target.takeKnockback(strength, dx, dz);
    }

    private static Vec3d horizontalLook(PlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0f).multiply(1.0, 0.0, 1.0);
        return look.lengthSquared() < 1.0E-6 ? new Vec3d(0.0, 0.0, 1.0) : look.normalize();
    }

    /** A spray of soap bubbles. */
    static void burst(ServerWorld world, Vec3d at, int count, double speed) {
        world.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, count, 0.2, 0.2, 0.2, speed);
    }

    private static void setSlowdown(PlayerEntity player, boolean slowed) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean has = speed.getModifier(CHARGE_SLOWDOWN_ID) != null;
        if (slowed && !has) {
            speed.addTemporaryModifier(new EntityAttributeModifier(CHARGE_SLOWDOWN_ID,
                    MopConfig.get().chargeMoveSpeed() - 1.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!slowed && has) {
            speed.removeModifier(CHARGE_SLOWDOWN_ID);
        }
    }

    private static void play(PlayerEntity player, SoundEvent sound, float volume, float pitch) {
        float variation = 0.9f + player.getRandom().nextFloat() * 0.2f;
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundCategory.PLAYERS,
                volume, pitch * variation);
    }

    private static void toOthers(ServerPlayerEntity player, MopAnimation animation, float power) {
        MopAnimationPayload payload = new MopAnimationPayload(player.getId(), animation.ordinal(), power);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    private static void toAll(ServerPlayerEntity player, MopAnimation animation, float power) {
        toOthers(player, animation, power);
        ServerPlayNetworking.send(player, new MopAnimationPayload(player.getId(), animation.ordinal(), power));
    }

    private static void sendCooldowns(ServerPlayerEntity player, State state, int now) {
        MopConfig config = MopConfig.get();
        ServerPlayNetworking.send(player, new MopCooldownPayload(
                Math.max(0, state.sweepReadyAt - now), config.sweepCooldownTicks(),
                Math.max(0, state.strikeReadyAt - now), config.strikeCooldownTicks()));
    }
}
