package com.example.bubblegun.item;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Runs actions a few ticks later on the server thread; used for the shots of a burst.
 * A pending shot is dropped if its shooter dies or leaves.
 */
public final class ShotScheduler {

    private static final List<DelayedShot> PENDING = new ArrayList<>();

    private ShotScheduler() {
    }

    /** Hooks the scheduler into the server tick; call once on mod initialization. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    /**
     * Schedules {@code action} to run after {@code delayTicks} server ticks.
     *
     * @throws IllegalArgumentException if the delay is not positive
     */
    public static void schedule(ServerPlayerEntity shooter, int delayTicks, Runnable action) {
        if (delayTicks < 1) {
            throw new IllegalArgumentException("delayTicks must be positive, got " + delayTicks);
        }
        PENDING.add(new DelayedShot(shooter, delayTicks, action));
    }

    private static void tick() {
        if (PENDING.isEmpty()) {
            return;
        }

        // Actions run after the loop, so an action may schedule new shots safely.
        List<Runnable> due = new ArrayList<>();
        Iterator<DelayedShot> iterator = PENDING.iterator();
        while (iterator.hasNext()) {
            DelayedShot shot = iterator.next();
            if (shot.shooter.isRemoved() || !shot.shooter.isAlive()) {
                iterator.remove();
            } else if (--shot.ticksLeft <= 0) {
                due.add(shot.action);
                iterator.remove();
            }
        }
        due.forEach(Runnable::run);
    }

    private static final class DelayedShot {
        private final ServerPlayerEntity shooter;
        private final Runnable action;
        private int ticksLeft;

        private DelayedShot(ServerPlayerEntity shooter, int ticksLeft, Runnable action) {
            this.shooter = shooter;
            this.ticksLeft = ticksLeft;
            this.action = action;
        }
    }
}
