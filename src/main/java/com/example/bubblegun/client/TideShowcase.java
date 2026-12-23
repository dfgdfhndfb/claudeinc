package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.ranger.LeviathanRenderer;
import com.example.bubblegun.client.ranger.RangerInput;
import com.example.bubblegun.client.ranger.RangerSpecialVfx;
import com.example.bubblegun.client.tide.TidalBreakerVfx;
import com.example.bubblegun.client.tide.TideBowVfx;
import com.example.bubblegun.client.warrior.WarriorInput;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import com.example.bubblegun.ranger.entity.LeviathanEntity;
import com.example.bubblegun.ultimate.UltimateArena;
import com.example.bubblegun.warrior.tide.TideStage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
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
    /** Ticks the Leviathan's entity was in this client's world during its window. */
    private static int leviathanTicks;
    /** Where the dragon's head was last seen and which way it swam (the foam is filmed after it is gone). */
    @Nullable
    private static Vec3d lastDragonHead;
    private static Vec3d lastDragonForward = new Vec3d(0.0, 0.0, 1.0);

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
        if (tick > LEVIATHAN_FROM && tick < LEVIATHAN_TO) {
            for (Entity entity : client.world.getEntities()) {
                if (entity instanceof LeviathanEntity) {
                    leviathanTicks++;
                    break;
                }
            }
        }
        if (tick >= LAST_TICK) {
            check(problems);
            release(client);
            client.setCameraEntity(player);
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
    /** The side camera's tag, how far beside the dragon it stands, how high above it, how far back along it. */
    private static final String SIDE_CAMERA = "bubblegun_tide_camera";
    private static final double SIDE_CAMERA_DISTANCE = 14.0;
    private static final double SIDE_CAMERA_RISE = 3.0;
    private static final double SIDE_CAMERA_BACK = 4.0;
    /** Ticks between moving the side camera and the shot (the marker glides there over three). */
    private static final int SIDE_CAMERA_LEAD = 4;
    /** How far from the player the side camera may be found, blocks. */
    private static final double SIDE_CAMERA_SEARCH = 48.0;
    /** The dragon's swim, blocks a tick ({@code LeviathanTide.SPEED}): where it will be when the shot is taken. */
    private static final double SWIM_SPEED = 1.1;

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
        // The dragon swims straight away from a camera behind the shooter (end on, hidden by the player): its shots
        // are taken from a camera beside it instead, moved along with it before each one.
        beats.add(new Beat(l + 30, TideShowcase::summonSideCamera));
        // After the draw is let go (l + 40), so the shooter's own inputs ran with their own view.
        beats.add(new Beat(l + 41, TideShowcase::lookFromSideCamera));
        String[] leviathanShots = {"form", "emerge", "swim", "pass", "jaws", "break", "foam"};
        int[] leviathanAt = {42, 56, 74, 96, 112, 132, 156};
        for (int index = 0; index < leviathanShots.length; index++) {
            beats.add(new Beat(l + leviathanAt[index] - SIDE_CAMERA_LEAD, TideShowcase::placeSideCamera));
            shot(beats, l + leviathanAt[index], "tide_leviathan_" + leviathanShots[index]);
        }
        beats.add(new Beat(l + 160, TideShowcase::dropSideCamera));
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

    // ------------------------------------------------------------------------------------ The side camera.

    /** Summons the side camera: an invisible marker the view is moved to while the Leviathan is filmed. */
    private static void summonSideCamera(Run run) {
        Vec3d head = run.player().getEyePos().add(run.player().getRotationVector().multiply(2.0));
        Vec3d at = sideCameraSpot(head, horizontal(run.player().getRotationVector()));
        run.command().accept(String.format(Locale.ROOT, "summon minecraft:armor_stand %.2f %.2f %.2f "
                + "{Marker:1b,Invisible:1b,NoGravity:1b,Silent:1b,Tags:[\"%s\"]}", at.x, at.y, at.z, SIDE_CAMERA));
    }

    /** Looks through the side camera (first person from it; the player stays in their pose and is drawn). */
    private static void lookFromSideCamera(Run run) {
        ArmorStandEntity camera = sideCamera(run);
        if (camera == null) {
            BubbleGunMod.LOGGER.warn("Tide showcase: no side camera for Leviathan Tide, filming from behind");
            return;
        }
        run.client().setCameraEntity(camera);
        run.client().options.setPerspective(Perspective.FIRST_PERSON);
    }

    /**
     * Moves the side camera beside the dragon (or where it forms, before it is there), a little ahead of where it
     * will be when the shot is taken, looking at the middle of its body.
     */
    private static void placeSideCamera(Run run) {
        Vec3d head = run.player().getEyePos().add(run.player().getRotationVector().multiply(2.0));
        Vec3d forward = horizontal(run.player().getRotationVector());
        if (lastDragonHead != null) {
            head = lastDragonHead;
            forward = lastDragonForward;
        }
        LeviathanEntity dragon = nearestDragon(run);
        if (dragon != null) {
            head = dragon.getPos();
            List<Vec3d> body = dragon.bodySegments();
            if (!body.isEmpty() && head.squaredDistanceTo(body.get(0)) > 1.0e-4) {
                forward = horizontal(head.subtract(body.get(0)));
            }
            lastDragonHead = head;
            lastDragonForward = forward;
            if (dragon.phase() == LeviathanPhase.SWIM) {
                head = head.add(forward.multiply(SWIM_SPEED * SIDE_CAMERA_LEAD));
            }
        }
        Vec3d at = sideCameraSpot(head, forward);
        Vec3d target = head.subtract(forward.multiply(SIDE_CAMERA_BACK));
        Vec3d look = target.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(look.y, look.horizontalLength()));
        run.command().accept(String.format(Locale.ROOT, "tp @e[type=minecraft:armor_stand,tag=%s,limit=1] "
                + "%.2f %.2f %.2f %.1f %.1f", SIDE_CAMERA, at.x, at.y, at.z, yaw, pitch));
        if (dragon != null) {
            BubbleGunMod.LOGGER.info(String.format(Locale.ROOT, "Tide showcase: Leviathan %s at (%.1f, %.1f, %.1f), "
                    + "%d segments, camera %.1f blocks away", dragon.phase(), dragon.getX(), dragon.getY(),
                    dragon.getZ(), dragon.bodySegments().size(), at.distanceTo(head)));
        } else {
            BubbleGunMod.LOGGER.info("Tide showcase: no Leviathan in the client world yet");
        }
    }

    /** Back to the player's own view; the side camera is removed. */
    private static void dropSideCamera(Run run) {
        run.client().setCameraEntity(run.player());
        run.client().options.setPerspective(Perspective.THIRD_PERSON_BACK);
        run.command().accept("kill @e[type=minecraft:armor_stand,tag=" + SIDE_CAMERA + "]");
    }

    /** Where the side camera stands for a dragon's head at {@code head} swimming along {@code forward}. */
    private static Vec3d sideCameraSpot(Vec3d head, Vec3d forward) {
        Vec3d side = forward.crossProduct(new Vec3d(0.0, 1.0, 0.0)).normalize();
        return head.add(side.multiply(SIDE_CAMERA_DISTANCE)).subtract(forward.multiply(SIDE_CAMERA_BACK))
                .add(0.0, SIDE_CAMERA_RISE, 0.0);
    }

    /** A direction flattened onto the ground, unit length (+z if it points straight up or down). */
    private static Vec3d horizontal(Vec3d direction) {
        Vec3d flat = new Vec3d(direction.x, 0.0, direction.z);
        return flat.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
    }

    /** The side camera as this client sees it (marker armour stands carry no tags here: the nearest marker). */
    @Nullable
    private static ArmorStandEntity sideCamera(Run run) {
        ArmorStandEntity found = null;
        double best = SIDE_CAMERA_SEARCH * SIDE_CAMERA_SEARCH;
        for (Entity entity : run.client().world.getEntities()) {
            if (entity instanceof ArmorStandEntity stand && stand.isMarker() && stand.isInvisible()) {
                double distance = stand.squaredDistanceTo(run.player());
                if (distance < best) {
                    best = distance;
                    found = stand;
                }
            }
        }
        return found;
    }

    /** The dragon nearest the player, or null. */
    @Nullable
    private static LeviathanEntity nearestDragon(Run run) {
        LeviathanEntity found = null;
        double best = Double.MAX_VALUE;
        for (Entity entity : run.client().world.getEntities()) {
            if (entity instanceof LeviathanEntity dragon && !dragon.isRemoved()) {
                double distance = dragon.squaredDistanceTo(run.player());
                if (distance < best) {
                    best = distance;
                    found = dragon;
                }
            }
        }
        return found;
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
        BubbleGunMod.LOGGER.info("Tide showcase: hammer moments {}, arrows {}, leviathan {} (its entity here {} "
                + "ticks, its model drawn in {} frames)", heard, TideBowVfx.get().flown(),
                leviathanSeen ? "seen" : "not seen", leviathanTicks, LeviathanRenderer.framesDrawn());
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
