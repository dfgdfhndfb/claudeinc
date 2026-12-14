package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.ranger.logic.ShotLooks;
import com.example.bubblegun.ranger.core.RangerEvent;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Plays a ranger weapon's sounds ({@code bubblegun:ranger.<weapon>.<kind>}, DESIGN.md section 7) for what it did.
 * Weapon sounds are played by each client from the events it sees (the shooter's own from prediction), so the
 * shooter hears their shot at once and nobody hears it twice; the server plays only what happens where shots land
 * (hits, criticals, explosions, fields, critters).
 *
 * <p>A few sounds follow a little after their event: a sniper's bolt worked after a shot, a reload's closing click.
 * Those wait in a short queue that is cleared when the world changes.
 */
@Environment(EnvType.CLIENT)
public final class RangerAudio {

    /**
     * Shots are heard this far, blocks (the volume sets the range: 16 blocks per 1.0); rarer weapons louder and
     * further ({@link ShotLooks#volume}).
     */
    private static final float SHOT_VOLUME = 2.0f;
    private static final float HANDLING_VOLUME = 0.7f;
    private static final float PITCH_SPREAD = 0.04f;
    /** A sniper rifle works its bolt this long after a shot, ticks. */
    private static final int BOLT_DELAY_TICKS = 9;

    /** One sound waiting to be played. */
    private record Pending(Entity source, Identifier sound, float volume, float pitch, long at) {
    }

    private static final Map<Identifier, SoundEvent> EVENTS = new HashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();
    @Nullable
    private static ClientWorld world;
    private static long clock;

    private RangerAudio() {
    }

    /**
     * Plays what goes with an event of a weapon.
     *
     * @param shooter who holds it
     * @param power   a shot's draw or charge 0..1
     */
    public static void play(Entity shooter, RangerHeld.Weapon weapon, RangerEvent event, float power) {
        WeaponCategory category = weapon.entry().category();
        float shot = SHOT_VOLUME * ShotLooks.volume(ShotLooks.rank(weapon.entry().rarity()));
        switch (event) {
            case FIRE -> {
                sound(shooter, weapon, "fire", shot, 1.0f);
                if (category == WeaponCategory.SNIPER) {
                    later(shooter, weapon, "bolt", HANDLING_VOLUME, BOLT_DELAY_TICKS);
                }
            }
            case FIRE_CHARGED -> {
                if (category == WeaponCategory.BOW && power < 0.999f) {
                    sound(shooter, weapon, "fire", shot * (0.6f + 0.4f * power), 1.1f - 0.1f * power);
                } else {
                    sound(shooter, weapon, "fire_charged", shot * 1.2f, 1.0f);
                }
                if (category == WeaponCategory.SNIPER) {
                    later(shooter, weapon, "bolt", HANDLING_VOLUME, BOLT_DELAY_TICKS);
                }
            }
            case DRAW_START -> {
                if (category == WeaponCategory.BOW) {
                    sound(shooter, weapon, "draw", HANDLING_VOLUME, 1.0f);
                } else if (category == WeaponCategory.CROSSBOW) {
                    sound(shooter, weapon, "cock", HANDLING_VOLUME, 1.1f);
                }
            }
            case CHARGE_FULL -> sound(shooter, weapon, category == WeaponCategory.BOW ? "full" : "mode",
                    HANDLING_VOLUME, category == WeaponCategory.BOW ? 1.0f : 1.4f);
            case RELOAD_START -> sound(shooter, weapon, "reload", HANDLING_VOLUME, 1.0f);
            case RELOAD_END -> {
                String closing = switch (category) {
                    case BOW -> null;
                    case CROSSBOW -> "close";
                    case PISTOL, RIFLE -> "slide";
                    case SNIPER -> "bolt";
                };
                if (closing != null) {
                    sound(shooter, weapon, closing, HANDLING_VOLUME, 1.0f);
                }
            }
            case EMPTY -> sound(shooter, weapon, "empty", HANDLING_VOLUME, 1.0f);
            case JAM -> sound(shooter, weapon, "empty", HANDLING_VOLUME, 0.7f);
            case MODE_SWITCH -> sound(shooter, weapon, "mode", HANDLING_VOLUME, 1.0f);
            case AMMO_SWITCH -> sound(shooter, weapon, "mode", HANDLING_VOLUME, 1.25f);
            case INSPECT -> sound(shooter, weapon, "inspect", HANDLING_VOLUME, 1.0f);
            case SPECIAL -> sound(shooter, weapon, "fire_charged", shot * 1.3f, 0.85f);
            case EQUIP -> sound(shooter, weapon, "equip", HANDLING_VOLUME, 1.0f);
            case CRITICAL, UNEQUIP, CHARGE_CANCEL -> {
                // A critical hit is heard where it lands (the server plays it); putting a weapon away or easing a
                // draw off makes no sound of its own.
            }
        }
    }

    /** Plays queued sounds whose time has come; called every client tick. */
    public static void tick(MinecraftClient client) {
        if (client.world != world) {
            world = client.world;
            PENDING.clear();
        }
        if (world == null || client.isPaused()) {
            return;
        }
        clock++;
        Iterator<Pending> pending = PENDING.iterator();
        while (pending.hasNext()) {
            Pending next = pending.next();
            if (next.source().isRemoved()) {
                pending.remove();
            } else if (next.at() <= clock) {
                pending.remove();
                at(next.source(), next.sound(), next.volume(), next.pitch());
            }
        }
    }

    /** Forgets queued sounds (joining a world). */
    public static void clear() {
        PENDING.clear();
    }

    /** The sound of a weapon's kind of event. */
    public static Identifier weaponSound(RangerHeld.Weapon weapon, String kind) {
        return id("ranger." + weapon.id() + "." + kind);
    }

    private static void sound(Entity shooter, RangerHeld.Weapon weapon, String kind, float volume, float pitch) {
        at(shooter, weaponSound(weapon, kind), volume, pitch);
    }

    private static void later(Entity shooter, RangerHeld.Weapon weapon, String kind, float volume, int ticks) {
        PENDING.add(new Pending(shooter, weaponSound(weapon, kind), volume, 1.0f, clock + ticks));
    }

    /** Plays a sound at an entity (the mod's effects volume applies to it in {@code SoundSystemMixin}). */
    public static void at(Entity source, Identifier sound, float volume, float pitch) {
        ClientWorld here = MinecraftClient.getInstance().world;
        if (here == null || !(volume > 0.0f) || VisualConfig.get().effectsVolume() <= 0.0f) {
            return;
        }
        Random random = here.getRandom();
        float varied = pitch * (1.0f + (random.nextFloat() - 0.5f) * 2.0f * PITCH_SPREAD);
        here.playSound(source.getX(), source.getEyeY() - 0.2, source.getZ(), event(sound), SoundCategory.PLAYERS,
                volume, Math.max(0.5f, Math.min(2.0f, varied)), false);
    }

    /** A sound event by id, made once (the client plays sounds by id; they need not be registered here). */
    private static SoundEvent event(Identifier sound) {
        return EVENTS.computeIfAbsent(sound, SoundEvent::of);
    }

    private static Identifier id(String path) {
        return Identifier.of(BubbleGunMod.MOD_ID, path);
    }
}
