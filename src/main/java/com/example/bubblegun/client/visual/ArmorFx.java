package com.example.bubblegun.client.visual;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.client.ui.BubbleToast;
import com.example.bubblegun.client.ui.Notices;
import com.example.bubblegun.visual.ArmorVisuals;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The mod's armour on every player in sight. Each piece put on sparkles where it sits; completing a set rings
 * out (a ring of its particles rising round the player, a chime, and a notice card for the wearer); a full set
 * wears a faint aura of its colour drifting up from the wearer, a little livelier for better sets. Auras follow
 * the aura setting, the rest the equipment effects setting.
 */
@Environment(EnvType.CLIENT)
public final class ArmorFx {

    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD,
    };
    /** Where on the body each slot's piece sits, as a share of the height (same order as {@link #SLOTS}). */
    private static final float[] SLOT_HEIGHTS = {0.1f, 0.4f, 0.65f, 0.9f};
    private static final float BASE_AURA_CHANCE = 0.05f;
    private static final float AURA_CHANCE_PER_RANK = 0.025f;
    private static final int PIECE_SPARKS = 5;
    private static final int SET_RING = 16;
    private static final double SET_RING_RADIUS = 0.8;
    /** From this set rank on, the set's notice card shimmers. */
    private static final int PRECIOUS_RANK = 3;

    /** What each player had on at the last tick, slot by slot. */
    private record Worn(Item[] pieces, @Nullable ArmorVisuals.Look set) {
    }

    private static final Map<Integer, Worn> WORN = new HashMap<>();

    private ArmorFx() {
    }

    /** Watches what players wear. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ArmorFx::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null) {
            WORN.clear();
            return;
        }
        if (client.isPaused()) {
            return;
        }
        Set<Integer> present = new HashSet<>();
        VisualConfig config = VisualConfig.get();
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            present.add(player.getId());
            Item[] pieces = new Item[SLOTS.length];
            for (int i = 0; i < SLOTS.length; i++) {
                pieces[i] = player.getEquippedStack(SLOTS[i]).getItem();
            }
            ArmorVisuals.Look set = ArmorVisuals.fullSet(player);
            Worn before = WORN.put(player.getId(), new Worn(pieces, set));
            boolean visible = !player.isInvisible() && !player.isSpectator();
            if (before != null && visible && config.equipmentEffects()) {
                for (int i = 0; i < SLOTS.length; i++) {
                    if (pieces[i] != before.pieces()[i]) {
                        pieceOff(world, player, i, before.pieces()[i]);
                        pieceOn(world, player, i);
                    }
                }
                if (set != null && !set.equals(before.set())) {
                    setComplete(world, player, set);
                }
            }
            // Summoner sets wear their BubbleFX aura instead (SummonerArmorFx).
            if (set != null && set.warrior() && visible && config.auras()) {
                aura(world, player, set);
            }
        }
        WORN.keySet().retainAll(present);
    }

    /** A piece of the mod's armour was put on: it sparkles where it sits. */
    private static void pieceOn(ClientWorld world, AbstractClientPlayerEntity player, int slot) {
        ArmorVisuals.Look look = ArmorVisuals.of(player.getEquippedStack(SLOTS[slot]));
        if (look == null) {
            return;
        }
        Random random = world.getRandom();
        double y = player.getY() + player.getHeight() * SLOT_HEIGHTS[slot];
        for (int i = 0; i < VisualConfig.get().count(PIECE_SPARKS + look.rank()); i++) {
            world.addParticle(BubbleParticles.MAGIC_SPARK.of(ArmorVisuals.color(look, world.getTime()), 0.6f),
                    player.getParticleX(0.6), y + (random.nextDouble() - 0.5) * 0.2, player.getParticleZ(0.6),
                    0.0, 0.03, 0.0);
        }
    }

    /** A piece of the mod's armour was taken off: a little foam falls from where it sat. */
    private static void pieceOff(ClientWorld world, AbstractClientPlayerEntity player, int slot, Item removed) {
        if (ArmorVisuals.of(removed.getDefaultStack()) == null) {
            return;
        }
        Random random = world.getRandom();
        double y = player.getY() + player.getHeight() * SLOT_HEIGHTS[slot];
        for (int i = 0; i < VisualConfig.get().count(PIECE_SPARKS); i++) {
            world.addParticle(random.nextBoolean() ? BubbleParticles.FOAM_FLAKE : BubbleParticles.SOAP_DROPLET,
                    player.getParticleX(0.6), y + (random.nextDouble() - 0.5) * 0.2, player.getParticleZ(0.6),
                    0.0, 0.0, 0.0);
        }
    }

    /** A whole set is on: a ring of its particles rises round the player, with a chime. */
    private static void setComplete(ClientWorld world, AbstractClientPlayerEntity player, ArmorVisuals.Look set) {
        Random random = world.getRandom();
        int count = VisualConfig.get().count(SET_RING + 4 * set.rank());
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2.0 * i / count;
            double x = Math.cos(angle);
            double z = Math.sin(angle);
            world.addParticle(ArmorVisuals.particle(set, random, world.getTime() + i * 8.0f),
                    player.getX() + x * SET_RING_RADIUS, player.getY() + 0.1, player.getZ() + z * SET_RING_RADIUS,
                    x * 0.02, 0.08 + random.nextDouble() * 0.04, z * 0.02);
        }
        world.addParticle(BubbleParticles.LIGHT_RING.of(ArmorVisuals.color(set, world.getTime()), 2.0f),
                player.getX(), player.getY() + player.getHeight() * 0.5, player.getZ(), 0.0, 0.0, 0.0);
        world.playSound(player.getX(), player.getY(), player.getZ(), ModSounds.FX_SET_COMPLETE, SoundCategory.PLAYERS,
                0.5f + 0.08f * set.rank(), 0.95f + 0.05f * set.rank(), false);
        if (player == MinecraftClient.getInstance().player) {
            Notices.add(new BubbleToast(player.getEquippedStack(EquipmentSlot.CHEST),
                    Text.translatable("notice.bubblegun.set_complete"),
                    Text.translatable("armor_set.bubblegun." + set.id()), ArmorVisuals.color(set, world.getTime()),
                    set.rank() >= PRECIOUS_RANK));
        }
    }

    /** The faint aura of a full set, drifting up from the wearer. */
    private static void aura(ClientWorld world, AbstractClientPlayerEntity player, ArmorVisuals.Look set) {
        Random random = world.getRandom();
        if (random.nextFloat() >= BASE_AURA_CHANCE + AURA_CHANCE_PER_RANK * set.rank()) {
            return;
        }
        world.addParticle(ArmorVisuals.particle(set, random, world.getTime()), player.getParticleX(0.7),
                player.getY() + random.nextDouble() * player.getHeight() * 0.9, player.getParticleZ(0.7), 0.0, 0.015,
                0.0);
    }
}
