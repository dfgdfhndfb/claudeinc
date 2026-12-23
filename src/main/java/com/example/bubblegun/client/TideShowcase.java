package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.ranger.RangerInput;
import com.example.bubblegun.client.ranger.RangerSpecialVfx;
import com.example.bubblegun.client.tide.TidalBreakerVfx;
import com.example.bubblegun.client.tide.TideBowVfx;
import com.example.bubblegun.client.warrior.WarriorInput;
import com.example.bubblegun.ultimate.UltimateArena;
import com.example.bubblegun.warrior.tide.TideStage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The tide weapons' part of the CI client run ({@link SmokeWorldRun}), played as a player would with the real
 * inputs in a fresh arena, three practice dummies ahead: the Tidal Breaker's light combo, heavy blow, Ocean Pressure
 * on its core, the charge's whirlpool and Ocean Breaker, Tidal Impact; then the Divine Tidebreaker's equip splash,
 * its three arrows by the draw (tide, prismatic, abyssal), the five charge stages seen from the front, the full-draw
 * spear and the Oceanic Cataclysm, a charge held too long spilling back, Leviathan Tide; then the hammer again for
 * full pressure, a landing wave and World Tidebreaker. The camera follows from behind the player (third person),
 * turning to face them for the close-ups. Shots are named {@code tide_*}; a hammer or bow whose moments never reach
 * this client is a problem the run fails on.
 */
@Environment(EnvType.CLIENT)
final class TideShowcase {

    /** Ticks for a fresh arena to be built and settle. */
    private static final int ARENA_WAIT = 40;
    /** Where the player stands for the hammer and for the bow, blocks before the arena's centre (−z). */
    private static final double HAMMER_STAND = 7.0;
    private static final double BOW_STAND = 16.0;
    /** The dummies stand this far before the centre, this far apart across. */
    private static final double DUMMY_LINE = 4.0;
    private static final double DUMMY_GAP = 1.4;
    /** The camera's pitch for the hammer, for the bow and for World Tidebreaker, degrees down. */
    private static final float HAMMER_PITCH = 14.0f;
    private static final float BOW_PITCH = 4.0f;
    private static final float WORLD_PITCH = 30.0f;
    /** How high the player is lifted for the landing wave, blocks (a fall of three or more makes one). */
    private static final int LANDING_LIFT = 5;
    private static final String DUMMY = "summon minecraft:husk %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,"
            + "Silent:1b,Rotation:[180f,0f],Tags:[\"bubblegun_tide_dummy\"],Health:2000f,"
            + "attributes:[{id:\"minecraft:generic.max_health\",base:2000d}]}";

    /** One thing done {@code tick} ticks into the showcase. */
    private record Beat(int tick, Consumer<Run> action) {
    }

    /** What a beat can do. */
    private record Run(MinecraftClient client, ClientPlayerEntity player, Consumer<String> screenshot,
                       Consumer<String> command, Vec3d centre) {
    }

    private static final List<Beat> BEATS = beats();
    private static final int LAST_TICK = BEATS.stream().mapToInt(Beat::tick).max().orElse(0);

    private static int tick;
    private static boolean done;
    @Nullable
    private static Vec3d centre;
    private static boolean leviathanSeen;

    private TideShowcase() {
    }

    /**
     * Runs one tick of the showcase.
     *
     * @param screenshot takes a screenshot by name
     * @param command    runs a command as the player
     * @param problems   where problems are added
     * @return whether it is over
     */
    static boolean tick(MinecraftClient client, Consumer<String> screenshot, Consumer<String> command,
                        List<String> problems) {
        ClientPlayerEntity player = client.player;
        if (done) {
            return true;
        }
        if (player == null || client.world == null) {
            return false;
        }
        tick++;
        if (tick == 1) {
            command.accept("bubblegun ultimate arena");
            return false;
        }
        if (tick == ARENA_WAIT) {
            BlockPos built = UltimateArena.centre(client.world.getRegistryKey().getValue().toString());
            if (built == null) {
                problems.add("no arena for the tide weapons' showcase");
                done = true;
                return true;
            }
            centre = Vec3d.ofBottomCenter(built);
            client.options.hudHidden = true;
        }
        Vec3d origin = centre;
        if (origin == null) {
            return false;
        }
        Run run = new Run(client, player, screenshot, command, origin);
        for (Beat beat : BEATS) {
            if (beat.tick() == tick) {
                beat.action().accept(run);
            }
        }
        if (tick > LEVIATHAN_FROM && tick < LEVIATHAN_TO && RangerSpecialVfx.get().count() > 0) {
            leviathanSeen = true;
        }
        if (tick >= LAST_TICK) {
            check(problems);
            release(client);
            client.options.hudHidden = false;
            client.options.setPerspective(Perspective.FIRST_PERSON);
            done = true;
        }
        return done;
    }

    // ------------------------------------------------------------------------------------------- The script.

    /** The Leviathan Tide's window, ticks into the showcase. */
    private static final int LEVIATHAN_FROM = 820;
    private static final int LEVIATHAN_TO = 990;

    private static List<Beat> beats() {
        List<Beat> beats = new ArrayList<>();
        // The hammer: a light combo, the heavy blow, pressure, the charge and Ocean Breaker, Tidal Impact.
        int h = ARENA_WAIT + 4;
        beats.add(new Beat(h, run -> {
            stand(run, HAMMER_STAND, HAMMER_PITCH, Perspective.THIRD_PERSON_BACK);
            dummies(run);
            run.command().accept("item replace entity @s weapon.mainhand with bubblegun:tidal_breaker");
        }));
        int[] combo = {h + 30, h + 48, h + 66, h + 86};
        for (int at : combo) {
            beats.add(new Beat(at, run -> WarriorInput.onAttack(run.client())));
        }
        shot(beats, h + 36, "tide_hammer_light_swing");
        shot(beats, h + 72, "tide_hammer_splash");
        shot(beats, h + 100, "tide_hammer_heavy_wave");
        beats.add(new Beat(h + 108, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_FRONT)));
        shot(beats, h + 112, "tide_hammer_pressure");
        beats.add(new Beat(h + 116, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK)));
        beats.add(new Beat(h + 122, run -> run.client().options.useKey.setPressed(true)));
        shot(beats, h + 140, "tide_hammer_charge");
        shot(beats, h + 160, "tide_hammer_charge_full");
        beats.add(new Beat(h + 164, run -> run.client().options.useKey.setPressed(false)));
        shot(beats, h + 170, "tide_ocean_breaker");
        shot(beats, h + 182, "tide_ocean_breaker_wave");
        shot(beats, h + 200, "tide_ocean_breaker_end");
        press(beats, h + 216, MopInput::abilityKey);
        shot(beats, h + 222, "tide_tidal_raise");
        shot(beats, h + 236, "tide_tidal_impact");
        shot(beats, h + 250, "tide_tidal_jets");
        shot(beats, h + 276, "tide_tidal_film");
        // The bow, while the hammer's special cools down.
        int b = h + 300;
        beats.add(new Beat(b, run -> {
            stand(run, BOW_STAND, BOW_PITCH, Perspective.THIRD_PERSON_FRONT);
            run.command().accept("item replace entity @s weapon.mainhand with bubblegun:divine_tidebreaker");
        }));
        shot(beats, b + 6, "tide_bow_equip");
        beats.add(new Beat(b + 12, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK)));
        draw(beats, b + 20, 8);
        shot(beats, b + 31, "tide_arrow_flight");
        shot(beats, b + 40, "tide_arrow_hit");
        draw(beats, b + 55, 16);
        shot(beats, b + 74, "tide_prismatic_flight");
        shot(beats, b + 82, "tide_prismatic_blast");
        draw(beats, b + 100, 29);
        shot(beats, b + 132, "tide_abyssal_flight");
        shot(beats, b + 138, "tide_abyssal_hit");
        // The five stages from the front, then the spear and the cataclysm from behind.
        int s = b + 160;
        beats.add(new Beat(s - 2, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_FRONT)));
        draw(beats, s, 46);
        String[] stages = {"condensation", "bubbles", "compression", "abyssal", "divine"};
        int[] stageShots = {4, 10, 17, 23, 30};
        for (int index = 0; index < stages.length; index++) {
            shot(beats, s + stageShots[index], "tide_bow_stage_" + stages[index]);
        }
        shot(beats, s + 40, "tide_bow_max_charge");
        beats.add(new Beat(s + 43, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK)));
        shot(beats, s + 49, "tide_spear_flight");
        shot(beats, s + 56, "tide_cataclysm_compress");
        shot(beats, s + 64, "tide_cataclysm_burst");
        shot(beats, s + 76, "tide_cataclysm_secondary");
        shot(beats, s + 92, "tide_cataclysm_column");
        shot(beats, s + 140, "tide_cataclysm_foam");
        // A charge held too long spills back to Abyssal Pressure.
        int o = s + 170;
        draw(beats, o, 100);
        beats.add(new Beat(o + 86, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_FRONT)));
        shot(beats, o + 95, "tide_bow_spill");
        beats.add(new Beat(o + 102, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK)));
        // Leviathan Tide: a full draw, then the special.
        int l = LEVIATHAN_FROM;
        draw(beats, l, 40);
        press(beats, l + 36, RangerInput::specialKey);
        shot(beats, l + 42, "tide_leviathan_form");
        shot(beats, l + 56, "tide_leviathan_emerge");
        shot(beats, l + 74, "tide_leviathan_swim");
        shot(beats, l + 96, "tide_leviathan_pass");
        shot(beats, l + 112, "tide_leviathan_jaws");
        shot(beats, l + 132, "tide_leviathan_break");
        shot(beats, l + 156, "tide_leviathan_foam");
        // The hammer again: full pressure, a landing wave and World Tidebreaker.
        int w = LEVIATHAN_TO;
        beats.add(new Beat(w, run -> {
            stand(run, HAMMER_STAND, HAMMER_PITCH, Perspective.THIRD_PERSON_BACK);
            run.command().accept("item replace entity @s weapon.mainhand with bubblegun:tidal_breaker");
        }));
        int[] fullCombo = {w + 30, w + 48, w + 66, w + 86, w + 118};
        for (int at : fullCombo) {
            beats.add(new Beat(at, run -> WarriorInput.onAttack(run.client())));
        }
        beats.add(new Beat(w + 128, run -> run.client().options.setPerspective(Perspective.THIRD_PERSON_FRONT)));
        shot(beats, w + 132, "tide_hammer_pressure_full");
        beats.add(new Beat(w + 136, run -> {
            run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK);
            run.command().accept("tp @s ~ ~" + LANDING_LIFT + " ~");
        }));
        shot(beats, w + 154, "tide_hammer_landing_wave");
        beats.add(new Beat(w + 166, run -> stand(run, HAMMER_STAND, WORLD_PITCH, Perspective.THIRD_PERSON_BACK)));
        beats.add(new Beat(w + 170, run -> run.client().options.sneakKey.setPressed(true)));
        press(beats, w + 173, MopInput::abilityKey);
        beats.add(new Beat(w + 178, run -> run.client().options.sneakKey.setPressed(false)));
        shot(beats, w + 190, "tide_world_raise");
        shot(beats, w + 208, "tide_world_gather");
        shot(beats, w + 216, "tide_world_slam");
        shot(beats, w + 226, "tide_world_ring");
        shot(beats, w + 248, "tide_world_columns");
        shot(beats, w + 276, "tide_world_blasts");
        shot(beats, w + 320, "tide_world_zone");
        beats.add(new Beat(w + 340, run -> {
            run.command().accept("kill @e[type=minecraft:husk,tag=bubblegun_tide_dummy]");
            run.command().accept("item replace entity @s weapon.mainhand with minecraft:air");
        }));
        beats.sort(Comparator.comparingInt(Beat::tick));
        return List.copyOf(beats);
    }

    private static void shot(List<Beat> beats, int at, String name) {
        beats.add(new Beat(at, run -> run.screenshot().accept(name)));
    }

    /** Holds the attack key for {@code ticks} ticks from {@code at}: a ranger bow's draw and release. */
    private static void draw(List<Beat> beats, int at, int ticks) {
        beats.add(new Beat(at, run -> run.client().options.attackKey.setPressed(true)));
        beats.add(new Beat(at + ticks, run -> run.client().options.attackKey.setPressed(false)));
    }

    /** Presses a key once (as a key press, counted by the binding) and holds it for two ticks. */
    private static void press(List<Beat> beats, int at, Supplier<KeyBinding> key) {
        beats.add(new Beat(at, run -> {
            KeyBinding binding = key.get();
            if (binding != null) {
                KeyBinding.onKeyPressed(KeyBindingHelper.getBoundKeyOf(binding));
                binding.setPressed(true);
            }
        }));
        beats.add(new Beat(at + 2, run -> {
            KeyBinding binding = key.get();
            if (binding != null) {
                binding.setPressed(false);
            }
        }));
    }

    /** Puts the player on the arena's axis {@code back} blocks before the centre, facing it, seen from a camera. */
    private static void stand(Run run, double back, float pitch, Perspective perspective) {
        run.client().options.setPerspective(perspective);
        Vec3d feet = run.centre().add(0.0, 0.0, -back);
        run.command().accept(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f 0 %.1f", feet.x, feet.y, feet.z,
                pitch));
    }

    /** Three practice dummies in a row before the centre, facing the player. */
    private static void dummies(Run run) {
        for (int index = -1; index <= 1; index++) {
            Vec3d at = run.centre().add(index * DUMMY_GAP, 0.0, -DUMMY_LINE);
            run.command().accept(String.format(Locale.ROOT, DUMMY, at.x, at.y, at.z));
        }
    }

    /** Lets go of every key the showcase pressed. */
    private static void release(MinecraftClient client) {
        client.options.attackKey.setPressed(false);
        client.options.useKey.setPressed(false);
        client.options.sneakKey.setPressed(false);
    }

    /** The moments the run must have seen; what was seen is logged either way. */
    private static void check(List<String> problems) {
        TidalBreakerVfx hammer = TidalBreakerVfx.get();
        List<String> heard = new ArrayList<>();
        for (TideStage stage : TideStage.values()) {
            if (hammer.heard(stage)) {
                heard.add(stage.name().toLowerCase(Locale.ROOT));
            }
        }
        BubbleGunMod.LOGGER.info("Tide showcase: hammer moments {}, arrows {}, leviathan {}", heard,
                TideBowVfx.get().flown(), leviathanSeen ? "seen" : "not seen");
        if (heard.isEmpty()) {
            problems.add("the Tidal Breaker's moments never reached the client");
        }
        if (TideBowVfx.get().flown().isEmpty()) {
            problems.add("no Divine Tidebreaker arrow was seen flying");
        }
        if (!leviathanSeen) {
            problems.add("Leviathan Tide was never staged");
        }
    }
}
