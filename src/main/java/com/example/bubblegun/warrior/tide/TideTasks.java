package com.example.bubblegun.warrior.tide;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.warrior.weapon.TidalBreaker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The later parts of the Tidal Breaker's moves (a ring wave reaching farther, a jet bursting, a blast at the end of
 * Ocean Breaker), run on the server's tick, and the per-tick work of the tide weapons (World Tidebreaker, landing
 * waves). A task runs only if its player is still online, alive and in the world it was planned in; otherwise it is
 * dropped. Bounded ({@link #MAX_TASKS}), cleared when the server stops and per player when they leave.
 */
public final class TideTasks {

    /** The most tasks waiting at once; beyond it new ones are refused (the move simply has fewer echoes). */
    public static final int MAX_TASKS = 512;

    /** A task: what to do with the player, when (server ticks), and in which world. */
    private record Task(int at, UUID player, RegistryKey<World> world, Consumer<ServerPlayerEntity> action) {
    }

    private static final List<Task> TASKS = new ArrayList<>();

    private TideTasks() {
    }

    /** Starts the per-tick work. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(TideTasks::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.getPlayer()));
    }

    /**
     * Runs {@code action} {@code delay} ticks from now (at least 1), if the player is still there then.
     *
     * @return whether it was planned (false if too many are waiting)
     */
    public static boolean later(ServerPlayerEntity player, int delay, Consumer<ServerPlayerEntity> action) {
        if (TASKS.size() >= MAX_TASKS || player.getServer() == null) {
            return false;
        }
        TASKS.add(new Task(player.getServer().getTicks() + Math.max(1, delay), player.getUuid(),
                player.getWorld().getRegistryKey(), action));
        return true;
    }

    /** How many tasks are waiting. */
    public static int pending() {
        return TASKS.size();
    }

    private static void tick(MinecraftServer server) {
        if (!TASKS.isEmpty()) {
            int now = server.getTicks();
            List<Task> due = new ArrayList<>();
            Iterator<Task> iterator = TASKS.iterator();
            while (iterator.hasNext()) {
                Task task = iterator.next();
                if (task.at() <= now) {
                    due.add(task);
                    iterator.remove();
                }
            }
            // Run after collecting: a task may plan more.
            for (Task task : due) {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(task.player());
                if (player != null && player.isAlive() && !player.isRemoved()
                        && player.getWorld().getRegistryKey() == task.world()) {
                    task.action().accept(player);
                }
            }
        }
        WorldTidebreaker.tickAll(server);
        TideLandings.tick(server);
    }

    /** Drops a player's tasks and per-player state (they left). */
    private static void forget(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        TASKS.removeIf(task -> task.player().equals(id));
        WorldTidebreaker.forget(player);
        TideLandings.forget(id);
        TidalBreaker.forget(id);
    }

    private static void clear() {
        TASKS.clear();
        WorldTidebreaker.clear();
        TideLandings.clear();
        BubbleGunMod.LOGGER.debug("Cleared the tide weapons' pending work");
    }
}
