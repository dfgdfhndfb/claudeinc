package com.example.bubblegun.ranger;

import com.example.bubblegun.warrior.DualFormMastery;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ranger.ability.AbilityState;
import com.example.bubblegun.ranger.ability.RangerAbilities;
import com.example.bubblegun.ranger.ability.RangerAbility;
import com.example.bubblegun.ranger.armor.RangerArmorTier;
import com.example.bubblegun.ranger.armor.RangerSetBonus;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.AmmoSelector;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FireController;
import com.example.bubblegun.ranger.core.ProjectileTraits;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerAction;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.RangerFireMode;
import com.example.bubblegun.ranger.core.RangerLimits;
import com.example.bubblegun.ranger.core.RangerStats;
import com.example.bubblegun.ranger.core.RangerWeaponSpec;
import com.example.bubblegun.ranger.core.ShotPlan;
import com.example.bubblegun.ranger.core.SpecialKind;
import com.example.bubblegun.ranger.core.SplitBudget;
import com.example.bubblegun.ranger.core.SpreadModel;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import com.example.bubblegun.ranger.special.SpecialAttacks;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The ranger's combat, run on the server. Each player holding a ranger weapon has a {@link FireController}; the
 * client only reports what the player does ({@link RangerAction}), and the server fires on its own clock: a lost or
 * repeated message can never spawn a projectile. Every shot spends a round from the inventory (unless ammunition
 * efficiency saves it), wears the weapon, is planned by {@link ShotPlan}, changed by the weapon's mechanic
 * ({@link RangerAbility}) and spawned as {@link RangerProjectileEntity}s. The shooter is sent their own state
 * ({@link RangerStatePayload}) when it changes; players around are sent the weapon's events.
 *
 * <p>State is kept per player UUID and dropped when they leave; it starts afresh on death, respawn and change of
 * world, when their critters and fields are popped too. Inputs are rate-limited, and every action is checked
 * against the weapon actually held.
 */
public final class RangerCombat {

    /** Rounds counted for players in creative mode, who need none. */
    private static final int CREATIVE_RESERVE = 9999;
    /** The shooter's state is re-sent at least this often while they hold a ranger weapon, ticks. */
    private static final int STATE_REFRESH_TICKS = 20;
    /** Running countdowns (reload, special) alone are re-sent this often; the client counts down between. */
    private static final int COUNTDOWN_REFRESH_TICKS = 10;
    /** A player moving more than this per tick counts as moving for the spread, blocks. */
    private static final double MOVING_THRESHOLD = 0.05;
    private static final double MUZZLE_FORWARD = 0.2;
    private static final double MUZZLE_DROP = 0.1;
    private static final double BARREL_SIDE = 0.18;
    private static final double AIM_RANGE = 40.0;
    private static final double AIM_FALLBACK = 24.0;
    private static final Identifier AIM_SLOW_ID = Identifier.of(BubbleGunMod.MOD_ID, "ranger.aim_slow");
    /** The final set's own bubbles: one every this many ticks while its wearer fights. */
    private static final int SET_BUBBLE_TICKS = 100;
    /** The wearer counts as fighting this long after their last shot, ticks. */
    private static final int SET_BUBBLE_FIGHT_TICKS = 40;
    private static final double SET_BUBBLE_RANGE = 16.0;
    private static final float SET_BUBBLE_DAMAGE = 0.5f;
    private static final double SET_BUBBLE_SPEED = 1.0;
    private static final int SET_BUBBLE_LIFETIME = 40;
    /** With no target around, the set looks again after this long, ticks. */
    private static final int SET_BUBBLE_RETRY_TICKS = 10;
    private static final int PRUNE_TICKS = 200;

    private static final Map<UUID, State> STATES = new HashMap<>();

    private RangerCombat() {
    }

    /** One player's ranger state. */
    private static final class State {
        @Nullable
        RangerWeaponItem weapon;
        int slot = -1;
        @Nullable
        FireController controller;
        AbilityState ability = new AbilityState();
        boolean aiming;
        @Nullable
        RangerStatePayload lastSent;
        long actionTick = -1;
        int actionsThisTick;
        long secondStart = -1;
        int actionsThisSecond;
        long lastShotTick = Long.MIN_VALUE / 2;
        long nextSetBubbleTick;
        @Nullable
        Vec3d lastPos;
        boolean moving;
        boolean wasAlive = true;
        /** What each weapon carried when it was last put away, by weapon id (at most one entry per weapon). */
        final Map<String, WeaponMemory> memory = new HashMap<>();
        /** Fall damage is cancelled until this tick or until landing (after a harpoon pull). */
        long fallSafeUntil = Long.MIN_VALUE;
    }

    /**
     * What a weapon carried when it was put away, in absolute server ticks, so switching slots or weapons never
     * skips a wait.
     *
     * @param readyAt        tick from which it may fire again
     * @param specialReadyAt tick from which its special attack is ready
     * @param specialTotal   its special attack's full cooldown
     * @param jammed         whether it was jammed
     */
    private record WeaponMemory(long readyAt, long specialReadyAt, int specialTotal, boolean jammed) {
    }

    /** What the player has to fire right now. */
    private record Ammo(@Nullable AmmoKind kind, int reserve, Map<AmmoKind, Integer> counts, boolean infinite) {
    }

    /** Starts the per-tick work and the cleanups. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(RangerCombat::onServerTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            STATES.remove(handler.player.getUuid());
            RangerSummons.discardAll(handler.player.getUuid());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> reset(newPlayer));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                reset(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            STATES.clear();
            RangerSummons.clear();
        });
    }

    /** Forgets a player's weapon state and pops their critters and fields (death, respawn, new world). */
    private static void reset(ServerPlayerEntity player) {
        State state = STATES.get(player.getUuid());
        if (state != null) {
            remember(state, clock(player));
            state.weapon = null;
            state.controller = null;
            state.slot = -1;
            state.ability = new AbilityState();
            state.aiming = false;
            state.lastSent = null;
            state.lastPos = null;
        }
        RangerSummons.discardAll(player.getUuid());
        RangerModifiers.set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, AIM_SLOW_ID, 0.0,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** The combat clock: the server's tick count (not the player's age, which starts over on respawn). */
    private static long clock(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        return server == null ? 0L : server.getTicks();
    }

    private static RandomGenerator random(ServerPlayerEntity player) {
        return player.getRandom()::nextLong;
    }

    /** The ranger weapon the player may use right now, or {@code null}. */
    @Nullable
    private static RangerWeaponItem usable(ServerPlayerEntity player) {
        return player.isAlive() && !player.isSpectator() ? RangerWeaponItem.held(player) : null;
    }

    // ------------------------------------------------------------------------------------------------- Inputs.

    /**
     * Handles a player's input. Ignored past the rate limits, without a ranger weapon in the main hand, or while
     * dead or spectating.
     *
     * @param value for {@link RangerAction#TRIGGER_RELEASE}: how long the client saw the trigger held, ticks
     */
    public static void handle(ServerPlayerEntity player, RangerAction action, int value) {
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        long now = clock(player);
        if (!withinRateLimit(state, now)) {
            return;
        }
        RangerWeaponItem weapon = usable(player);
        if (weapon == null) {
            state.aiming = false;
            return;
        }
        if (weapon != state.weapon || player.getInventory().selectedSlot != state.slot || state.controller == null) {
            draw(player, state, weapon);
        }
        FireController controller = state.controller;
        RangerWeaponSpec spec = weapon.spec();
        ItemStack stack = player.getMainHandStack();
        Ammo ammo = ammo(player, spec, stack);
        RangerStats stats = RangerAttributes.of(player);
        RandomGenerator random = random(player);
        List<FireController.Output> out = new ArrayList<>();
        switch (action) {
            case TRIGGER_PRESS -> controller.press(random, out);
            case TRIGGER_RELEASE -> controller.release(value, random, out);
            case AIM_START -> state.aiming = true;
            case AIM_END -> state.aiming = false;
            case RELOAD -> controller.reload(ammo.reserve(), stats, out);
            case CYCLE_MODE -> controller.cycleMode(out);
            case CYCLE_AMMO -> cycleAmmo(player, state, weapon, stack, ammo);
            case INSPECT -> {
                if (!controller.charging() && !controller.reloading()) {
                    RangerNetworking.event(player, weapon, RangerEvent.INSPECT, 1.0f, 0);
                }
            }
            case SPECIAL -> {
                if (SpecialKind.forWeapon(spec.id()).orElse(null) == SpecialKind.GATE_OF_BUBBLES
                        && player.isSneaking()) {
                    SpecialAttacks.cycleGateMode(player, stack);
                    break;
                }
                if (spec.specialAtFullCharge() && !controller.fullyCharged()) {
                    // The special spends the drawn arrow: without a full draw nothing happens but a hint.
                    player.sendMessage(Text.translatable("ranger.bubblegun.special_needs_full_draw")
                            .formatted(Formatting.AQUA), true);
                    break;
                }
                RangerAbility ability = RangerAbilities.of(spec.id());
                boolean ammoReady = !ability.specialNeedsAmmo() || ammo.kind() != null;
                if (spec.hasSpecial() && ammoReady && ability.canUseSpecial(state.ability, now)
                        && !SpecialAttacks.running(player)) {
                    state.ability.recordSpecialDraw(controller.charging() ? controller.charge() : 0.0f);
                    RangerArmorTier set = RangerSetBonus.fullSet(player);
                    controller.trySpecial(set != null ? set.specialCooldownScale() : 1.0f, out);
                }
            }
        }
        process(player, state, weapon, ammo, stats, out, now);
        sync(player, state, false, now);
    }

    private static boolean withinRateLimit(State state, long now) {
        if (state.actionTick != now) {
            state.actionTick = now;
            state.actionsThisTick = 0;
        }
        if (now - state.secondStart >= 20 || state.secondStart < 0) {
            state.secondStart = now;
            state.actionsThisSecond = 0;
        }
        state.actionsThisTick++;
        state.actionsThisSecond++;
        return state.actionsThisTick <= RangerLimits.MAX_ACTIONS_PER_TICK
                && state.actionsThisSecond <= RangerLimits.MAX_ACTIONS_PER_SECOND;
    }

    private static void cycleAmmo(ServerPlayerEntity player, State state, RangerWeaponItem weapon, ItemStack stack,
                                  Ammo ammo) {
        RangerWeaponSpec spec = weapon.spec();
        if (!spec.ammoPolicy().acceptsSpecial()) {
            return;
        }
        AmmoKind current = RangerWeaponItem.selectedAmmo(stack);
        AmmoKind next = AmmoSelector.next(spec, current != null ? current : ammo.kind(),
                kind -> ammo.counts().getOrDefault(kind, 0), ammo.infinite());
        if (next != current) {
            stack.set(RangerComponents.AMMO, next.id());
            RangerNetworking.event(player, weapon, RangerEvent.AMMO_SWITCH, 1.0f, next.ordinal());
            state.lastSent = null;
        }
    }

    // ------------------------------------------------------------------------------------------------- Ticking.

    private static void onServerTick(MinecraftServer server) {
        long now = server.getTicks();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            RangerWeaponItem weapon = usable(player);
            State state = weapon != null ? STATES.computeIfAbsent(player.getUuid(), id -> new State())
                    : STATES.get(player.getUuid());
            if (state == null) {
                continue;
            }
            if (!player.isAlive() && state.wasAlive) {
                reset(player);
            }
            state.wasAlive = player.isAlive();
            keepFallSafe(player, state, now);
            if (weapon == null) {
                if (state.weapon != null) {
                    putAway(player, state);
                }
                continue;
            }
            if (weapon != state.weapon || player.getInventory().selectedSlot != state.slot
                    || state.controller == null) {
                draw(player, state, weapon);
            }
            tickWeapon(player, state, weapon, now);
        }
        if (now % PRUNE_TICKS == 0) {
            RangerSummons.prune(now);
        }
    }

    private static void tickWeapon(ServerPlayerEntity player, State state, RangerWeaponItem weapon, long now) {
        FireController controller = state.controller;
        if (controller == null) {
            return;
        }
        RangerWeaponSpec spec = weapon.spec();
        Vec3d pos = player.getPos();
        state.moving = state.lastPos != null && pos.subtract(state.lastPos).horizontalLengthSquared()
                > MOVING_THRESHOLD * MOVING_THRESHOLD;
        state.lastPos = pos;
        Ammo ammo = ammo(player, spec, player.getMainHandStack());
        RangerStats stats = RangerAttributes.of(player);
        List<FireController.Output> out = new ArrayList<>();
        controller.tick(ammo.reserve(), stats, random(player), out);
        state.ability.tick(now);
        process(player, state, weapon, ammo, stats, out, now);
        boolean slowed = state.aiming || controller.charging();
        RangerModifiers.set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, AIM_SLOW_ID,
                slowed ? spec.aimMoveSpeed() - 1.0 : 0.0, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setBubbles(player, state, spec, stats, now);
        sync(player, state, now % STATE_REFRESH_TICKS == 0, now);
    }

    /**
     * The weapon was just drawn (or the player switched to another slot): a fresh controller from the stack, with
     * the waits, special cooldown and jam the weapon was put away with.
     */
    private static void draw(ServerPlayerEntity player, State state, RangerWeaponItem weapon) {
        long now = clock(player);
        remember(state, now);
        if (state.weapon != null && state.weapon != weapon) {
            RangerNetworking.event(player, state.weapon, RangerEvent.UNEQUIP, 1.0f, 0);
        }
        ItemStack stack = player.getMainHandStack();
        state.weapon = weapon;
        state.slot = player.getInventory().selectedSlot;
        state.controller = new FireController(weapon.spec(), RangerWeaponItem.magazine(stack),
                RangerWeaponItem.modeIndex(stack));
        WeaponMemory memory = state.memory.get(weapon.spec().id());
        if (memory != null) {
            state.controller.restore(ticksUntil(memory.readyAt(), now), ticksUntil(memory.specialReadyAt(), now),
                    memory.specialTotal(), memory.jammed());
        }
        state.ability = new AbilityState();
        state.aiming = false;
        state.lastSent = null;
        RangerNetworking.event(player, weapon, RangerEvent.EQUIP, 1.0f, 0);
    }

    /** Remembers what the weapon in hand carries, before it is put away or replaced. */
    private static void remember(State state, long now) {
        FireController controller = state.controller;
        if (state.weapon == null || controller == null) {
            return;
        }
        state.memory.put(state.weapon.spec().id(), new WeaponMemory(now + controller.cooldownLeft(),
                now + controller.specialLeft(), controller.specialTotal(), controller.jammed()));
    }

    private static int ticksUntil(long tick, long now) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, tick - now));
    }

    private static void putAway(ServerPlayerEntity player, State state) {
        remember(state, clock(player));
        if (state.weapon != null) {
            RangerNetworking.event(player, state.weapon, RangerEvent.UNEQUIP, 1.0f, 0);
        }
        state.weapon = null;
        state.controller = null;
        state.slot = -1;
        state.aiming = false;
        state.ability = new AbilityState();
        RangerModifiers.set(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, AIM_SLOW_ID, 0.0,
                EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        state.lastSent = RangerStatePayload.EMPTY;
        RangerNetworking.state(player, RangerStatePayload.EMPTY);
    }

    private static Ammo ammo(ServerPlayerEntity player, RangerWeaponSpec spec, ItemStack stack) {
        boolean infinite = RangerAmmo.infinite(player);
        Map<AmmoKind, Integer> counts = RangerAmmo.counts(player);
        AmmoKind kind = AmmoSelector.effective(spec, RangerWeaponItem.selectedAmmo(stack),
                k -> counts.getOrDefault(k, 0), infinite);
        int reserve = kind == null ? 0 : infinite ? CREATIVE_RESERVE : counts.getOrDefault(kind, 0);
        return new Ammo(kind, reserve, counts, infinite);
    }

    // --------------------------------------------------------------------------------------- What happened.

    private static void process(ServerPlayerEntity player, State state, RangerWeaponItem weapon, Ammo ammo,
                                RangerStats stats, List<FireController.Output> out, long now) {
        FireController controller = state.controller;
        if (controller == null || out.isEmpty()) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        for (FireController.Output output : out) {
            RangerEvent event = output.event();
            if (output.isShot()) {
                shoot(player, state, weapon, ammo, stats, output, now);
                if (player.getMainHandStack().isEmpty()) {
                    // The shot wore the weapon out.
                    return;
                }
                continue;
            }
            if (event == RangerEvent.MODE_SWITCH) {
                stack.set(RangerComponents.FIRE_MODE, output.variant());
            } else if (event == RangerEvent.SPECIAL) {
                RangerAbilities.of(weapon.spec().id()).special(new RangerAbility.ShotContext(player,
                        player.getServerWorld(), weapon.spec(), state.ability,
                        ammo.kind() != null ? ammo.kind() : AmmoKind.base(weapon.spec().category()),
                        controller.shotsFired(), now));
            }
            RangerNetworking.event(player, weapon, event, output.power(), output.variant());
        }
        if (!weapon.spec().directFeed() && RangerWeaponItem.magazine(stack) != controller.magazine()) {
            stack.set(RangerComponents.MAGAZINE, controller.magazine());
        }
    }

    private static void shoot(ServerPlayerEntity player, State state, RangerWeaponItem weapon, Ammo ammo,
                              RangerStats stats, FireController.Output output, long now) {
        FireController controller = state.controller;
        RangerWeaponSpec spec = weapon.spec();
        RandomGenerator random = random(player);
        AmmoKind kind = ammo.kind();
        if (controller == null || kind == null || !RangerAmmo.spend(player, kind, stats.ammoEfficiency(), random)) {
            if (controller != null) {
                controller.roundMissing();
            }
            RangerNetworking.event(player, weapon, RangerEvent.EMPTY, 1.0f, 0);
            return;
        }
        boolean charged = output.event() == RangerEvent.FIRE_CHARGED;
        ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, controller.mode(), kind, output.power(), charged,
                controller.shotsFired(), output.variant(), stats, state.aiming, state.moving, !player.isOnGround(),
                controller.bloom()), random);
        RangerAbility.ShotContext context = new RangerAbility.ShotContext(player, player.getServerWorld(), spec,
                state.ability, kind, controller.shotsFired(), now);
        RangerAbility ability = RangerAbilities.of(spec.id());
        List<ShotPlan.Projectile> projectiles = ability.beforeShot(context, plan.projectiles());
        ShotPlan fired = new ShotPlan(List.copyOf(projectiles), plan.ammo(), plan.charged(), plan.fullCharge(),
                plan.power());
        spawn(player, spec, fired, 1.0f);
        DualFormMastery.award(player, spec.id(), DualFormMastery.Form.RANGED,
                Math.max(1, fired.projectiles().size()));
        ability.afterShot(context, fired);
        state.lastShotTick = now;
        player.getMainHandStack().damage(1, player, EquipmentSlot.MAINHAND);
        RangerNetworking.event(player, weapon, output.event(), output.power(), output.variant());
    }

    /** Spawns a planned shot's projectiles from the player's eyes. */
    private static void spawn(ServerPlayerEntity player, RangerWeaponSpec spec, ShotPlan plan, float speedScale) {
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d look = player.getRotationVec(1.0f);
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        right = right.lengthSquared() < 1.0e-6 ? Vec3d.ZERO : right.normalize();
        Vec3d aimPoint = needsAimPoint(plan) ? aimPoint(player, eye, look) : null;
        SplitBudget budget = plan.newBudget();
        for (ShotPlan.Projectile projectile : plan.projectiles()) {
            Vec3d from = eye.add(look.multiply(MUZZLE_FORWARD)).add(0.0, -MUZZLE_DROP, 0.0)
                    .add(right.multiply(BARREL_SIDE * projectile.side()));
            Vec3d direction = Vec3d.fromPolar(player.getPitch() - projectile.pitch(),
                    player.getYaw() + projectile.yaw());
            RangerProjectileEntity.launch(world, player, from, direction.multiply(projectile.speed() * speedScale),
                    new RangerProjectileEntity.Launch(spec.id(), plan.ammo(), projectile.damage(),
                            projectile.gravity(), projectile.traits(), projectile.visual(), projectile.scale(),
                            projectile.lifetimeTicks(), spec.knockback(), plan.power(), budget, 0), aimPoint);
        }
    }

    private static boolean needsAimPoint(ShotPlan plan) {
        return plan.projectiles().stream().anyMatch(projectile -> projectile.traits().converge());
    }

    /** What the player aims at: the creature or wall under the crosshair, or a point some way off. */
    private static Vec3d aimPoint(ServerPlayerEntity player, Vec3d eye, Vec3d look) {
        Vec3d end = eye.add(look.multiply(AIM_RANGE));
        HitResult block = player.getWorld().raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        Box area = player.getBoundingBox().stretch(look.multiply(AIM_RANGE)).expand(1.0);
        EntityHitResult entity = ProjectileUtil.raycast(player, eye, end, area,
                candidate -> RangerHits.canHurt(player, candidate), eye.squaredDistanceTo(end));
        if (entity != null) {
            return entity.getPos();
        }
        return block.getType() != HitResult.Type.MISS ? end : eye.add(look.multiply(AIM_FALLBACK));
    }

    /**
     * The round a special attack spends: the weapon's fully charged shot (in its charged mode if it has one) as
     * planned for this shooter, its first projectile standing for all.
     *
     * @param base       the shot's first projectile (damage, look, traits)
     * @param plan       the whole planned shot
     * @param ammo       the ammunition spent
     * @param charged    whether the weapon has a charged mode (the shot is its charged shot)
     */
    public record SpecialRound(ShotPlan.Projectile base, ShotPlan plan, AmmoKind ammo, boolean charged) {
    }

    /**
     * Spends one round for a special attack and plans the weapon's fully charged shot with it; wears the weapon by
     * one. Null (and nothing spent) if there is no round or the weapon plans no projectile.
     */
    @Nullable
    public static SpecialRound spendSpecialRound(RangerAbility.ShotContext context) {
        ServerPlayerEntity player = context.player();
        RangerWeaponSpec spec = context.spec();
        RangerStats stats = RangerAttributes.of(player);
        RandomGenerator random = random(player);
        Ammo ammo = ammo(player, spec, player.getMainHandStack());
        AmmoKind kind = ammo.kind();
        if (kind == null) {
            return null;
        }
        boolean charged = spec.hasMode(RangerFireMode.CHARGED);
        RangerFireMode mode = charged ? RangerFireMode.CHARGED : spec.mode(0);
        ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, mode, kind, 1.0f, charged, context.shotIndex(), 0,
                stats, true, false, false, 0.0f), random);
        if (plan.projectiles().isEmpty() || !RangerAmmo.spend(player, kind, stats.ammoEfficiency(), random)) {
            return null;
        }
        player.getMainHandStack().damage(1, player, EquipmentSlot.MAINHAND);
        return new SpecialRound(plan.projectiles().get(0), plan, kind, charged);
    }

    /**
     * A special attack's shot: the weapon's fully charged shot (in its charged mode if it has one), at once, as a
     * fan of {@code count} {@code fanDegrees} wide, with {@code extra} traits and {@code speedScale} times the
     * speed. Spends one round.
     *
     * @return whether it was fired (false: no round left)
     */
    public static boolean fireSpecialShot(RangerAbility.ShotContext context, ProjectileTraits extra, int count,
                                          float fanDegrees, float speedScale) {
        SpecialRound round = spendSpecialRound(context);
        if (round == null) {
            return false;
        }
        ShotPlan.Projectile base = round.base();
        int safeCount = Math.max(1, Math.min(RangerLimits.MAX_PROJECTILES_PER_SHOT, count));
        List<ShotPlan.Projectile> fan = new ArrayList<>(safeCount);
        for (int i = 0; i < safeCount; i++) {
            fan.add(new ShotPlan.Projectile(base.yaw() + SpreadModel.fanOffset(i, safeCount, fanDegrees),
                    base.pitch(), base.speed(), base.damage(), base.gravity(), base.traits().merge(extra),
                    base.visual(), base.scale(), base.lifetimeTicks(), 0, 0));
        }
        spawn(context.player(), context.spec(), new ShotPlan(List.copyOf(fan), round.ammo(), round.charged(),
                round.plan().fullCharge(), 1.0f), speedScale);
        return true;
    }

    /**
     * Fires a weapon's fully charged shot (or its plain one, if it does not charge) as if its holder had, for the
     * effects showcase: nothing is spent or worn, and every client, the shooter's too, is told of the shot so it
     * plays its muzzle and release.
     */
    public static void demoShot(ServerPlayerEntity player, RangerWeaponItem weapon, AmmoKind ammo) {
        RangerWeaponSpec spec = weapon.spec();
        boolean charged = spec.hasMode(RangerFireMode.CHARGED) || spec.chargeTicks() > 0;
        RangerFireMode mode = spec.hasMode(RangerFireMode.CHARGED) ? RangerFireMode.CHARGED : spec.mode(0);
        ShotPlan plan = ShotPlan.plan(new ShotPlan.Request(spec, mode, ammo, 1.0f, charged, 1, 0,
                RangerAttributes.of(player), true, false, false, 0.0f), random(player));
        if (plan.projectiles().isEmpty()) {
            return;
        }
        spawn(player, spec, plan, 1.0f);
        RangerNetworking.eventToAll(player, weapon, charged ? RangerEvent.FIRE_CHARGED : RangerEvent.FIRE, 1.0f);
    }

    /** The final ranger set's own homing bubbles while its wearer is fighting. */
    private static void setBubbles(ServerPlayerEntity player, State state, RangerWeaponSpec spec, RangerStats stats,
                                   long now) {
        if (now < state.nextSetBubbleTick || now - state.lastShotTick > SET_BUBBLE_FIGHT_TICKS) {
            return;
        }
        RangerArmorTier set = RangerSetBonus.fullSet(player);
        if (set == null || !set.extraBubbles()) {
            return;
        }
        List<LivingEntity> targets = RangerHits.targets(player.getServerWorld(), player, player.getPos(),
                SET_BUBBLE_RANGE);
        if (targets.isEmpty()) {
            // Nobody to fire at: look again a little later, not every tick.
            state.nextSetBubbleTick = now + SET_BUBBLE_RETRY_TICKS;
            return;
        }
        state.nextSetBubbleTick = now + SET_BUBBLE_TICKS;
        LivingEntity target = targets.get(0);
        Vec3d from = player.getEyePos().add(0.0, 0.4, 0.0);
        Vec3d aim = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0).subtract(from);
        if (aim.lengthSquared() < 1.0e-6) {
            return;
        }
        ProjectileTraits traits = ProjectileTraits.builder().element(Element.RAINBOW)
                .homing(10.0f, (float) SET_BUBBLE_RANGE, 180.0f).build();
        RangerProjectileEntity.launch(player.getServerWorld(), player, from, aim.normalize().multiply(SET_BUBBLE_SPEED),
                new RangerProjectileEntity.Launch(spec.id(), null,
                        spec.damage() * SET_BUBBLE_DAMAGE * stats.rangedDamage(), 0.0f, traits,
                        ProjectileVisual.MINI_BUBBLE, 0.6f, SET_BUBBLE_LIFETIME, 0.05f, 1.0f, SplitBudget.none(), 1),
                null);
    }

    /** Ticks after a harpoon pull during which a landing is soft, at most. */
    private static final int HARPOON_FALL_SAFE_TICKS = 100;
    /** The pull is not over before this many ticks (the player is still on the ground as it starts). */
    private static final int HARPOON_LIFT_OFF_TICKS = 3;

    /**
     * A harpoon pulled the player through the air: until they land (or {@value #HARPOON_FALL_SAFE_TICKS} ticks
     * pass) they take no fall damage.
     */
    public static void protectFromFall(ServerPlayerEntity player) {
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        state.fallSafeUntil = clock(player) + HARPOON_FALL_SAFE_TICKS;
        player.fallDistance = 0.0f;
    }

    private static void keepFallSafe(ServerPlayerEntity player, State state, long now) {
        if (now >= state.fallSafeUntil) {
            return;
        }
        player.fallDistance = 0.0f;
        boolean liftedOff = state.fallSafeUntil - now < HARPOON_FALL_SAFE_TICKS - HARPOON_LIFT_OFF_TICKS;
        if (liftedOff && (player.isOnGround() || player.isTouchingWater())) {
            state.fallSafeUntil = Long.MIN_VALUE;
        }
    }

    /** One of a player's own projectiles struck a creature: the weapon's mechanic hears of it. */
    static void onDirectHit(ServerPlayerEntity owner, String weaponId, LivingEntity target, float damage) {
        State state = STATES.get(owner.getUuid());
        if (state == null || state.weapon == null || !state.weapon.spec().id().equals(weaponId)) {
            return;
        }
        RangerAbilities.of(weaponId).onHit(new RangerAbility.HitContext(owner, owner.getServerWorld(),
                state.weapon.spec(), state.ability, target, damage, clock(owner)));
    }

    // ------------------------------------------------------------------------------------------------- State.

    private static void sync(ServerPlayerEntity player, State state, boolean force, long now) {
        FireController controller = state.controller;
        RangerWeaponItem weapon = state.weapon;
        if (controller == null || weapon == null) {
            return;
        }
        RangerWeaponSpec spec = weapon.spec();
        Ammo ammo = ammo(player, spec, player.getMainHandStack());
        RangerStatePayload payload = new RangerStatePayload(controller.magazine(), controller.magazineSize(),
                ammo.reserve(), ammo.kind() == null ? "" : BubbleGunMod.MOD_ID + ":" + ammo.kind().id(),
                controller.modeIndex(), controller.reloadLeft(), controller.reloadTotal(), controller.specialLeft(),
                controller.specialTotal(),
                RangerAbilities.of(spec.id()).gauge(state.ability, controller.shotsFired(), now),
                controller.jammed());
        boolean countdownDue = now % COUNTDOWN_REFRESH_TICKS == 0 && (payload.reloadLeft() > 0
                || payload.specialLeft() > 0);
        if (force || countdownDue || state.lastSent == null
                || !withoutCountdowns(payload).equals(withoutCountdowns(state.lastSent))) {
            state.lastSent = payload;
            RangerNetworking.state(player, payload);
        }
    }

    /**
     * The state with its countdowns reduced to whether they run: a reload or cooldown ticking down is not worth a
     * message every tick, but its start and end are.
     */
    private static RangerStatePayload withoutCountdowns(RangerStatePayload payload) {
        return new RangerStatePayload(payload.magazine(), payload.magazineSize(), payload.reserve(), payload.ammo(),
                payload.mode(), payload.reloadLeft() > 0 ? 1 : 0, payload.reloadTotal(),
                payload.specialLeft() > 0 ? 1 : 0, payload.specialTotal(), payload.energy(), payload.jammed());
    }
}
