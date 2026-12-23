package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.ultimate.expansion.ExpansionVfx;
import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The expansion's part of the CI client run ({@link SmokeWorldRun}): for each of the four late-game ultimates it
 * builds a fresh arena, places the camera where the ability is best seen (behind the caster, in front of them, low
 * under the sky dome, high over the abyss's circles), casts it with the operators' demonstration command and
 * photographs its stages ({@code ocean_*}, {@code gate_*}, {@code heaven_*}, {@code hands_*}), timed from the moment
 * this client saw the cast start. A cast that never starts, or never ends, is a problem the run fails on.
 */
@Environment(EnvType.CLIENT)
final class ExpansionShowcase {

    /** Ticks for a fresh arena to be built and settle. */
    private static final int ARENA_WAIT = 40;
    /** Ticks between placing the camera and casting. */
    private static final int PLACE_WAIT = 12;
    /** A cast must be seen to start within this many ticks of the command. */
    private static final int START_TIMEOUT = 80;
    /** A cast must end within this many ticks of its start. */
    private static final int END_TIMEOUT = 20 * 60;

    /** A screenshot, {@code tick} ticks after the cast started. */
    private record Shot(int tick, String name) {
    }

    /**
     * A change of view {@code tick} ticks after the cast started (or, at tick −1, before casting): a perspective,
     * and the rotation to face (yaw and pitch, degrees) and height to rise by (blocks; flying) if given.
     */
    private record View(int tick, Perspective perspective, float yaw, float pitch, double lift) {
    }

    /** One ability's showing. */
    private record Show(UltimateKind kind, String prefix, List<View> views, List<Shot> shots) {

        int lastShot() {
            int last = 0;
            for (Shot shot : shots) {
                last = Math.max(last, shot.tick());
            }
            return last;
        }
    }

    /**
     * The four showings, timed for the default config: Ocean God awakens for 32 ticks, its gate forms for 36,
     * the wave rolls 60 and crashes; the gate's large portals open from tick 4, the patterns run 60 ticks each from
     * 37, the charge from 277, the judgment at 307; Heaven's Drop's dome rises for 50, aligns for 40, four waves of
     * 32, the divine meteor forms for 50 and falls for 30; the abyss marks for 24, grasps for 120 and crushes at 184.
     */
    private static final List<Show> SHOWS = List.of(
            new Show(UltimateKind.OCEAN_GOD, "ocean",
                    List.of(new View(-1, Perspective.THIRD_PERSON_BACK, 0.0f, 12.0f, 0.0)),
                    List.of(new Shot(16, "awaken"), new Shot(45, "gate_forming"), new Shot(66, "gate"),
                            new Shot(78, "surge"), new Shot(100, "wave"), new Shot(120, "wave_far"),
                            new Shot(134, "rear"), new Shot(146, "crash"), new Shot(165, "jets"),
                            new Shot(210, "settle"))),
            new Show(UltimateKind.THOUSAND_GATE, "gate",
                    List.of(new View(-1, Perspective.THIRD_PERSON_FRONT, 0.0f, 0.0f, 0.0),
                            new View(52, Perspective.THIRD_PERSON_BACK, 0.0f, 8.0f, 0.0),
                            new View(280, Perspective.THIRD_PERSON_FRONT, 0.0f, -5.0f, 0.0),
                            new View(305, Perspective.THIRD_PERSON_BACK, 0.0f, 10.0f, 0.0)),
                    List.of(new Shot(10, "first_portal"), new Shot(26, "large_portals"),
                            new Shot(48, "all_portals"), new Shot(70, "single"), new Shot(125, "barrage"),
                            new Shot(185, "spiral"), new Shot(245, "rain"), new Shot(298, "charge"),
                            new Shot(311, "judgment"), new Shot(328, "bursts"), new Shot(350, "closing"))),
            new Show(UltimateKind.HEAVENS_DROP, "heaven",
                    List.of(new View(-1, Perspective.THIRD_PERSON_BACK, 0.0f, -32.0f, 0.0),
                            new View(92, Perspective.THIRD_PERSON_BACK, 0.0f, -6.0f, 0.0),
                            new View(222, Perspective.THIRD_PERSON_BACK, 0.0f, -28.0f, 0.0),
                            new View(276, Perspective.THIRD_PERSON_BACK, 0.0f, 0.0f, 0.0)),
                    List.of(new Shot(25, "dome_rising"), new Shot(60, "dome"), new Shot(80, "align"),
                            new Shot(105, "wave_1"), new Shot(150, "wave_2"), new Shot(205, "wave_4"),
                            new Shot(245, "divine_forming"), new Shot(286, "divine_fall"),
                            new Shot(302, "divine_impact"), new Shot(330, "rain"))),
            new Show(UltimateKind.ABYSS_HANDS, "hands",
                    List.of(new View(-1, Perspective.THIRD_PERSON_BACK, 0.0f, 24.0f, 6.0)),
                    List.of(new Shot(12, "circles"), new Shot(30, "rise"), new Shot(60, "grasp"),
                            new Shot(110, "hold"), new Shot(150, "clutch"), new Shot(172, "raise"),
                            new Shot(187, "crush"), new Shot(205, "after"))));

    private enum Step { ARENA, PLACE, WAIT, RUN, DONE }

    private static int show;
    private static Step step = Step.ARENA;
    private static int stepTicks;
    private static int castTicks;
    private static int startedBefore;
    @Nullable
    private static Vec3d home;

    private ExpansionShowcase() {
    }

    /**
     * Runs one tick of the showcase.
     *
     * @param screenshot takes a screenshot by name
     * @param command    runs a command as the player
     * @param problems   where problems are added
     * @return whether all four have been shown
     */
    static boolean tick(MinecraftClient client, Consumer<String> screenshot, Consumer<String> command,
                        List<String> problems) {
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }
        if (step == Step.DONE) {
            return true;
        }
        Show current = SHOWS.get(show);
        stepTicks++;
        switch (step) {
            case ARENA -> {
                if (stepTicks == 1) {
                    land(player, command);
                    command.accept("bubblegun ultimate arena");
                }
                if (stepTicks >= ARENA_WAIT) {
                    home = player.getPos();
                    for (View view : current.views()) {
                        if (view.tick() < 0) {
                            look(client, player, view, command);
                        }
                    }
                    next(Step.PLACE);
                }
            }
            case PLACE -> {
                if (stepTicks >= PLACE_WAIT) {
                    startedBefore = ExpansionVfx.get().started(current.kind());
                    command.accept("bubblegun ultimate demo " + current.kind().id());
                    next(Step.WAIT);
                }
            }
            case WAIT -> {
                if (ExpansionVfx.get().started(current.kind()) > startedBefore) {
                    castTicks = 0;
                    BubbleGunMod.LOGGER.info("Expansion showcase: {} started", current.kind().id());
                    next(Step.RUN);
                } else if (stepTicks > START_TIMEOUT) {
                    problems.add(current.kind().id() + " never started");
                    nextShow(player, command);
                }
            }
            case RUN -> {
                castTicks++;
                for (View view : current.views()) {
                    if (view.tick() == castTicks) {
                        look(client, player, view, command);
                    }
                }
                for (Shot shot : current.shots()) {
                    if (shot.tick() == castTicks) {
                        screenshot.accept(current.prefix() + "_" + shot.name());
                    }
                }
                if (castTicks > current.lastShot() && Ultimates.active() == 0) {
                    BubbleGunMod.LOGGER.info("Expansion showcase: {} ended after {} ticks", current.kind().id(),
                            castTicks);
                    nextShow(player, command);
                } else if (castTicks > END_TIMEOUT) {
                    problems.add(String.format(Locale.ROOT, "%s still running after %d ticks", current.kind().id(),
                            castTicks));
                    nextShow(player, command);
                }
            }
            default -> {
            }
        }
        return false;
    }

    /** Sets a view: its perspective, and its rotation and height by command (rising means flying). */
    private static void look(MinecraftClient client, ClientPlayerEntity player, View view,
                             Consumer<String> command) {
        client.options.setPerspective(view.perspective());
        if (view.lift() > 0.0) {
            player.getAbilities().flying = true;
            player.sendAbilitiesUpdate();
        }
        command.accept(String.format(Locale.ROOT, "tp @s ~ ~%.1f ~ %.1f %.1f", view.lift(), view.yaw(),
                view.pitch()));
    }

    /** Back on the ground where the arena was built, not flying (the next arena is built round the player). */
    private static void land(ClientPlayerEntity player, Consumer<String> command) {
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.sendAbilitiesUpdate();
        }
        if (home != null) {
            command.accept(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f 0 0", home.x, home.y, home.z));
        }
    }

    private static void nextShow(ClientPlayerEntity player, Consumer<String> command) {
        show++;
        if (show >= SHOWS.size()) {
            land(player, command);
            next(Step.DONE);
        } else {
            next(Step.ARENA);
        }
    }

    private static void next(Step to) {
        step = to;
        stepTicks = 0;
    }
}
