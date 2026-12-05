package com.example.bubblegun.visual;

import com.example.bubblegun.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

/**
 * The one look of a critical hit with any of the mod's weapons: a white flash, two rings of light, a shower of
 * sparks in the weapon's colour and gold, a bright chime, and a crit marker on the striker's crosshair. Purely
 * visual; the weapons decide what is critical.
 */
public final class CritFx {

    private static final float FLASH_SCALE = 3.5f;
    private static final float INNER_RING_SCALE = 1.4f;
    private static final float OUTER_RING_SCALE = 2.4f;
    private static final float VOLUME = 0.55f;

    private CritFx() {
    }

    /**
     * Shows a critical hit by {@code player} on {@code target}.
     *
     * @param player the striker (who also sees the crit marker)
     * @param target who was struck
     */
    public static void play(ServerPlayerEntity player, LivingEntity target) {
        if (!(target.getWorld() instanceof ServerWorld world)) {
            return;
        }
        WeaponVisuals.Look look = WeaponVisuals.of(player.getMainHandStack());
        int accent = look == null ? VisualPalette.DIVINE_GOLD
                : look.legendary() ? VisualPalette.rainbow(world.getTime() * 0.05f) : look.accent();
        Vec3d at = target.getPos().add(0.0, target.getHeight() * 0.6, 0.0);
        VisualFx.burst(world, at, BubbleParticles.GLOWING_BUBBLE.of(VisualPalette.FOAM_WHITE, FLASH_SCALE), 1, 0.0,
                0.0);
        VisualFx.burst(world, at, BubbleParticles.LIGHT_RING.of(VisualPalette.FOAM_WHITE, INNER_RING_SCALE), 1, 0.0,
                0.0);
        VisualFx.burst(world, at, BubbleParticles.LIGHT_RING.of(accent, OUTER_RING_SCALE), 1, 0.0, 0.0);
        VisualFx.burst(world, at, BubbleParticles.MAGIC_SPARK.of(accent), 10, 0.2, 0.32);
        VisualFx.burst(world, at, BubbleParticles.MAGIC_SPARK.of(VisualPalette.DIVINE_GOLD, 0.8f), 6, 0.25, 0.22);
        world.playSound(null, at.x, at.y, at.z, ModSounds.FX_CRIT, SoundCategory.PLAYERS, VOLUME,
                0.95f + world.getRandom().nextFloat() * 0.15f);
        ServerPlayNetworking.send(player, new CritMarkerPayload(accent));
    }
}
