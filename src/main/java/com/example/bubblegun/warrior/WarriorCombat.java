package com.example.bubblegun.warrior;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModAttributes;
import com.example.bubblegun.ModParticles;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.CombatWaves;
import com.example.bubblegun.visual.CritFx;
import com.example.bubblegun.visual.NoticePayload;
import com.example.bubblegun.warrior.WarriorWeaponSpec.MoveTiming;
import com.example.bubblegun.warrior.DualFormMastery;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The warrior's combat system, run on the server. Players send their moves ({@link WarriorAction}); this decides
 * whether they may make them, lands each move at its impact tick through the weapon's {@link WeaponBehavior}, and
 * keeps the shared mechanics:
 *
 * <ul>
 *   <li><b>Combos</b>: each weapon has its own chain of steps; it starts over after a pause.</li>
 *   <li><b>Perfect Timing</b>: an attack started in the last part of the previous move (or just after it) hits
 *       harder and pushes further.</li>
 *   <li><b>Charged attacks</b>: holding the right button charges; letting go releases the charged move.</li>
 *   <li><b>Blocking and parrying</b>: a raised block takes a share of frontal blows off; a blow caught right
 *       after raising it is parried: negated, the attacker staggered, and the next attack becomes a counter.</li>
 *   <li><b>Berserker Momentum</b>: hits build momentum (0..100) that adds damage; it fades out of combat.</li>
 *   <li><b>Weapon Mastery</b> ({@link WarriorMastery}) and <b>Heavy Weapon Impact</b> (camera shake).</li>
 * </ul>
 */
public final class WarriorCombat {

    /** Late inputs are accepted this many ticks early, to forgive network jitter. */
    private static final int INPUT_TOLERANCE_TICKS = 2;
    /** Perfect window: from this share of the previous move's length until a little after it ends. */
    private static final float PERFECT_FROM = 0.6f;
    private static final int PERFECT_GRACE_TICKS = 4;
    private static final float PERFECT_DAMAGE = 0.25f;
    private static final float PERFECT_KNOCKBACK = 0.4f;
    /** A charge below this is let go without an attack. */
    private static final float MIN_CHARGE = 0.2f;
    public static final float MOMENTUM_MAX = 100.0f;
    private static final float MOMENTUM_PER_HIT = 4.0f;
    private static final float MOMENTUM_PER_PERFECT = 8.0f;
    private static final float MOMENTUM_PER_PARRY = 15.0f;
    /** Extra damage per point of momentum. */
    private static final float MOMENTUM_DAMAGE = 0.002f;
    private static final int MOMENTUM_GRACE_TICKS = 60;
    private static final float MOMENTUM_DECAY = 1.0f;
    private static final int STATE_SYNC_TICKS = 5;
    private static final int XP_HIT = 1;
    private static final int XP_PERFECT = 2;
    private static final int XP_PARRY = 3;
    private static final int XP_KILL = 5;
    private static final double BLOCK_FRONT_DOT = 0.25;
    private static final int PARRY_STAGGER_TICKS = 40;
    private static final double PARRY_PUSH = 1.0;
    private static final Identifier SLOWDOWN_ID = Identifier.of(BubbleGunMod.MOD_ID, "warrior.slowdown");
    private static final double CHARGE_SPEED = 0.7;
    private static final double HEAVY_CHARGE_SPEED = 0.45;
    private static final double BLOCK_SPEED = 0.5;
    private static final double SHAKE_RADIUS = 8.0;
    /** Longest hit streak counted, and how long it lasts without a hit. */
    public static final int STREAK_MAX = 20;
    private static final int STREAK_GRACE_TICKS = 60;
    /** How far away a move's focused target may be and still be followed. */
    private static final double FOCUS_RANGE = 24.0;

    private static final Map<UUID, State> STATES = new HashMap<>();

    private WarriorCombat() {
    }

    /** A strike of a move waiting for its tick; {@code strike} 0 is the move's impact, then its follow-ups. */
    private record Pending(int at, WarriorMove move, int strike, float power, boolean perfect,
                           WarriorWeaponItem weapon) {
    }

    /** Combat state of one player. */
    private static final class State {
        int comboStep;
        int moveEnd = -1000;
        int readyAt;
        int perfectFrom = Integer.MAX_VALUE;
        int perfectTo = Integer.MIN_VALUE;
        int chargeStart = -1;
        int blockStart = -1;
        int counterUntil = -1;
        float momentum;
        int lastHitTick = -1000;
        /** Hits landed in a row without a miss (see {@link #STREAK_MAX}). */
        int streak;
        /** The creature a move is set on (a flurry following one target), if any. */
        @Nullable
        UUID focus;
        /** The weapon held last tick, to notice it being drawn. */
        @Nullable
        WarriorWeaponItem lastWeapon;
        final Map<String, Integer> specialReadyAt = new HashMap<>();
        final List<Pending> pending = new ArrayList<>();
    }

    /** Starts the per-tick work. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(WarriorCombat::onServerTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STATES.remove(handler.player.getUuid()));
    }

    /** Handles a player's input. {@code move} is the move the client plays for {@link WarriorAction#ATTACK}. */
    public static void handle(ServerPlayerEntity player, WarriorAction action, WarriorMove move) {
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        if (weapon == null || player.isSpectator()) {
            release(player, state);
            return;
        }
        WarriorWeaponSpec spec = weapon.spec();
        int now = clock(player);
        switch (action) {
            case ATTACK -> attack(player, state, weapon, move, now);
            case CHARGE_START -> {
                if (spec.chargeFullTicks() > 0 && state.blockStart < 0 && state.chargeStart < 0
                        && now >= state.readyAt - INPUT_TOLERANCE_TICKS) {
                    state.chargeStart = now;
                    slow(player, spec.weight() == WarriorWeaponSpec.Weight.HEAVY ? HEAVY_CHARGE_SPEED : CHARGE_SPEED);
                    toOthers(player, WarriorMove.CHARGE, 0.0f);
                    play(player, weapon.sounds().charge(), 0.8f, 1.0f);
                }
            }
            case CHARGE_RELEASE -> {
                if (state.chargeStart >= 0) {
                    float charge = chargeOf(spec, state, now);
                    state.chargeStart = -1;
                    slow(player, 1.0);
                    if (charge >= MIN_CHARGE && spec.has(WarriorMove.CHARGED)) {
                        startMove(player, state, weapon, WarriorMove.CHARGED, charge, false, now);
                    } else {
                        toOthers(player, WarriorMove.CANCEL, 0.0f);
                    }
                }
            }
            case BLOCK_START -> {
                if (spec.block().canBlock() && state.chargeStart < 0 && state.blockStart < 0) {
                    state.blockStart = now;
                    slow(player, BLOCK_SPEED);
                    toOthers(player, WarriorMove.BLOCK, 0.0f);
                }
            }
            case BLOCK_END -> {
                if (state.blockStart >= 0) {
                    state.blockStart = -1;
                    slow(player, 1.0);
                    toOthers(player, WarriorMove.CANCEL, 0.0f);
                }
            }
            case SPECIAL -> special(player, state, weapon, now);
            case CANCEL -> release(player, state);
        }
    }

    private static void attack(ServerPlayerEntity player, State state, WarriorWeaponItem weapon, WarriorMove move,
                               int now) {
        WarriorWeaponSpec spec = weapon.spec();
        if (move == null || state.blockStart >= 0 || state.chargeStart >= 0
                || now < state.readyAt - INPUT_TOLERANCE_TICKS || !spec.has(move)) {
            return;
        }
        boolean allowed;
        if (move == WarriorMove.COUNTER) {
            allowed = now <= state.counterUntil;
        } else if (move == WarriorMove.AIR) {
            allowed = !player.isOnGround();
        } else if (move.combo()) {
            int expected = now - state.moveEnd > spec.comboResetTicks() ? 0 : state.comboStep;
            allowed = move.comboIndex() == expected || move.comboIndex() == 0;
        } else {
            allowed = false;
        }
        if (!allowed) {
            return;
        }
        boolean perfect = now >= state.perfectFrom && now <= state.perfectTo;
        if (move.combo()) {
            state.comboStep = (move.comboIndex() + 1) % spec.comboLength();
        } else {
            state.comboStep = 0;
        }
        if (move == WarriorMove.COUNTER) {
            state.counterUntil = -1;
            perfect = true;
        }
        startMove(player, state, weapon, move, 1.0f, perfect, now);
    }

    /** The weapon was just drawn: its equip move, sound and a flash of its core for everyone around. */
    private static void drawn(ServerPlayerEntity player, State state, WarriorWeaponItem weapon, int now) {
        MoveTiming equip = weapon.spec().timing(WarriorMove.EQUIP);
        if (equip != null) {
            state.readyAt = Math.max(state.readyAt, now + equip.duration());
            state.pending.add(new Pending(now + equip.impact(), WarriorMove.EQUIP, 0, 1.0f, false, weapon));
        }
        toOthers(player, WarriorMove.EQUIP, 1.0f);
        play(player, weapon.sounds().equip(), 0.8f, 1.0f);
        sendState(player, state);
    }

    private static void special(ServerPlayerEntity player, State state, WarriorWeaponItem weapon, int now) {
        WarriorWeaponSpec spec = weapon.spec();
        if (!spec.has(WarriorMove.SPECIAL) || state.blockStart >= 0 || state.chargeStart >= 0
                || now < state.readyAt - INPUT_TOLERANCE_TICKS
                || now < state.specialReadyAt.getOrDefault(spec.id(), Integer.MIN_VALUE)) {
            return;
        }
        state.specialReadyAt.put(spec.id(), now + specialCooldown(player, spec));
        startMove(player, state, weapon, WarriorMove.SPECIAL, 1.0f, false, now);
        sendState(player, state);
    }

    /** The special's cooldown for this player: shorter at Expert mastery. */
    private static int specialCooldown(PlayerEntity player, WarriorWeaponSpec spec) {
        int level = WarriorMastery.level(WarriorMastery.experience(player, spec.id()));
        return level >= 2 ? Math.round(spec.specialCooldownTicks() * WarriorMastery.EXPERT_COOLDOWN)
                : spec.specialCooldownTicks();
    }

    private static void startMove(ServerPlayerEntity player, State state, WarriorWeaponItem weapon, WarriorMove move,
                                  float power, boolean perfect, int now) {
        MoveTiming timing = weapon.spec().timing(move);
        state.readyAt = now + timing.duration();
        state.moveEnd = now + timing.duration();
        state.perfectFrom = now + Math.round(timing.duration() * PERFECT_FROM);
        state.perfectTo = state.moveEnd + PERFECT_GRACE_TICKS;
        state.focus = null;
        for (int strike = 0; strike < timing.strikes(); strike++) {
            state.pending.add(new Pending(now + timing.strikeAt(strike), move, strike, power, perfect, weapon));
        }
        toOthers(player, move, power);
        // The whoosh of every blow is played by each client as the blade passes (WeaponWhooshes); a charged
        // blow and a special also have their own sound as they begin.
        if (move == WarriorMove.SPECIAL || move == WarriorMove.CHARGED) {
            play(player, move == WarriorMove.SPECIAL ? weapon.sounds().special() : weapon.sounds().charged(), 0.9f,
                    1.0f);
        }
    }

    private static float chargeOf(WarriorWeaponSpec spec, State state, int now) {
        return MathHelper.clamp((now - state.chargeStart) / (float) Math.max(1, spec.chargeFullTicks()), 0.0f, 1.0f);
    }

    /** Drops a charge or block. */
    /**
     * The combat clock: the server's tick count. Not the player's age, which starts over when a new player entity
     * is made (on respawn and on leaving the End) while their combat state, kept by UUID, lives on, so every
     * cooldown would wait until the new age caught up with the old one.
     */
    private static int clock(ServerPlayerEntity player) {
        return player.getServer().getTicks();
    }

    private static void release(ServerPlayerEntity player, State state) {
        if (state.chargeStart >= 0 || state.blockStart >= 0) {
            state.chargeStart = -1;
            state.blockStart = -1;
            slow(player, 1.0);
            toOthers(player, WarriorMove.CANCEL, 0.0f);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
            State state = weapon != null ? STATES.computeIfAbsent(player.getUuid(), id -> new State())
                    : STATES.get(player.getUuid());
            if (state == null) {
                continue;
            }
            int now = clock(player);
            if (weapon != state.lastWeapon) {
                state.lastWeapon = weapon;
                state.comboStep = 0;
                if (weapon != null && !player.isSpectator()) {
                    drawn(player, state, weapon, now);
                }
            }
            if (weapon == null || !player.isAlive()) {
                release(player, state);
                state.pending.clear();
            }
            for (Iterator<Pending> it = state.pending.iterator(); it.hasNext(); ) {
                Pending pending = it.next();
                if (pending.at() > now) {
                    continue;
                }
                it.remove();
                if (weapon == pending.weapon() && player.getWorld() instanceof ServerWorld world) {
                    Context context = new Context(player, world, state, weapon, pending.move(), pending.strike(),
                            pending.perfect());
                    weapon.behavior().impact(context, pending.move(), pending.power());
                    context.finish();
                }
            }
            if (weapon != null && state.chargeStart >= 0 && player.getWorld() instanceof ServerWorld world) {
                Context context = new Context(player, world, state, weapon, WarriorMove.CHARGE, 0, false);
                weapon.behavior().chargeTick(context, chargeOf(weapon.spec(), state, now));
            }
            if (now - state.lastHitTick > STREAK_GRACE_TICKS) {
                state.streak = 0;
            }
            if (now - state.lastHitTick > MOMENTUM_GRACE_TICKS && state.momentum > 0.0f) {
                state.momentum = Math.max(0.0f, state.momentum - MOMENTUM_DECAY);
            }
            if (now % STATE_SYNC_TICKS == 0 && (weapon != null || state.momentum > 0.0f)) {
                sendState(player, state);
            }
        }
    }

    /**
     * A blow is about to hit a player (on the server): a raised block takes a share of it off, a parry negates it.
     *
     * @return the damage the player takes
     */
    public static float onPlayerDamaged(PlayerEntity player, DamageSource source, float amount) {
        if (!(player instanceof ServerPlayerEntity serverPlayer) || amount <= 0.0f
                || source.isIn(DamageTypeTags.BYPASSES_SHIELD)) {
            return amount;
        }
        State state = STATES.get(player.getUuid());
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        if (state == null || weapon == null || state.blockStart < 0) {
            return amount;
        }
        Vec3d from = source.getPosition();
        if (from == null) {
            return amount;
        }
        Vec3d toAttacker = from.subtract(player.getPos()).multiply(1.0, 0.0, 1.0);
        if (toAttacker.lengthSquared() > 1.0e-6 && toAttacker.normalize().dotProduct(horizontalLook(player))
                < BLOCK_FRONT_DOT) {
            return amount;
        }
        WarriorWeaponSpec.Block block = weapon.spec().block();
        int now = clock(serverPlayer);
        if (now - state.blockStart <= block.parryTicks()) {
            parry(serverPlayer, state, weapon, source);
            return 0.0f;
        }
        play(player, weapon.sounds().block(), 1.0f, 1.0f);
        ItemStack stack = player.getMainHandStack();
        stack.damage(1, player, EquipmentSlot.MAINHAND);
        return amount * (1.0f - block.guard());
    }

    private static void parry(ServerPlayerEntity player, State state, WarriorWeaponItem weapon, DamageSource source) {
        state.counterUntil = clock(player) + weapon.spec().block().counterTicks();
        state.blockStart = -1;
        slow(player, 1.0);
        state.momentum = Math.min(MOMENTUM_MAX, state.momentum + MOMENTUM_PER_PARRY);
        state.lastHitTick = clock(player);
        if (source.getAttacker() instanceof LivingEntity attacker && attacker != player) {
            attacker.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, PARRY_STAGGER_TICKS, 2), player);
            attacker.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, PARRY_STAGGER_TICKS, 0), player);
            if (attacker.squaredDistanceTo(player) <= 25.0) {
                knockAway(attacker, player.getPos(), PARRY_PUSH);
            }
        }
        ServerWorld world = player.getServerWorld();
        Vec3d at = player.getEyePos().add(horizontalLook(player).multiply(0.8));
        // The blow turned aside: steel rings on steel, a ring of force bursts out in front.
        CombatWaves.send(world, CombatWaves.Kind.FLASH, at, horizontalLook(player), 0.6, 0xFFF4D0, 0xFFFFFF, 1.0f);
        CombatWaves.pulse(world, at, horizontalLook(player), 1.1, 0xBFE8FF, 0xFFFFFF, 0.9f);
        world.spawnParticles(BubbleParticles.METAL_SPARK, at.x, at.y, at.z, WarriorConfig.get().particles(8),
                0.2, 0.2, 0.2, 0.25);
        world.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, WarriorConfig.get().particles(14),
                0.3, 0.3, 0.3, 0.15);
        play(player, weapon.sounds().parry(), 1.0f, 1.0f);
        toAll(player, WarriorMove.PARRY, 1.0f);
        WarriorMastery.add(player, weapon.spec().id(), XP_PARRY);
        sendState(player, state);
    }

    private static void slow(PlayerEntity player, double share) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(SLOWDOWN_ID);
        if (share < 1.0) {
            speed.addTemporaryModifier(new EntityAttributeModifier(SLOWDOWN_ID, share - 1.0,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void sendState(ServerPlayerEntity player, State state) {
        WarriorWeaponItem weapon = WarriorWeaponItem.held(player);
        int now = clock(player);
        int specialLeft = 0;
        int specialTotal = 1;
        int experience = 0;
        if (weapon != null) {
            WarriorWeaponSpec spec = weapon.spec();
            specialLeft = Math.max(0, state.specialReadyAt.getOrDefault(spec.id(), now) - now);
            specialTotal = Math.max(1, specialCooldown(player, spec));
            experience = WarriorMastery.experience(player, spec.id());
        }
        ServerPlayNetworking.send(player, new WarriorStatePayload(state.momentum, specialLeft, specialTotal,
                experience, Math.max(0, state.counterUntil - now)));
    }

    private static void toOthers(ServerPlayerEntity player, WarriorMove move, float power) {
        WarriorAnimationPayload payload = new WarriorAnimationPayload(player.getId(), move.ordinal(), power);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    private static void toAll(ServerPlayerEntity player, WarriorMove move, float power) {
        toOthers(player, move, power);
        ServerPlayNetworking.send(player, new WarriorAnimationPayload(player.getId(), move.ordinal(), power));
    }

    /**
     * Whether a warrior weapon of {@code player} may hurt {@code entity}: a living, attackable creature that is not
     * the player, nor one of their minions or pets, nor a player they may not hurt.
     */
    public static boolean canHurt(PlayerEntity player, Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity == player || !living.isAlive()
                || !living.isAttackable() || living.isInvulnerable()) {
            return false;
        }
        if (living instanceof MinionEntity minion && minion.isOwnedBy(player)) {
            return false;
        }
        if (living instanceof PlayerEntity other && !player.shouldDamagePlayer(other)) {
            return false;
        }
        return !(living instanceof TameableEntity pet && pet.isOwner(player));
    }

    /**
     * A hit by a part of a warrior weapon away from the hand (a thrown chakram, the blade on a chain), worth
     * {@code multiplier} times the weapon's damage with every bonus of a hit in hand (momentum, mastery, crits,
     * enchantments) and counted the same way (momentum, streak, mastery, wear). Only while the player still holds
     * that weapon.
     *
     * @param move the move the part was sent out by
     * @param from where the blow comes from, for the knockback
     * @return whether it hurt the creature
     */
    public static boolean remoteHit(ServerPlayerEntity player, WarriorWeaponItem weapon, WarriorMove move,
                                    LivingEntity target, float multiplier, double knockback, Vec3d from) {
        if (player.getMainHandStack().getItem() != weapon || !(player.getWorld() instanceof ServerWorld world)) {
            return false;
        }
        State state = STATES.computeIfAbsent(player.getUuid(), id -> new State());
        Context context = new Context(player, world, state, weapon, move, 0, false);
        if (!context.hit(target, multiplier, knockback, from)) {
            return false;
        }
        context.finish();
        return true;
    }

    private static void play(PlayerEntity player, SoundEvent sound, float volume, float pitch) {
        float variation = 0.92f + player.getRandom().nextFloat() * 0.16f;
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundCategory.PLAYERS,
                volume, pitch * variation);
    }

    /** The direction the player faces, flat. */
    static Vec3d horizontalLook(PlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0f).multiply(1.0, 0.0, 1.0);
        return look.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, 0.0, 1.0) : look.normalize();
    }

    /** Pushes a creature away from a point. */
    static void knockAway(LivingEntity target, Vec3d from, double strength) {
        double dx = from.x - target.getX();
        double dz = from.z - target.getZ();
        if (dx * dx + dz * dz < 1.0e-6) {
            dx = 0.01;
        }
        target.takeKnockback(strength, dx, dz);
    }

    /**
     * Everything a {@link WeaponBehavior} needs while a move lands: the player and weapon, the move's bonuses, and
     * helpers that find targets and hit them through the shared pipeline (damage bonuses, enchantments, critical
     * hits, knockback, momentum, mastery, durability and effects).
     */
    public static final class Context {

        private final ServerPlayerEntity player;
        private final ServerWorld world;
        private final State state;
        private final WarriorWeaponItem weapon;
        private final WarriorMove move;
        private final int strike;
        private final boolean perfect;
        private final int masteryLevel;
        private int hits;
        private boolean killed;
        /** The last creature this strike hit critically, if any. */
        @Nullable
        private LivingEntity lastCritical;

        private Context(ServerPlayerEntity player, ServerWorld world, State state, WarriorWeaponItem weapon,
                        WarriorMove move, int strike, boolean perfect) {
            this.player = player;
            this.world = world;
            this.state = state;
            this.weapon = weapon;
            this.move = move;
            this.strike = strike;
            this.perfect = perfect;
            this.masteryLevel = WarriorMastery.level(WarriorMastery.experience(player, weapon.spec().id()));
        }

        public ServerPlayerEntity player() {
            return player;
        }

        public ServerWorld world() {
            return world;
        }

        public WarriorWeaponSpec spec() {
            return weapon.spec();
        }

        public WeaponSounds sounds() {
            return weapon.sounds();
        }

        /** Whether the move was perfectly timed. */
        public boolean perfect() {
            return perfect;
        }

        /** The player's mastery level with the weapon, 0..{@link WarriorMastery#MAX_LEVEL}. */
        public int masteryLevel() {
            return masteryLevel;
        }

        /** The player's momentum 0..{@link #MOMENTUM_MAX}. */
        public float momentum() {
            return state.momentum;
        }

        /** Hits landed by this strike so far. */
        public int hits() {
            return hits;
        }

        /** The last creature this strike hit critically, or null if none of its hits was critical. */
        @Nullable
        public LivingEntity lastCritical() {
            return lastCritical;
        }

        /**
         * Keeps the player in this move for at least {@code ticks} more ticks: no other move may start until then
         * (an ability that outlasts the move's own timing, raised and brought down later).
         */
        public void hold(int ticks) {
            int until = clock(player) + Math.max(0, ticks);
            state.readyAt = Math.max(state.readyAt, until);
            state.moveEnd = Math.max(state.moveEnd, until);
        }

        /** The weapon making the move. */
        public WarriorWeaponItem weapon() {
            return weapon;
        }

        /** The move being made. */
        public WarriorMove move() {
            return move;
        }

        /** Which strike of the move this is: 0 for its impact, then 1, 2... for its follow-ups. */
        public int strike() {
            return strike;
        }

        /** Whether this is the move's last strike (its only one for a single blow). */
        public boolean lastStrike() {
            MoveTiming timing = spec().timing(move);
            return timing == null || strike >= timing.strikes() - 1;
        }

        /** Hits the player has landed in a row without missing, 0..{@link #STREAK_MAX}. */
        public int streak() {
            return state.streak;
        }

        /**
         * The creature this move is set on (chosen by an earlier strike with {@link #focus(LivingEntity)}), if it
         * can still be hit and is within {@value #FOCUS_RANGE} blocks.
         */
        @Nullable
        public LivingEntity focus() {
            if (state.focus == null || !(world.getEntity(state.focus) instanceof LivingEntity target)
                    || !canHit(target) || target.squaredDistanceTo(player) > FOCUS_RANGE * FOCUS_RANGE) {
                return null;
            }
            return target;
        }

        /** Sets the creature this move is set on, for its later strikes. */
        public void focus(LivingEntity target) {
            state.focus = target.getUuid();
        }

        /** The direction the player faces, flat. */
        public Vec3d facing() {
            return horizontalLook(player);
        }

        /** The direction the player looks. */
        public Vec3d look() {
            return player.getRotationVec(1.0f);
        }

        /** The player's reach with the weapon, in blocks (bare-hand reach plus the weapon's). */
        public double reach() {
            return player.getEntityInteractionRange();
        }

        /** A particle count for the configured effects level. */
        public int particles(int base) {
            return WarriorConfig.get().particles(base);
        }

        /**
         * Creatures in front of the player: within {@code reach} of the eyes (to the nearest point of their box)
         * and within {@code halfAngle} degrees of where the player faces, nearest first.
         */
        public List<LivingEntity> sweep(double reach, double halfAngle) {
            Vec3d eye = player.getEyePos();
            Vec3d facing = facing();
            double cos = Math.cos(Math.toRadians(halfAngle));
            List<LivingEntity> found = new ArrayList<>();
            for (LivingEntity target : candidates(eye, reach)) {
                Vec3d closest = closestPoint(target.getBoundingBox(), eye);
                if (closest.squaredDistanceTo(eye) > reach * reach) {
                    continue;
                }
                Vec3d to = target.getPos().subtract(player.getPos()).multiply(1.0, 0.0, 1.0);
                if (halfAngle < 180.0 && to.lengthSquared() > 0.25 && to.normalize().dotProduct(facing) < cos) {
                    continue;
                }
                found.add(target);
            }
            found.sort((a, b) -> Double.compare(a.squaredDistanceTo(player), b.squaredDistanceTo(player)));
            return found;
        }

        /** Creatures within {@code radius} of a point (to the nearest point of their box), nearest first. */
        public List<LivingEntity> around(Vec3d center, double radius) {
            List<LivingEntity> found = new ArrayList<>();
            for (LivingEntity target : candidates(center, radius)) {
                if (closestPoint(target.getBoundingBox(), center).squaredDistanceTo(center) <= radius * radius) {
                    found.add(target);
                }
            }
            found.sort((a, b) -> Double.compare(a.squaredDistanceTo(center), b.squaredDistanceTo(center)));
            return found;
        }

        private List<LivingEntity> candidates(Vec3d center, double radius) {
            return world.getEntitiesByClass(LivingEntity.class, Box.of(center, radius * 2, radius * 2, radius * 2),
                    this::canHit);
        }

        private static Vec3d closestPoint(Box box, Vec3d point) {
            return new Vec3d(MathHelper.clamp(point.x, box.minX, box.maxX), MathHelper.clamp(point.y, box.minY,
                    box.maxY), MathHelper.clamp(point.z, box.minZ, box.maxZ));
        }

        /** Whether the player may hit this creature: alive, not themselves, nor their pets or minions. */
        public boolean canHit(Entity entity) {
            return canHurt(player, entity);
        }

        /**
         * Damage of a blow worth {@code multiplier} times the weapon's attack damage, with the move's bonuses
         * (perfect timing, momentum, mastery), before enchantments and critical hits. A summoner's whip is worth
         * its own damage times the player's summon damage instead, without momentum.
         */
        public float damage(float multiplier) {
            if (spec().summoner()) {
                // A whip is a summoner's weapon: it grows with summon damage, not with strength.
                float base = spec().damage() * (float) player.getAttributeValue(ModAttributes.SUMMON_DAMAGE)
                        * multiplier;
                float bonus = 1.0f + (perfect ? PERFECT_DAMAGE : 0.0f)
                        + (masteryLevel >= 1 ? WarriorMastery.ADEPT_DAMAGE : 0.0f);
                return base * bonus;
            }
            float base = (float) player.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * multiplier;
            float bonus = 1.0f + state.momentum * MOMENTUM_DAMAGE;
            if (perfect) {
                bonus += PERFECT_DAMAGE;
            }
            if (masteryLevel >= 1) {
                bonus += WarriorMastery.ADEPT_DAMAGE;
            }
            return base * bonus;
        }

        /**
         * Hits a creature for {@code multiplier} times the weapon's damage (see {@link #damage}) and knocks it
         * back from the player.
         *
         * @return whether the blow hurt it
         */
        public boolean hit(LivingEntity target, float multiplier, double knockback) {
            return hit(target, multiplier, knockback, player.getPos());
        }

        /** As {@link #hit(LivingEntity, float, double)}, knocking the creature away from {@code from}. */
        public boolean hit(LivingEntity target, float multiplier, double knockback, Vec3d from) {
            if (!canHit(target)) {
                return false;
            }
            ItemStack stack = player.getMainHandStack();
            DamageSource source = player.getDamageSources().playerAttack(player);
            // Warrior moves have their own pace: a fast combo must not bounce off the target's brief
            // invulnerability after the previous blow.
            target.timeUntilRegen = 0;
            float amount = EnchantmentHelper.getDamage(world, stack, target, source, damage(multiplier));
            boolean critical = player.getRandom().nextFloat() < spec().critChance()
                    || perfect && move == WarriorMove.COUNTER;
            if (critical) {
                amount *= spec().critMultiplier();
            }
            if (!target.damage(source, amount)) {
                return false;
            }
            hits++;
            double push = (knockback + (perfect ? PERFECT_KNOCKBACK : 0.0))
                    * (1.0 + state.momentum / MOMENTUM_MAX * 0.5);
            push = EnchantmentHelper.modifyKnockback(world, stack, target, source, (float) push);
            if (push > 0.0) {
                knockAway(target, from, push);
            }
            EnchantmentHelper.onTargetDamaged(world, target, source, stack);
            player.onAttacking(target);
            if (!spec().summoner()) {
                state.momentum = Math.min(MOMENTUM_MAX, state.momentum + (perfect || critical
                        ? MOMENTUM_PER_PERFECT : MOMENTUM_PER_HIT));
            }
            state.lastHitTick = clock(player);
            if (!target.isAlive()) {
                killed = true;
            }
            if (critical) {
                lastCritical = target;
            }
            effects(target, critical);
            int level = WarriorMastery.add(player, spec().id(), critical || perfect ? XP_PERFECT : XP_HIT);
            DualFormMastery.award(player, spec().id(), DualFormMastery.Form.MELEE,
                    critical || perfect ? XP_PERFECT : XP_HIT);
            announceMastery(level);
            return true;
        }

        private void effects(LivingEntity target, boolean critical) {
            Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
            world.spawnParticles(ModParticles.SOAP_BUBBLE, at.x, at.y, at.z, particles(critical ? 10 : 5),
                    0.25, 0.25, 0.25, 0.1);
            if (critical) {
                CritFx.play(player, target);
                play(player, sounds().crit(), 1.0f, 1.0f);
                toAll(player, WarriorMove.CRIT, 1.0f);
            } else {
                play(player, sounds().hit(), 0.9f, 1.0f);
                toAll(player, WarriorMove.HIT, perfect ? 1.0f : 0.5f);
            }
            if (spec().weight() == WarriorWeaponSpec.Weight.HEAVY) {
                shake(critical ? 0.9f : 0.6f);
            }
        }

        private void announceMastery(int level) {
            if (level > 0) {
                ItemStack weapon = player.getMainHandStack();
                ServerPlayNetworking.send(player, new NoticePayload(NoticePayload.Kind.MASTERY, weapon.copy(),
                        Text.translatable("notice.bubblegun.mastery_up"),
                        Text.translatable("notice.bubblegun.mastery_level", weapon.getName(),
                                Text.translatable("mastery.bubblegun.level_" + level))));
                play(player, sounds().special(), 0.6f, 1.5f);
            }
        }

        /** Shakes the camera of the player (and, weaker, of players near them): 0..1. */
        public void shake(float strength) {
            float scaled = strength * WarriorConfig.get().cameraShake();
            if (scaled <= 0.0f) {
                return;
            }
            ServerPlayNetworking.send(player, new WarriorShakePayload(scaled));
            for (ServerPlayerEntity other : world.getPlayers(p -> p != player
                    && p.squaredDistanceTo(player) < SHAKE_RADIUS * SHAKE_RADIUS)) {
                ServerPlayNetworking.send(other, new WarriorShakePayload(scaled * 0.4f));
            }
        }

        /** Plays a sound at the player. */
        public void sound(SoundEvent sound, float volume, float pitch) {
            play(player, sound, volume, pitch);
        }

        /** Called once a strike has landed: wear, the hit streak, a miss sound, kill experience. */
        private void finish() {
            if (move == WarriorMove.CHARGE || move == WarriorMove.EQUIP) {
                return;
            }
            if (hits > 0) {
                player.getMainHandStack().damage(1, player, EquipmentSlot.MAINHAND);
                state.streak = Math.min(STREAK_MAX, state.streak + hits);
            } else if (move != WarriorMove.SPECIAL) {
                state.streak = 0;
                if (strike == 0) {
                    play(player, sounds().miss(), 0.6f, 1.0f);
                }
            }
            if (killed) {
                announceMastery(WarriorMastery.add(player, spec().id(), XP_KILL));
            }
            if (hits > 0) {
                sendState(player, state);
            }
        }
    }
}
