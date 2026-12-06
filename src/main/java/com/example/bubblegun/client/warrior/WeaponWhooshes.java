package com.example.bubblegun.client.warrior;

import com.example.bubblegun.ModSounds;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Weapon whoosh audio: the air every warrior blow cuts, heard as the blade passes. Played on every client from
 * the moves it already shows (no packets), timed to each blow of a move so the sound's loudest moment meets the
 * blade at the target, for every player in earshot. Each weapon has its own voice (a quick blade's short whistle,
 * a long blade's singing sweep, a heavy weapon's deep roar, a scythe's reaping hiss, a whipped chain, a fist's
 * puff, a whip's crack), spins whirr, and heavy charged blows and specials add a low surge. Loudness and pitch
 * follow the weapon's weight, the kind of move, its charge and how fast the blade really travels (read from its
 * animation): a quick blow is short and sharp, a slow heavy one deep and long. Every sound has several takes and
 * its pitch and loudness vary a little, so no two swings sound alike. A held charge hums, swelling as it fills.
 */
@Environment(EnvType.CLIENT)
public final class WeaponWhooshes {

    /** The voice of one weapon's swings. */
    private enum Voice {
        SHORT(ModSounds.WHOOSH_SHORT, 1.0f),
        LONG(ModSounds.WHOOSH_LONG, 3.0f),
        HEAVY(ModSounds.WHOOSH_HEAVY, 4.0f),
        CUT(ModSounds.WHOOSH_CUT, 0.5f),
        SPIN(ModSounds.WHOOSH_SPIN, 3.0f),
        SCYTHE(ModSounds.WHOOSH_SCYTHE, 3.0f),
        CHAIN(ModSounds.WHOOSH_CHAIN, 2.0f),
        LOW(ModSounds.WHOOSH_LOW, 6.0f),
        PUNCH(ModSounds.WHOOSH_PUNCH, 0.5f),
        /** Its crack comes 0.3 s in, half a tick before the lash's tip snaps straight. */
        WHIP(ModSounds.WHOOSH_WHIP, 5.5f);

        private final SoundEvent sound;
        /** Ticks from the sound's start to its loudest moment, so it is started that long before the blow. */
        private final float lead;

        Voice(SoundEvent sound, float lead) {
            this.sound = sound;
            this.lead = lead;
        }
    }

    /**
     * A weapon's voice.
     *
     * @param swing  its ordinary swings
     * @param quick  its fastest blows (counters, flurries)
     * @param pitch  its base pitch (bigger weapons lower)
     */
    private record Profile(Voice swing, Voice quick, float pitch) {
    }

    private static final Map<String, Profile> PROFILES = Map.ofEntries(
            Map.entry("abyssal_glaive", new Profile(Voice.LONG, Voice.CUT, 1.0f)),
            Map.entry("dragon_slayer", new Profile(Voice.HEAVY, Voice.LONG, 0.82f)),
            Map.entry("twin_abyss_blades", new Profile(Voice.SHORT, Voice.CUT, 1.12f)),
            Map.entry("royal_chakrams", new Profile(Voice.SPIN, Voice.SHORT, 1.15f)),
            Map.entry("cataclysm_maul", new Profile(Voice.HEAVY, Voice.HEAVY, 0.72f)),
            Map.entry("serpent_chainblade", new Profile(Voice.CHAIN, Voice.SHORT, 1.0f)),
            Map.entry("eclipse_scythe", new Profile(Voice.SCYTHE, Voice.CUT, 1.0f)),
            Map.entry("quadruple_reaper", new Profile(Voice.SCYTHE, Voice.CUT, 0.94f)),
            Map.entry("titanbreaker_axe", new Profile(Voice.HEAVY, Voice.CUT, 0.92f)),
            Map.entry("bubblebreaker_gauntlets", new Profile(Voice.PUNCH, Voice.PUNCH, 1.05f)),
            Map.entry("worldsplitter_greatblade", new Profile(Voice.HEAVY, Voice.LONG, 0.86f)),
            Map.entry("bubble_tamer", new Profile(Voice.WHIP, Voice.WHIP, 1.1f)),
            Map.entry("serpent_lash", new Profile(Voice.WHIP, Voice.WHIP, 1.04f)),
            Map.entry("jellyfish_tendril", new Profile(Voice.WHIP, Voice.WHIP, 1.16f)),
            Map.entry("rainbow_catastrophe", new Profile(Voice.WHIP, Voice.WHIP, 1.0f)),
            Map.entry("abyssal_chainwhip", new Profile(Voice.CHAIN, Voice.WHIP, 0.82f)),
            Map.entry("dragonheart_whip", new Profile(Voice.WHIP, Voice.WHIP, 0.9f)),
            Map.entry("celestial_ribbon", new Profile(Voice.WHIP, Voice.WHIP, 1.2f)),
            Map.entry("bubble_hydra", new Profile(Voice.WHIP, Voice.WHIP, 0.95f)),
            Map.entry("world_eater_tendril", new Profile(Voice.HEAVY, Voice.WHIP, 0.75f)),
            Map.entry("divine_soapwhip", new Profile(Voice.WHIP, Voice.WHIP, 1.08f)),
            Map.entry("chrono_lash", new Profile(Voice.WHIP, Voice.WHIP, 1.0f)),
            Map.entry("bubble_sovereign", new Profile(Voice.WHIP, Voice.WHIP, 0.88f)),
            Map.entry("marionette_strings", new Profile(Voice.SHORT, Voice.SHORT, 1.3f)),
            Map.entry("bubble_bell", new Profile(Voice.SHORT, Voice.LONG, 1.0f)),
            Map.entry("abyssal_conductor", new Profile(Voice.SHORT, Voice.LONG, 1.1f)),
            Map.entry("eternal_bubble_crown", new Profile(Voice.SHORT, Voice.SHORT, 1.2f)));

    /** The moves whose blows are its fastest. */
    private static final Set<WarriorMove> QUICK_MOVES = Set.of(WarriorMove.COUNTER);
    /** How far a whoosh carries, in blocks (beyond it nothing is played). */
    private static final double HEARING_DISTANCE = 32.0;
    private static final float PITCH_SPREAD = 0.08f;
    private static final float VOLUME_SPREAD = 0.1f;

    /** What has been played of one player's current move. */
    private record Heard(float moveStart, float elapsed) {
    }

    private static final Map<Integer, Heard> HEARD = new HashMap<>();
    private static final Map<Integer, ChargeHum> HUMS = new HashMap<>();

    private WeaponWhooshes() {
    }

    /** Starts listening. Call once from the client entrypoint. */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WeaponWhooshes::tick);
    }

    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || client.player == null || client.isPaused()) {
            HEARD.clear();
            HUMS.clear();
            return;
        }
        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(client.player) > HEARING_DISTANCE * HEARING_DISTANCE) {
                HEARD.remove(player.getId());
                continue;
            }
            listen(client, world, player);
            hum(client, player);
        }
        HEARD.keySet().removeIf(id -> world.getEntityById(id) == null);
        HUMS.values().removeIf(ChargeHum::isDone);
    }

    /** Plays the whooshes of the blows a player's move reached since the last tick. */
    private static void listen(MinecraftClient client, ClientWorld world, AbstractClientPlayerEntity player) {
        WarriorWeaponItem weapon = WarriorAnimations.held(player);
        WarriorAnimations.Playing playing = WarriorAnimations.move(player, 0.0f);
        if (weapon == null || playing == null || !sounding(playing.move())) {
            HEARD.remove(player.getId());
            return;
        }
        WarriorWeaponSpec spec = weapon.spec();
        WarriorWeaponSpec.MoveTiming timing = spec.timing(playing.move());
        Profile profile = PROFILES.get(spec.id());
        if (timing == null || profile == null) {
            return;
        }
        float elapsed = playing.elapsed(player, 0.0f);
        Heard heard = HEARD.get(player.getId());
        float before = heard != null && heard.moveStart() == playing.startAge() ? heard.elapsed() : -1.0e9f;
        HEARD.put(player.getId(), new Heard(playing.startAge(), elapsed));
        WeaponMotion motion = WeaponMotions.of(weapon);
        WeaponMotion.Swing swing = motion.swing(WarriorPoses.input(player, weapon, 0.0f, 0.0f, 0.0f));
        Voice voice = swing.spins() ? Voice.SPIN : QUICK_MOVES.contains(playing.move()) ? profile.quick()
                : profile.swing();
        boolean heavy = spec.weight() == WarriorWeaponSpec.Weight.HEAVY
                && (playing.move() == WarriorMove.CHARGED || playing.move() == WarriorMove.SPECIAL);
        for (int strike = 0; strike < timing.strikes(); strike++) {
            float at = timing.strikeAt(strike);
            if (crossed(before, elapsed, at - voice.lead)) {
                play(client, world, player, voice, profile, spec, playing, swing, strike);
            }
            if (heavy && strike == 0 && crossed(before, elapsed, at - Voice.LOW.lead)) {
                play(client, world, player, Voice.LOW, profile, spec, playing, swing, strike);
            }
        }
    }

    /** Whether a move has blows of its own to whoosh (holding, parrying and cancelling do not). */
    private static boolean sounding(WarriorMove move) {
        return move.combo() || move == WarriorMove.AIR || move == WarriorMove.CHARGED
                || move == WarriorMove.SPECIAL || move == WarriorMove.COUNTER;
    }

    /** Whether a moment was reached between two ticks (or right at the start of the move). */
    private static boolean crossed(float before, float now, float moment) {
        float when = Math.max(0.0f, moment);
        return before < when && now >= when;
    }

    private static void play(MinecraftClient client, ClientWorld world, LivingEntity player, Voice voice,
                             Profile profile, WarriorWeaponSpec spec, WarriorAnimations.Playing playing,
                             WeaponMotion.Swing swing, int strike) {
        Random random = world.getRandom();
        float weight = switch (spec.weight()) {
            case LIGHT -> 0.62f;
            case MEDIUM -> 0.78f;
            case HEAVY -> 0.95f;
        };
        float moveLoudness = switch (playing.move()) {
            case CHARGED -> 1.0f + 0.3f * MathHelper.clamp(playing.power(), 0.0f, 1.0f);
            case SPECIAL -> 1.2f;
            case COUNTER -> 1.1f;
            default -> 1.0f;
        };
        // A faster blade is louder and higher; a slow heavy one deep.
        float speed = MathHelper.clamp(swing.speed(), 0.0f, 6.0f);
        float speedLoudness = MathHelper.clamp(0.65f + 0.15f * speed, 0.65f, 1.3f);
        float speedPitch = MathHelper.clamp(0.88f + 0.05f * speed, 0.85f, 1.2f);
        // Successive blows of one move alternate a little in pitch, like a flurry.
        float flurry = strike % 2 == 0 ? 1.0f : 1.06f;
        float volume = weight * moveLoudness * speedLoudness * VisualConfig.get().effectsVolume()
                * (1.0f + (random.nextFloat() - 0.5f) * 2.0f * VOLUME_SPREAD);
        float pitch = profile.pitch() * speedPitch * flurry
                * (1.0f + (random.nextFloat() - 0.5f) * 2.0f * PITCH_SPREAD);
        if (voice == Voice.LOW) {
            pitch *= 0.9f;
        }
        if (volume <= 0.0f) {
            return;
        }
        world.playSound(client.player, player.getX(), player.getEyeY() - 0.3, player.getZ(), voice.sound,
                SoundCategory.PLAYERS, volume, MathHelper.clamp(pitch, 0.5f, 2.0f));
    }

    /** Starts the hum of a charge a player has begun. */
    private static void hum(MinecraftClient client, AbstractClientPlayerEntity player) {
        if (!WarriorAnimations.charging(player, 0.0f) || VisualConfig.get().effectsVolume() <= 0.0f) {
            return;
        }
        ChargeHum playing = HUMS.get(player.getId());
        if (playing != null && !playing.isDone()) {
            return;
        }
        ChargeHum hum = new ChargeHum(player, player.getRandom());
        HUMS.put(player.getId(), hum);
        client.getSoundManager().play(hum);
    }

    /** The hum of a held charge: following the player, swelling and rising as the charge fills. */
    private static final class ChargeHum extends MovingSoundInstance {

        private final LivingEntity holder;

        ChargeHum(LivingEntity holder, Random random) {
            super(ModSounds.CHARGE_HUM, SoundCategory.PLAYERS, random);
            this.holder = holder;
            this.repeat = true;
            this.repeatDelay = 0;
            this.attenuationType = SoundInstance.AttenuationType.LINEAR;
            this.volume = 0.01f;
            this.pitch = 0.7f;
            follow();
        }

        @Override
        public void tick() {
            if (holder.isRemoved() || !WarriorAnimations.charging(holder, 0.0f)) {
                setDone();
                return;
            }
            float charge = WarriorAnimations.charge(holder, 0.0f);
            this.volume = (0.12f + 0.55f * charge) * VisualConfig.get().effectsVolume();
            this.pitch = 0.7f + 0.7f * charge;
            follow();
        }

        @Override
        public boolean shouldAlwaysPlay() {
            return true;
        }

        private void follow() {
            this.x = holder.getX();
            this.y = holder.getEyeY() - 0.4;
            this.z = holder.getZ();
        }
    }
}
