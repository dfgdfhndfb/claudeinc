package com.example.bubblegun.visual;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.accessory.AccessoryRarity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Picking up one of the mod's items, by rarity: a few sparks for common things; from rare up a ring of light
 * and a chime; legendary and mythic items play a short sequence over half a second (a ring at the feet, a
 * spiral of gold or of the rainbow rising round the player, a crown of sparks and a second ring overhead) with
 * their own fanfare and a notice card naming the find. Purely visual.
 */
public final class PickupFx {

    /** Ticks between the steps of the legendary sequence. */
    private static final int STEP_TICKS = 4;
    private static final double SPIRAL_RADIUS = 0.7;
    private static final int SPIRAL_SPARKS = 18;

    /** One step of a running sequence. */
    private record Step(ServerPlayerEntity player, AccessoryRarity rarity, int stage, long dueTick) {
    }

    private static final List<Step> PENDING = new ArrayList<>();

    private PickupFx() {
    }

    /** Runs the sequences. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(PickupFx::onServerTick);
    }

    /**
     * {@code player} just picked up {@code stack} (a copy of what was picked up).
     *
     * @param stack what was picked up; nothing is shown unless it is one of the mod's items
     */
    public static void onPickup(ServerPlayerEntity player, ItemStack stack) {
        if (!RarityVisuals.isModItem(stack)) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        AccessoryRarity rarity = RarityVisuals.of(stack);
        int rank = RarityVisuals.rank(rarity);
        int color = RarityVisuals.color(rarity, world.getTime());
        Vec3d chest = chest(player);
        VisualFx.burst(world, chest, BubbleParticles.MAGIC_SPARK.of(color, 0.6f), 2 + 2 * rank, 0.3, 0.06);
        if (rarity.glows()) {
            step(new Step(player, rarity, 0, world.getTime()));
            PENDING.add(new Step(player, rarity, 1, world.getTime() + STEP_TICKS));
            PENDING.add(new Step(player, rarity, 2, world.getTime() + 2L * STEP_TICKS));
            world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.FX_PICKUP_LEGENDARY,
                    SoundCategory.PLAYERS, 0.9f, rarity == AccessoryRarity.MYTHIC ? 1.15f : 1.0f);
            ServerPlayNetworking.send(player, new NoticePayload(NoticePayload.Kind.TREASURE, stack.copyWithCount(1),
                    Text.translatable("notice.bubblegun.treasure." + rarity.asString()), stack.getName()));
        } else if (rank >= AccessoryRarity.RARE.ordinal()) {
            VisualFx.burst(world, chest, BubbleParticles.LIGHT_RING.of(color, 1.4f), 1, 0.0, 0.0);
            world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.FX_PICKUP,
                    SoundCategory.PLAYERS, 0.5f, rank >= AccessoryRarity.EPIC.ordinal() ? 1.2f : 1.0f);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        Iterator<Step> iterator = PENDING.iterator();
        List<Step> due = new ArrayList<>();
        while (iterator.hasNext()) {
            Step step = iterator.next();
            if (step.player().isRemoved()) {
                iterator.remove();
            } else if (step.player().getServerWorld().getTime() >= step.dueTick()) {
                due.add(step);
                iterator.remove();
            }
        }
        due.forEach(PickupFx::step);
    }

    /** One step of the legendary sequence: a ring at the feet, a rising spiral, a crown overhead. */
    private static void step(Step step) {
        ServerPlayerEntity player = step.player();
        ServerWorld world = player.getServerWorld();
        boolean mythic = step.rarity() == AccessoryRarity.MYTHIC;
        int color = RarityVisuals.color(step.rarity(), world.getTime());
        switch (step.stage()) {
            case 0 -> {
                VisualFx.burst(world, player.getPos().add(0.0, 0.2, 0.0), BubbleParticles.LIGHT_RING.of(color, 2.6f),
                        1, 0.0, 0.0);
                VisualFx.ring(world, player.getPos().add(0.0, 0.1, 0.0), SPIRAL_RADIUS,
                        BubbleParticles.MAGIC_SPARK.of(color, 0.7f), 10, 0.05);
            }
            case 1 -> {
                int count = VisualConfig.get().count(SPIRAL_SPARKS);
                for (int i = 0; i < count; i++) {
                    double share = count == 1 ? 0.0 : i / (double) (count - 1);
                    double angle = share * Math.PI * 4.0;
                    Vec3d at = player.getPos().add(Math.cos(angle) * SPIRAL_RADIUS, share * player.getHeight(),
                            Math.sin(angle) * SPIRAL_RADIUS);
                    int sparkColor = mythic ? VisualPalette.rainbow((float) share) : color;
                    VisualFx.launch(world, at, BubbleParticles.MAGIC_SPARK.of(sparkColor, 0.8f),
                            new Vec3d(0.0, 0.04, 0.0));
                }
            }
            default -> {
                Vec3d crown = player.getPos().add(0.0, player.getHeight() + 0.4, 0.0);
                VisualFx.burst(world, crown, BubbleParticles.LIGHT_RING.of(color, 1.8f), 1, 0.0, 0.0);
                VisualFx.burst(world, crown, BubbleParticles.MAGIC_SPARK.of(color), 10, 0.25, 0.12);
                VisualFx.burst(world, crown, BubbleParticles.GLOWING_BUBBLE.of(VisualPalette.FOAM_WHITE, 2.0f), 1,
                        0.0, 0.0);
            }
        }
    }

    private static Vec3d chest(ServerPlayerEntity player) {
        return player.getPos().add(0.0, player.getHeight() * 0.6, 0.0);
    }
}
