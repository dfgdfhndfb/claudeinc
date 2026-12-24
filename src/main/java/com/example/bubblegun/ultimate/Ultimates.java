package com.example.bubblegun.ultimate;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.entity.CascadeBubbleEntity;
import com.example.bubblegun.ultimate.entity.UltimateEntities;
import com.example.bubblegun.ultimate.item.UltimateItems;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateRequestPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import com.example.bubblegun.ultimate.net.UltimateStatePayload;
import com.example.bubblegun.ultimate.net.UltimateSwarmPayload;
import com.example.bubblegun.ultimate.world.Craters;
import com.example.bubblegun.ultimate.world.SolutionPools;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.ultimate.world.WorldWork;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The ultimates on the server: choosing one, casting it (every check is made here, never trusted to the client),
 * calling it off, cooldowns, and running every cast tick by tick. One cast per player, at most
 * {@link UltimateConfig#maxActive} on the server.
 */
public final class Ultimates {

    /** A client's aim may be this much farther than the range (it aims from where it saw itself). */
    private static final double AIM_SLACK = 2.0;

    private static final Map<UUID, ActiveUltimate> ACTIVE = new LinkedHashMap<>();
    private static int nextCastId = 1;

    private Ultimates() {
    }

    /** Registers payloads, receivers and server events. Call once from the common entrypoint. */
    public static void initialize() {
        UltimateConfig.load();
        UltimateData.initialize();
        UltimateEntities.initialize();
        PayloadTypeRegistry.playC2S().register(UltimateRequestPayload.ID, UltimateRequestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UltimateStatePayload.ID, UltimateStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UltimateStagePayload.ID, UltimateStagePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UltimateSwarmPayload.ID, UltimateSwarmPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UltimatePlanPayload.ID, UltimatePlanPayload.CODEC);
        UltimateItems.initialize();
        ServerPlayNetworking.registerGlobalReceiver(UltimateRequestPayload.ID,
                (payload, context) -> handle(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(Ultimates::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(Ultimates::clear);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            sync(player, UltimateData.of(player).kind() == null && UltimateConfig.get().promptOnJoin);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> stop(handler.getPlayer()));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> sync(newPlayer, false));
    }

    private static void handle(ServerPlayerEntity player, UltimateRequestPayload payload) {
        switch (payload.action()) {
            case UltimateRequestPayload.CHOOSE -> {
                UltimateKind kind = UltimateKind.byIndex(payload.kind());
                if (kind != null) {
                    choose(player, kind, false);
                }
            }
            case UltimateRequestPayload.CAST -> cast(player, new Vec3d(payload.x(), payload.y(), payload.z()),
                    false);
            case UltimateRequestPayload.CANCEL -> cancel(player);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ Choosing.

    /**
     * Chooses a player's ultimate.
     *
     * @param force whether to ignore the server's rule against switching (operators' commands)
     * @return whether it was set
     */
    public static boolean choose(ServerPlayerEntity player, UltimateKind kind, boolean force) {
        UltimateData data = UltimateData.of(player);
        UltimateKind current = data.kind();
        if (current == kind) {
            sync(player, false);
            return true;
        }
        if (!force && !data.available(kind)) {
            notice(player, Text.translatable("ultimate.bubblegun.sealed",
                    Text.translatable("ultimate.bubblegun." + kind.id() + ".name")).formatted(Formatting.RED));
            sync(player, false);
            return false;
        }
        if (current != null && !force && !UltimateConfig.get().allowRechoose) {
            notice(player, Text.translatable("ultimate.bubblegun.locked").formatted(Formatting.RED));
            sync(player, false);
            return false;
        }
        if (ACTIVE.containsKey(player.getUuid())) {
            notice(player, Text.translatable("ultimate.bubblegun.busy").formatted(Formatting.RED));
            sync(player, false);
            return false;
        }
        UltimateData.set(player, data.choose(kind));
        notice(player, Text.translatable("ultimate.bubblegun.chosen",
                Text.translatable("ultimate.bubblegun." + kind.id() + ".name")).formatted(Formatting.AQUA));
        sync(player, false);
        return true;
    }

    /** Forgets a player's choice and cooldown (what they unsealed stays), and asks them to choose again. */
    public static void reset(ServerPlayerEntity player) {
        stop(player);
        UltimateData.set(player, new UltimateData("", 0L, 0, UltimateData.of(player).unsealed()));
        sync(player, true);
    }

    /** Ends a player's cooldown. */
    public static void clearCooldown(ServerPlayerEntity player) {
        UltimateData.set(player, UltimateData.of(player).ready());
        sync(player, false);
    }

    /**
     * Unseals one of the expansion's ultimates for a player (they broke its sigil) and, unless one of theirs is
     * running, makes it their choice.
     *
     * @return whether it was sealed before
     */
    public static boolean unseal(ServerPlayerEntity player, UltimateKind kind) {
        UltimateData data = UltimateData.of(player);
        boolean wasSealed = !data.available(kind);
        UltimateData.set(player, data.unseal(kind));
        if (wasSealed) {
            notice(player, Text.translatable("ultimate.bubblegun.unsealed",
                    Text.translatable("ultimate.bubblegun." + kind.id() + ".name")).formatted(Formatting.GOLD));
            log("{} unsealed {}", player.getName().getString(), kind.id());
        }
        if (!ACTIVE.containsKey(player.getUuid())) {
            choose(player, kind, true);
        } else {
            sync(player, false);
        }
        return wasSealed;
    }

    // ------------------------------------------------------------------------------------------------- Casting.

    /**
     * Casts a player's ultimate at a point.
     *
     * @param aim  where they aimed (checked against their range and line of sight; the server's own aim is used
     *             if it is off)
     * @param demo whether this is an operator's demonstration: no cooldown, and the choice is not needed
     * @return whether it started
     */
    public static boolean cast(ServerPlayerEntity player, Vec3d aim, boolean demo) {
        return cast(player, UltimateData.of(player).kind(), aim, demo);
    }

    /** Casts a given ultimate (see {@link #cast(ServerPlayerEntity, Vec3d, boolean)}). */
    public static boolean cast(ServerPlayerEntity player, @Nullable UltimateKind kind, Vec3d aim, boolean demo) {
        if (kind == null) {
            notice(player, Text.translatable("ultimate.bubblegun.none").formatted(Formatting.RED));
            sync(player, true);
            return false;
        }
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!demo && !UltimateData.of(player).available(kind)) {
            notice(player, Text.translatable("ultimate.bubblegun.sealed",
                    Text.translatable("ultimate.bubblegun." + kind.id() + ".name")).formatted(Formatting.RED));
            return false;
        }
        if (ACTIVE.containsKey(player.getUuid())) {
            notice(player, Text.translatable("ultimate.bubblegun.busy").formatted(Formatting.RED));
            return false;
        }
        if (ACTIVE.size() >= UltimateConfig.get().maxActive) {
            notice(player, Text.translatable("ultimate.bubblegun.server_busy").formatted(Formatting.RED));
            return false;
        }
        long now = now(player.getServer());
        UltimateData data = UltimateData.of(player);
        if (!demo && data.left(now) > 0) {
            notice(player, Text.translatable("ultimate.bubblegun.cooling", (data.left(now) + 19) / 20)
                    .formatted(Formatting.RED));
            sync(player, false);
            return false;
        }
        Vec3d target = target(player, kind, aim);
        if (target == null) {
            notice(player, Text.translatable("ultimate.bubblegun.no_target").formatted(Formatting.RED));
            return false;
        }
        int castId = nextCastId++;
        long seed = player.getRandom().nextLong();
        ActiveUltimate ultimate = switch (kind) {
            case BUBBLE_APOCALYPSE -> new BubbleApocalypse(player, castId, target, seed);
            case ABYSSAL_SINGULARITY -> new AbyssalSingularity(player, castId, target, seed);
            case OCEAN_GOD -> new OceanGod(player, castId, target, seed);
            case THOUSAND_GATE -> new ThousandGate(player, castId, target, seed);
            case HEAVENS_DROP -> new HeavensDrop(player, castId, target, seed);
            case ABYSS_HANDS -> new AbyssHands(player, castId, target, seed);
        };
        ACTIVE.put(player.getUuid(), ultimate);
        if (!demo) {
            UltimateData.set(player, data.coolDown(now, cooldown(kind)));
        }
        ultimate.tick();
        sync(player, false);
        log("{} cast {} at {}{}", player.getName().getString(), kind.id(), BlockPos.ofFloored(target).toShortString(),
                demo ? " (demo)" : "");
        return true;
    }

    /** Calls off a player's ultimate while it is still being prepared; its cooldown is given back. */
    public static boolean cancel(ServerPlayerEntity player) {
        ActiveUltimate ultimate = ACTIVE.get(player.getUuid());
        if (ultimate == null || !ultimate.cancellable()) {
            return false;
        }
        ultimate.end();
        ACTIVE.remove(player.getUuid());
        UltimateData.set(player, UltimateData.of(player).ready());
        notice(player, Text.translatable("ultimate.bubblegun.cancelled").formatted(Formatting.GRAY));
        sync(player, false);
        return true;
    }

    /** Where a cast lands: on the ground under the aim, within range and in sight; null if there is nowhere. */
    @Nullable
    private static Vec3d target(ServerPlayerEntity player, UltimateKind kind, Vec3d aim) {
        double range = range(kind);
        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d point = null;
        if (Double.isFinite(aim.x + aim.y + aim.z) && aim.distanceTo(eye) <= range + AIM_SLACK) {
            BlockHitResult sight = world.raycast(new RaycastContext(eye, aim, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, player));
            if (sight.getType() == HitResult.Type.MISS || sight.getPos().distanceTo(aim) < 1.5) {
                point = aim;
            }
        }
        if (point == null) {
            Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(range));
            BlockHitResult hit = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, player));
            point = hit.getType() == HitResult.Type.MISS ? end : hit.getPos();
        }
        if (!world.isChunkLoaded(BlockPos.ofFloored(point))) {
            return null;
        }
        BlockPos ground = Craters.ground(world, point.add(0.0, 0.5, 0.0));
        return ground == null ? point : Vec3d.ofBottomCenter(ground.up());
    }

    /** How far a kind can be cast, blocks. */
    public static double range(UltimateKind kind) {
        return UltimateConfig.get().limits(kind).castRange();
    }

    /** How far a kind's blast reaches, blocks. */
    public static double blastRadius(UltimateKind kind) {
        return UltimateConfig.get().limits(kind).blastRadius();
    }

    private static int cooldown(UltimateKind kind) {
        return UltimateConfig.get().limits(kind).cooldownSeconds() * 20;
    }

    // ---------------------------------------------------------------------------------------------- Running.

    /** A cascade bubble burst: its cast decides what that does. */
    public static void burst(CascadeBubbleEntity bubble, ServerWorld world, Vec3d at, Vec3d normal,
                             @Nullable LivingEntity struck) {
        for (ActiveUltimate ultimate : ACTIVE.values()) {
            if (ultimate.castId() == bubble.castId()) {
                ultimate.onBurst(bubble, at, normal, struck);
                return;
            }
        }
    }

    private static void tick(MinecraftServer server) {
        if (!ACTIVE.isEmpty()) {
            List<ServerPlayerEntity> finished = new ArrayList<>();
            Iterator<ActiveUltimate> iterator = ACTIVE.values().iterator();
            while (iterator.hasNext()) {
                ActiveUltimate ultimate = iterator.next();
                if (ultimate.tick()) {
                    iterator.remove();
                    finished.add(ultimate.owner());
                }
            }
            for (ServerPlayerEntity player : finished) {
                if (!player.isRemoved()) {
                    sync(player, false);
                }
            }
        }
        WorldWork.tick(server);
        Spills.tick(server);
        SolutionPools.tick(server);
    }

    /** Stops a player's running ultimate (they left). */
    public static void stop(ServerPlayerEntity player) {
        ActiveUltimate ultimate = ACTIVE.remove(player.getUuid());
        if (ultimate != null) {
            ultimate.end();
        }
    }

    private static void clear(MinecraftServer server) {
        for (ActiveUltimate ultimate : ACTIVE.values()) {
            ultimate.end();
        }
        ACTIVE.clear();
        WorldWork.clear();
        Spills.clear();
        SolutionPools.clear(server);
    }

    /** How many are running. */
    public static int active() {
        return ACTIVE.size();
    }

    /** Whether a player's ultimate is running. */
    public static boolean running(ServerPlayerEntity player) {
        return ACTIVE.containsKey(player.getUuid());
    }

    // ------------------------------------------------------------------------------------------------- State.

    /** Sends a player their own state; {@code openMenu} also opens the choice screen. */
    public static void sync(ServerPlayerEntity player, boolean openMenu) {
        UltimateData data = UltimateData.of(player);
        UltimateKind kind = data.kind();
        long left = data.left(now(player.getServer()));
        ServerPlayNetworking.send(player, new UltimateStatePayload(kind == null ? -1 : kind.ordinal(),
                (int) Math.min(Integer.MAX_VALUE, left), data.cooldown(), ACTIVE.containsKey(player.getUuid()),
                openMenu, UltimateConfig.get().allowRechoose || kind == null,
                kind == null ? 0.0f : (float) range(kind), kind == null ? 0.0f : (float) blastRadius(kind),
                data.availableMask()));
    }

    /** The server's clock for cooldowns: the overworld's time, which is saved with the world. */
    private static long now(@Nullable MinecraftServer server) {
        return server == null ? 0L : server.getOverworld().getTime();
    }

    private static void notice(ServerPlayerEntity player, Text text) {
        player.sendMessage(text, true);
    }

    /** Logs a line about the ultimates. */
    static void log(String message, Object... arguments) {
        BubbleGunMod.LOGGER.info("Bubble Gun ultimate: " + message, arguments);
    }
}
