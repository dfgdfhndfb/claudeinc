package com.example.bubblegun.visual;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/**
 * The summoning circle of every summoner item: runes in the item's colour drift up from a ring around the
 * summoner's feet while motes spiral up around the new minion and a ring of light marks its arrival. Purely
 * visual; plays on top of each item's own flourish.
 */
public final class SummonFx {

    private static final double CIRCLE_RADIUS = 1.1;
    private static final int CIRCLE_RUNES = 8;
    private static final int SPIRAL_MOTES = 12;
    private static final float RING_SCALE = 1.8f;

    private SummonFx() {
    }

    /**
     * Shows {@code user} summoning {@code minion} with {@code item}.
     *
     * @param item the summoning item (its colours, the mod's bubble blue if it has none)
     */
    public static void play(ServerWorld world, PlayerEntity user, Entity minion, Item item) {
        WeaponVisuals.Look look = WeaponVisuals.of(item);
        int accent = look == null ? VisualPalette.BUBBLE_ENERGY : look.accent();
        int secondary = look == null ? VisualPalette.PASTEL_SKY : look.secondary();
        VisualFx.ring(world, user.getPos().add(0.0, 0.05, 0.0), CIRCLE_RADIUS, BubbleParticles.RUNE.of(accent),
                CIRCLE_RUNES, 0.0);
        VisualFx.ring(world, user.getPos().add(0.0, 0.05, 0.0), CIRCLE_RADIUS * 0.6,
                BubbleParticles.MAGIC_SPARK.of(secondary, 0.7f), CIRCLE_RUNES, 0.0);
        Vec3d center = minion.getPos().add(0.0, minion.getHeight() * 0.5, 0.0);
        VisualFx.spiral(world, minion.getPos(), Math.max(0.35, minion.getWidth() * 0.7), minion.getHeight() * 1.2,
                BubbleParticles.ENERGY_MOTE.of(accent), SPIRAL_MOTES);
        VisualFx.burst(world, center, BubbleParticles.LIGHT_RING.of(accent, RING_SCALE), 1, 0.0, 0.0);
    }
}
