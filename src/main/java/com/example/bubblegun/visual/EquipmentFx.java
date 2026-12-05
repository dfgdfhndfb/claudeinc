package com.example.bubblegun.visual;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.accessory.AccessoryEffects;
import com.example.bubblegun.accessory.AccessoryRarity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side effects of what players wear. Struck in the mod's armour, a little of its glow (and steel sparks
 * off warrior plate) flies off the chest. Accessories from epic up shed a spark of their rarity's colour now
 * and then (a rainbow one for mythic), so others can see them; slipping a new one into the bag flashes it.
 * Purely visual.
 */
public final class EquipmentFx {

    private static final int CHECK_INTERVAL_TICKS = 10;
    /** Each worn accessory from epic up sheds a spark this often. */
    private static final int SPARK_INTERVAL_TICKS = 20;

    /** The accessories each player wore at the last check. */
    private static final Map<UUID, List<Item>> WORN = new HashMap<>();

    private EquipmentFx() {
    }

    /** Starts the accessory checks. Call once from the common entrypoint. */
    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(EquipmentFx::onServerTick);
    }

    /** Called after a living entity took damage: a player in the mod's armour shows the blow on it. */
    public static void onDamaged(LivingEntity target) {
        if (!(target instanceof PlayerEntity player) || !(player.getWorld() instanceof ServerWorld world)) {
            return;
        }
        ArmorVisuals.Look look = ArmorVisuals.of(player.getEquippedStack(EquipmentSlot.CHEST));
        if (look == null) {
            return;
        }
        Vec3d chest = player.getPos().add(0.0, player.getHeight() * 0.6, 0.0);
        VisualFx.burst(world, chest, BubbleParticles.GLOWING_BUBBLE.of(ArmorVisuals.color(look, world.getTime()),
                0.8f), 2 + look.rank(), 0.25, 0.06);
        if (look.warrior()) {
            VisualFx.burst(world, chest, BubbleParticles.METAL_SPARK, 4, 0.2, 0.25);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        int ticks = server.getTicks();
        if (ticks % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        WORN.keySet().removeIf(id -> server.getPlayerManager().getPlayer(id) == null);
        boolean sparkTime = ticks % SPARK_INTERVAL_TICKS == 0;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            List<ItemStack> worn = AccessoryEffects.worn(player);
            List<Item> items = new ArrayList<>(worn.size());
            for (ItemStack stack : worn) {
                items.add(stack.getItem());
            }
            List<Item> before = WORN.put(player.getUuid(), items);
            if (player.isSpectator() || player.isInvisible()) {
                continue;
            }
            for (ItemStack stack : worn) {
                if (before != null && !before.contains(stack.getItem())) {
                    slippedOn(player, stack);
                }
            }
            if (sparkTime && VisualConfig.get().auras()) {
                for (ItemStack stack : worn) {
                    shimmer(player, stack);
                }
            }
        }
    }

    /** A new accessory in the bag: a flash of its rarity at the player, brighter for rarer ones. */
    private static void slippedOn(ServerPlayerEntity player, ItemStack stack) {
        ServerWorld world = player.getServerWorld();
        AccessoryRarity rarity = RarityVisuals.of(stack);
        int rank = RarityVisuals.rank(rarity);
        Vec3d chest = player.getPos().add(0.0, player.getHeight() * 0.6, 0.0);
        VisualFx.burst(world, chest, BubbleParticles.MAGIC_SPARK.of(RarityVisuals.color(rarity, world.getTime())),
                4 + 2 * rank, 0.3, 0.08);
        if (rarity.glows()) {
            VisualFx.burst(world, chest, BubbleParticles.LIGHT_RING.of(RarityVisuals.color(rarity, world.getTime()),
                    1.6f), 1, 0.0, 0.0);
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.FX_EQUIP,
                SoundCategory.PLAYERS, 0.3f + 0.06f * rank, 1.0f + 0.08f * rank);
    }

    /** A spark off a worn accessory from epic up. */
    private static void shimmer(ServerPlayerEntity player, ItemStack stack) {
        AccessoryRarity rarity = RarityVisuals.of(stack);
        if (rarity.ordinal() < AccessoryRarity.EPIC.ordinal()) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        Vec3d at = player.getPos().add((world.getRandom().nextDouble() - 0.5) * 0.8,
                player.getHeight() * (0.3 + world.getRandom().nextDouble() * 0.6),
                (world.getRandom().nextDouble() - 0.5) * 0.8);
        VisualFx.launch(world, at, BubbleParticles.MAGIC_SPARK.of(RarityVisuals.color(rarity, world.getTime()), 0.6f),
                new Vec3d(0.0, 0.02, 0.0));
    }
}
