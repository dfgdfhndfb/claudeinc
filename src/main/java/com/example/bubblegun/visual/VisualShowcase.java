package com.example.bubblegun.visual;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * {@code /bubblegun particles}: shows every styled particle of the mod in a row in front of the player (one
 * column of each, a few times over), to review the look in game. Operators only.
 */
public final class VisualShowcase {

    private static final int REPEATS = 6;
    private static final double SPACING = 1.2;
    private static final double DISTANCE = 4.0;

    private VisualShowcase() {
    }

    /** The particles in the order shown, with the colour each tinted one is shown in. */
    private static List<ParticleEffect> particles() {
        return List.of(
                BubbleParticles.TINY_BUBBLE,
                BubbleParticles.IRIDESCENT_BUBBLE,
                BubbleParticles.GLOWING_BUBBLE.of(VisualPalette.BUBBLE_ENERGY),
                BubbleParticles.BUBBLE_POP,
                BubbleParticles.FOAM_FLAKE,
                BubbleParticles.FOAM_PUFF,
                BubbleParticles.SOAP_DROPLET,
                BubbleParticles.MAGIC_SPARK.of(VisualPalette.DIVINE_GOLD),
                BubbleParticles.ENERGY_MOTE.of(VisualPalette.TURQUOISE),
                BubbleParticles.RUNE.of(VisualPalette.DEEP_MAGIC),
                BubbleParticles.LIGHT_RING.of(VisualPalette.FOAM_WHITE),
                BubbleParticles.ENERGY_SHARD.of(VisualPalette.UNSTABLE_VIOLET),
                BubbleParticles.METAL_SPARK,
                BubbleParticles.CRYSTAL_SHARD.of(VisualPalette.PASTEL_SKY),
                BubbleParticles.DUST_MOTE,
                BubbleParticles.SMOKE_WISP.of(VisualPalette.UNSTABLE_VIOLET));
    }

    /** Registers the command. */
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("bubblegun")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("particles").executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    show(player);
                    context.getSource().sendFeedback(() -> Text.translatable("command.bubblegun.particles"), false);
                    return 1;
                })));
    }

    private static void show(ServerPlayerEntity player) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }
        double yaw = Math.toRadians(player.getYaw());
        Vec3d forward = new Vec3d(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3d right = new Vec3d(-forward.z, 0.0, forward.x);
        List<ParticleEffect> particles = particles();
        Vec3d start = player.getPos().add(forward.multiply(DISTANCE)).add(0.0, 1.5, 0.0)
                .subtract(right.multiply(SPACING * (particles.size() - 1) / 2.0));
        for (int index = 0; index < particles.size(); index++) {
            Vec3d at = start.add(right.multiply(SPACING * index));
            world.spawnParticles(particles.get(index), at.x, at.y, at.z, REPEATS, 0.15, 0.15, 0.15, 0.02);
        }
    }
}
