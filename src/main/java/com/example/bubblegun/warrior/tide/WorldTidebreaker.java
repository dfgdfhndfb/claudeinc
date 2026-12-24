package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.ModParticles;
import com.example.bubblegun.entity.SoapPuddles;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.OceanWave;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.warrior.WarriorCombat;
import com.example.bubblegun.warrior.WarriorConfig;
import com.example.bubblegun.warrior.WarriorFx;
import com.example.bubblegun.warrior.WarriorMastery;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorShakePayload;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.weapon.HeavyMoves;
import com.example.bubblegun.warrior.weapon.ShockwaveEntity;
import com.example.bubblegun.warrior.weapon.TidalBreaker;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * WORLD TIDEBREAKER, the Tidal Breaker's own ultimate: the special while sneaking with full Ocean Pressure (all of it
 * is spent; its own cooldown, {@link TideRules#WORLD_COOLDOWN_TICKS}). The hammer is raised for
 * {@link TideRules#WORLD_RAISE_TICKS} while a massive water structure gathers over the arena, then brought down: a
 * primary blow round the centre, a great ring wave over the arena, water columns bursting out of the ground round
 * it, a chain of secondary blasts racing outwards, and a wide zone of soap solution that dries.
 *
 * <p>Runs on the server's tick, one at most per player. Called off cleanly before the slam if the wielder dies,
 * leaves, changes world or puts the hammer away: the pressure and the cooldown are given back and clients let the
 * structure collapse ({@link TideStage#WORLD_CANCEL}). Every blow hits each creature once; control is weaker on
 * bosses.
 */
public final class WorldTidebreaker {

    /** The arena's centre is this far ahead of the wielder, blocks. */
    private static final double CENTRE_AHEAD = 2.0;
    /** The primary blow round the centre. */
    private static final double PRIMARY_RADIUS = 3.0;
    private static final TideHits.Blow PRIMARY = new TideHits.Blow(3.5f, 1.5, 0.5, 60, 2);
    /** The great ring wave over the arena, and how long it takes to spread, ticks. */
    private static final TideHits.Blow RING = new TideHits.Blow(1.4f, 1.2, 0.5, 80, 2);
    private static final int RING_TICKS = 18;
    /** Water columns: their radius, blow, and how far out they stand (share of the arena's radius). */
    private static final double COLUMN_RADIUS = 1.8;
    private static final TideHits.Blow COLUMN = new TideHits.Blow(0.6f, 0.3, 0.8, 0, 0);
    private static final double COLUMN_RING_SHARE = 0.65;
    /** The chain's secondary blasts. */
    private static final double BLAST_RADIUS = 2.4;
    private static final TideHits.Blow BLAST = new TideHits.Blow(0.7f, 0.8, 0.3, 0, 0);
    /** The zone of soap solution: radius, the most sources, and the soap film round it (radius). */
    private static final double ZONE_RADIUS = 6.0;
    private static final int ZONE_SOURCES = 24;
    private static final double ZONE_FILM = 6.0;
    /** While raised, the gathering water shows every this many ticks. */
    private static final int GATHER_EVERY = 8;
    /** Players within this distance feel the slam (weaker than the wielder), blocks. */
    private static final double SHAKE_RADIUS = 16.0;
    private static final int WATER = 0x3FD8FF;
    private static final int FOAM = 0xE8FBFF;

    private static final Map<UUID, WorldTidebreaker> ACTIVE = new HashMap<>();
    /** When each player's World Tidebreaker is ready again, server ticks. */
    private static final Map<UUID, Integer> READY_AT = new HashMap<>();

    private final UUID player;
    private final RegistryKey<World> world;
    private final ItemStack hammer;
    private final int spent;
    private final Vec3d centre;
    private final Vec3d facing;
    private final int seed;
    private final int startTick;
    private final Point[] columns;

    private WorldTidebreaker(ServerPlayerEntity wielder, ItemStack hammer, int spent, Vec3d centre, Vec3d facing,
                             int seed, int startTick) {
        this.player = wielder.getUuid();
        this.world = wielder.getWorld().getRegistryKey();
        this.hammer = hammer;
        this.spent = spent;
        this.centre = centre;
        this.facing = facing;
        this.seed = seed;
        this.startTick = startTick;
        this.columns = OceanWave.jetOffsets(seed, TideRules.WORLD_COLUMNS, TideRules.WORLD_RADIUS * COLUMN_RING_SHARE);
    }

    /** Whether the player's World Tidebreaker is off cooldown. */
    public static boolean ready(ServerPlayerEntity player) {
        return player.getServer() == null
                || player.getServer().getTicks() >= READY_AT.getOrDefault(player.getUuid(), Integer.MIN_VALUE);
    }

    /** Whether the player's World Tidebreaker is under way. */
    public static boolean active(ServerPlayerEntity player) {
        return ACTIVE.containsKey(player.getUuid());
    }

    /**
     * Starts World Tidebreaker if the special was made sneaking, with full Ocean Pressure, off cooldown: spends the
     * pressure, starts the cooldown and holds the wielder in the move until the slam's recovery.
     *
     * @return whether it started (else the special is Tidal Impact)
     */
    public static boolean tryStart(WarriorCombat.Context hit) {
        ServerPlayerEntity wielder = hit.player();
        ItemStack hammer = wielder.getMainHandStack();
        MinecraftServer server = wielder.getServer();
        if (server == null || !wielder.isSneaking() || !TidalBreaker.is(hammer) || active(wielder) || !ready(wielder)
                || !TidePressure.of(hammer).full(wielder.getWorld().getTime())) {
            return false;
        }
        int spent = TidePressure.spend(wielder, hammer, OceanPressure.MAX_STACKS);
        int now = server.getTicks();
        int cooldown = TideRules.worldCooldown(hit.masteryLevel(), WarriorMastery.EXPERT_COOLDOWN);
        READY_AT.put(wielder.getUuid(), now + cooldown);
        Vec3d centre = TideHits.onGround(hit.world(), HeavyMoves.groundAhead(wielder, CENTRE_AHEAD));
        int seed = wielder.getRandom().nextInt();
        WorldTidebreaker run = new WorldTidebreaker(wielder, hammer, spent, centre, hit.facing(), seed, now);
        ACTIVE.put(wielder.getUuid(), run);
        hit.hold(TideRules.WORLD_RAISE_TICKS + TideRules.WORLD_RECOVERY_TICKS);
        TideMessages.send(wielder, TideStage.WORLD_RAISE, centre, hit.facing(), TideRules.WORLD_RAISE_TICKS,
                (float) TideRules.WORLD_RADIUS, seed);
        TideMessages.toWielder(wielder, TideStage.WORLD_COOLDOWN, cooldown, cooldown);
        hit.sound(hit.sounds().charge(), 1.2f, 0.6f);
        return true;
    }

    /** One tick of every World Tidebreaker under way. */
    static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) {
            if (!READY_AT.isEmpty()) {
                int now = server.getTicks();
                READY_AT.values().removeIf(at -> at <= now);
            }
            return;
        }
        Iterator<WorldTidebreaker> iterator = ACTIVE.values().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().tick(server)) {
                iterator.remove();
            }
        }
    }

    /** The player left: theirs is called off. */
    static void forget(ServerPlayerEntity wielder) {
        WorldTidebreaker run = ACTIVE.remove(wielder.getUuid());
        if (run != null) {
            run.cancel(wielder, false);
        }
    }

    /** The server stops: everything is dropped. */
    static void clear() {
        ACTIVE.clear();
        READY_AT.clear();
    }

    /** One tick of this one; true once it is over. */
    private boolean tick(MinecraftServer server) {
        int elapsed = server.getTicks() - startTick;
        ServerPlayerEntity wielder = server.getPlayerManager().getPlayer(player);
        boolean present = wielder != null && wielder.isAlive() && !wielder.isRemoved()
                && wielder.getWorld().getRegistryKey() == world;
        if (elapsed < TideRules.WORLD_RAISE_TICKS) {
            if (!present || !TidalBreaker.is(wielder.getMainHandStack())) {
                cancel(wielder, true);
                return true;
            }
            if (elapsed % GATHER_EVERY == 0) {
                gather(wielder, elapsed);
            }
            return false;
        }
        if (!present) {
            return true;
        }
        if (elapsed == TideRules.WORLD_RAISE_TICKS) {
            slam(wielder);
        }
        int sinceSlam = elapsed - TideRules.WORLD_RAISE_TICKS;
        for (int index = 0; index < columns.length; index++) {
            if (sinceSlam == TideRules.worldColumnDelay(index)) {
                column(wielder, index);
            }
        }
        for (int index = 0; index < TideRules.WORLD_BLASTS; index++) {
            if (sinceSlam == TideRules.worldBlastDelay(index)) {
                blast(wielder, index);
            }
        }
        return elapsed >= TideRules.worldLength();
    }

    /** The water gathering over the arena while the hammer is raised: a shrinking ring high over the centre. */
    private void gather(ServerPlayerEntity wielder, int elapsed) {
        ServerWorld level = wielder.getServerWorld();
        double share = elapsed / (double) TideRules.WORLD_RAISE_TICKS;
        Vec3d over = centre.add(0.0, 6.0 + 2.0 * share, 0.0);
        WarriorFx.ring(level, over, TideRules.WORLD_RADIUS * (1.0 - 0.6 * share), WarriorFx.dust(WATER, 1.4f), 16,
                0.0);
        WarriorFx.burst(level, wielder.getPos().add(0.0, wielder.getHeight() + 1.0, 0.0), ParticleTypes.SPLASH, 6,
                0.4, 0.05);
    }

    /**
     * Called off before the slam: pressure and cooldown given back, clients told.
     *
     * @param wielder   the wielder, if still on the server
     * @param connected whether they are still connected (not leaving), so they are told too
     */
    private void cancel(@Nullable ServerPlayerEntity wielder, boolean connected) {
        READY_AT.remove(player);
        if (wielder == null) {
            return;
        }
        TidePressure.refund(wielder, hammer, spent);
        TideMessages.toTrackers(wielder, TideStage.WORLD_CANCEL, centre, facing, 0, 0.0f, seed);
        if (connected) {
            TideMessages.toWielder(wielder, TideStage.WORLD_CANCEL, 0, 0.0f);
            TideMessages.toWielder(wielder, TideStage.WORLD_COOLDOWN, 1, 0.0f);
        }
    }

    /** The slam: the primary blow, the great ring wave, the zone of soap solution. */
    private void slam(ServerPlayerEntity wielder) {
        ServerWorld level = wielder.getServerWorld();
        Set<UUID> struck = new HashSet<>();
        TideHits.blast(wielder, WarriorMove.SPECIAL, centre.add(0.0, 0.5, 0.0), PRIMARY_RADIUS, PRIMARY, struck);
        TideHits.ringWave(wielder, WarriorMove.SPECIAL, centre, TideRules.WORLD_RADIUS, RING_TICKS, RING, struck);
        ShockwaveEntity.start(level, wielder, centre, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                TideRules.WORLD_RADIUS, 0.0, RING_TICKS, 0.0f, 0.0f, 0.0, 0.0, 0, 0, WarriorFx.dust(WATER, 1.4f)));
        ShockwaveEntity.start(level, wielder, centre, new ShockwaveEntity.Wave(ShockwaveEntity.Shape.RING,
                TideRules.WORLD_RADIUS * 0.6, 0.0, RING_TICKS + 8, 0.0f, 0.0f, 0.0, 0.0, 0, 0,
                WarriorFx.dust(FOAM, 1.1f)));
        WarriorFx.groundBurst(level, centre, TideRules.WORLD_RADIUS * 0.55, 3, seed);
        WarriorFx.burst(level, centre.add(0.0, 1.0, 0.0), ModParticles.SOAP_BUBBLE, 40, 2.0, 0.3);
        if (UltimateConfig.get().world.puddles) {
            SoapPuddles.spread(level, centre, ZONE_FILM);
        }
        SolutionPools.pour(level, wielder, BlockPos.ofFloored(centre), ZONE_RADIUS, ZONE_SOURCES);
        TideMessages.send(wielder, TideStage.WORLD_SLAM, centre, facing, columns.length,
                (float) TideRules.WORLD_RADIUS, seed);
        WarriorWeaponItem weapon = WarriorWeaponItem.held(wielder);
        if (weapon != null) {
            level.playSound(null, centre.x, centre.y, centre.z, weapon.sounds().crit(), SoundCategory.PLAYERS, 1.4f,
                    0.55f);
        }
        shake(wielder, level);
        TideWeaponEvents.BIG_IMPACT.invoker().onBigImpact(wielder, TideStage.WORLD_SLAM, centre,
                TideRules.WORLD_RADIUS);
        TideSynergies.onImpact(wielder, centre, PRIMARY_RADIUS);
    }

    /** A water column bursts out of the ground round the arena. */
    private void column(ServerPlayerEntity wielder, int index) {
        Point offset = columns[index];
        Vec3d at = TideHits.onGround(wielder.getServerWorld(), centre.add(offset.x(), 0.0, offset.z()));
        TideMessages.send(wielder, TideStage.WORLD_COLUMN, at, index, (float) COLUMN_RADIUS);
        TideHits.blast(wielder, WarriorMove.SPECIAL, at.add(0.0, 1.0, 0.0), COLUMN_RADIUS, COLUMN, new HashSet<>());
        WarriorFx.groundBurst(wielder.getServerWorld(), at, COLUMN_RADIUS, 1, seed ^ (index * 0x9E3779B9L));
        WarriorFx.burst(wielder.getServerWorld(), at.add(0.0, 0.12, 0.0), ParticleTypes.SPLASH, 5, 0.16, 0.1);
    }

    /** A secondary blast of the chain racing outwards. */
    private void blast(ServerPlayerEntity wielder, int index) {
        Point offset = TideRules.worldBlast(seed, index, TideRules.WORLD_BLASTS);
        Vec3d at = TideHits.onGround(wielder.getServerWorld(), centre.add(offset.x(), 0.0, offset.z()));
        TideMessages.send(wielder, TideStage.WORLD_BLAST, at, index, (float) BLAST_RADIUS);
        TideHits.blast(wielder, WarriorMove.SPECIAL, at.add(0.0, 0.8, 0.0), BLAST_RADIUS, BLAST, new HashSet<>());
        WarriorFx.groundBurst(wielder.getServerWorld(), at, BLAST_RADIUS, 2, seed ^ (index * 0x85EBCA6BL));
        WarriorFx.burst(wielder.getServerWorld(), at.add(0.0, 0.8, 0.0), ModParticles.SOAP_BUBBLE, 12, 0.8, 0.2);
    }

    private static void shake(ServerPlayerEntity wielder, ServerWorld level) {
        float strength = WarriorConfig.get().cameraShake();
        if (strength <= 0.0f) {
            return;
        }
        ServerPlayNetworking.send(wielder, new WarriorShakePayload(strength));
        for (ServerPlayerEntity other : level.getPlayers(near -> near != wielder
                && near.squaredDistanceTo(wielder) < SHAKE_RADIUS * SHAKE_RADIUS)) {
            ServerPlayNetworking.send(other, new WarriorShakePayload(strength * 0.4f));
        }
    }
}
