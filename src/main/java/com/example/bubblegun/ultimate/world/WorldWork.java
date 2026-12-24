package com.example.bubblegun.ultimate.world;

import com.example.bubblegun.ultimate.UltimateConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Changes to the world the ultimates make, spread over ticks: a crater of a thousand blocks, a spill of hundreds
 * of puddle cells. Every tick works through at most {@link UltimateConfig.World#blockChangesPerTick} steps across
 * all jobs (taking turns), so no blast stalls the server, and the crater opens outwards from its centre like a
 * wave. A job whose world has unloaded is dropped.
 */
public final class WorldWork {

    /** One step of a job: changes at most a block or two. */
    @FunctionalInterface
    public interface Step {
        void run(ServerWorld world);
    }

    /** Steps for one world, in order, with something to do once they are all done. */
    private record Job(ServerWorld world, ArrayDeque<Step> steps, Runnable then) {
    }

    private static final List<Job> JOBS = new ArrayList<>();
    /** The most jobs waiting at once: a flood of bursts queues no more once it is reached (they run at once). */
    private static final int MAX_JOBS = 256;

    private WorldWork() {
    }

    /**
     * Queues steps to run over the next ticks, and {@code then} after the last of them.
     */
    public static void queue(ServerWorld world, List<Step> steps, Runnable then) {
        if (JOBS.size() >= MAX_JOBS) {
            for (Step step : steps) {
                step.run(world);
            }
            then.run();
            return;
        }
        JOBS.add(new Job(world, new ArrayDeque<>(steps), then));
    }

    /** Works through this tick's share. Call at the end of every server tick. */
    public static void tick(MinecraftServer server) {
        if (JOBS.isEmpty()) {
            return;
        }
        int budget = UltimateConfig.get().world.blockChangesPerTick;
        List<Runnable> finished = new ArrayList<>();
        boolean progress = true;
        while (budget > 0 && progress && !JOBS.isEmpty()) {
            progress = false;
            int share = Math.max(1, budget / JOBS.size());
            Iterator<Job> iterator = JOBS.iterator();
            while (iterator.hasNext() && budget > 0) {
                Job job = iterator.next();
                if (server.getWorld(job.world.getRegistryKey()) != job.world) {
                    iterator.remove();
                    continue;
                }
                for (int done = 0; done < share && budget > 0 && !job.steps.isEmpty(); done++) {
                    job.steps.poll().run(job.world);
                    budget--;
                    progress = true;
                }
                if (job.steps.isEmpty()) {
                    iterator.remove();
                    finished.add(job.then);
                }
            }
        }
        // After the loop: a job's follow-up may queue more work.
        for (Runnable then : finished) {
            then.run();
        }
    }

    /** Drops every job (the server stopping). */
    public static void clear() {
        JOBS.clear();
    }

    /** How many jobs are waiting (for statistics and the tests' checks). */
    public static int pending() {
        return JOBS.size();
    }
}
