package com.example.bubblegun.visual;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Waves of force from warrior moves, sent to the players around to draw (purely visual): smooth expanding rings,
 * cracks of energy over the ground and cuts of light, in place of clouds of particles.
 */
public final class CombatWaves {

    /** What a wave is. */
    public enum Kind {
        /** A blow on the ground: a shock ring rolling out over it, cracks of energy, a ripple of air. */
        GROUND,
        /** A burst in the air: rings in three planes and a flash. */
        BURST,
        /** A spin or a sweep all round: a ring of light at chest height spreading out. */
        SWEEP,
        /** A cut of light hanging in the air for a moment, from {@code at} to {@code at + axis}. */
        CUT,
        /** A small ring of force facing {@code axis}: a blow pushing the air. */
        PULSE,
        /** A starburst of light: steel striking steel. */
        FLASH
    }

    /** Players this close to a wave are sent it. */
    private static final double VIEW_DISTANCE = 64.0;

    private CombatWaves() {
    }

    /** Sends a wave to every player near enough. */
    public static void send(ServerWorld world, Kind kind, Vec3d at, Vec3d axis, double radius, int color,
                            int secondary, float strength) {
        CombatWavePayload payload = new CombatWavePayload(kind, at, axis, (float) radius, color, secondary, strength);
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, VIEW_DISTANCE)) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }

    /** A blow on the ground at {@code at} spreading {@code radius} blocks. */
    public static void ground(ServerWorld world, Vec3d at, double radius, int color, int secondary,
                              float strength) {
        send(world, Kind.GROUND, at, new Vec3d(0.0, 1.0, 0.0), radius, color, secondary, strength);
    }

    /** A burst in the air at {@code at}, {@code radius} blocks across. */
    public static void burst(ServerWorld world, Vec3d at, double radius, int color, int secondary, float strength) {
        send(world, Kind.BURST, at, new Vec3d(0.0, 1.0, 0.0), radius, color, secondary, strength);
    }

    /** A sweep all round {@code at} (a spin), reaching {@code radius} blocks. */
    public static void sweep(ServerWorld world, Vec3d at, double radius, int color, int secondary, float strength) {
        send(world, Kind.SWEEP, at, new Vec3d(0.0, 1.0, 0.0), radius, color, secondary, strength);
    }

    /** A cut of light from {@code from} to {@code to}. */
    public static void cut(ServerWorld world, Vec3d from, Vec3d to, int color, int secondary, float strength) {
        send(world, Kind.CUT, from, to.subtract(from), 0.25, color, secondary, strength);
    }

    /** A ring of force at {@code at} facing {@code facing}, {@code radius} blocks across. */
    public static void pulse(ServerWorld world, Vec3d at, Vec3d facing, double radius, int color, int secondary,
                             float strength) {
        send(world, Kind.PULSE, at, facing, radius, color, secondary, strength);
    }
}
