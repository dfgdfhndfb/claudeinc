package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.ultimate.expansion.ExpansionVfx;
import com.example.bubblegun.ultimate.UltimateArena;
import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.ultimate.core.UltimateKind;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The expansion's part of the CI client run ({@link SmokeWorldRun}): for each of the four late-game ultimates it
 * builds a fresh arena, casts the ultimate from the arena's edge with the operators' demonstration command, then
 * flies the camera (first person, the hud hidden) to placements chosen for the ability: elevated three-quarter views
 * 8 to 16 blocks up that frame the whole effect, and one or two close shots, always clear of the arena's plants and
 * hill. It photographs the stages ({@code ocean_*}, {@code gate_*}, {@code heaven_*}, {@code hands_*}) timed from
 * the moment this client saw the cast start. A cast that never starts, or never ends, is a problem the run fails on.
 */
@Environment(EnvType.CLIENT)
final class ExpansionShowcase {

    /** Ticks for a fresh arena to be built and settle. */
    private static final int ARENA_WAIT = 40;
    /** Ticks between standing at the arena's edge and casting. */
    private static final int PLACE_WAIT = 12;
    /** A cast must be seen to start within this many ticks of the command. */
    private static final int START_TIMEOUT = 80;
    /** A cast must end within this many ticks of its start. */
    private static final int END_TIMEOUT = 20 * 60;
    /** The camera's eye over the player's feet, blocks. */
    private static final double EYE = 1.62;

    /** A screenshot, {@code tick} ticks after the cast started. */
    private record Shot(int tick, String name) {
    }

    /**
     * A camera placement from {@code tick} ticks after the cast started: the player's feet at (x, y, z) from the
     * arena's centre on the ground, looking at (lookX, lookY, lookZ) from it. The caster's spot is the arena's edge,
     * 26 blocks before the centre (−z); the cast is aimed at the centre.
     */
    private record View(int tick, double x, double y, double z, double lookX, double lookY, double lookZ) {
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
     * The four showings, timed for the default config: Ocean God awakens for 32 ticks, its gate forms for 36 over
     * the wave's start (21.6 blocks before the centre), the wave rolls 60 ticks to 14.4 past it and crashes; the
     * gate's large portals open from tick 4 in arcs behind the caster's eyes and in a ring 11 blocks over the
     * centre, the patterns run 60 ticks each from 37, the charge from 277, the judgment at 307; Heaven's Drop's
     * dome (38 up, 22 wide) rises for 50, aligns for 40, four waves of 32, the divine meteor forms for 50 and falls
     * for 30; the abyss marks for 24, grasps for 120 and crushes at 184.
     */
    private static final List<Show> SHOWS = List.of(
            new Show(UltimateKind.OCEAN_GOD, "ocean",
                    List.of(new View(2, -6, 3, -31, 0, 1, -26),
                            new View(30, -12, 8, -2, 0, 6, -21),
                            new View(72, -24, 12, -2, 0, 4, -4),
                            new View(115, -22, 12, 8, 0, 4, 16),
                            new View(150, -9, 4, 13, 0, 3, 22),
                            new View(190, -18, 14, 6, 0, 0, 20)),
                    List.of(new Shot(16, "awaken_close"), new Shot(45, "gate_forming"), new Shot(66, "gate"),
                            new Shot(80, "surge"), new Shot(100, "wave"), new Shot(120, "wave_far"),
                            new Shot(134, "rear"), new Shot(146, "crash"), new Shot(165, "jets_close"),
                            new Shot(210, "settle"))),
            new Show(UltimateKind.THOUSAND_GATE, "gate",
                    List.of(new View(2, -12, 6, -12, 0, 4, -28),
                            new View(50, -26, 16, -14, 0, 6, -10),
                            new View(270, -8, 5, -17, 0, 4, -28),
                            new View(305, -24, 14, -4, 0, 4, -6),
                            new View(322, -10, 5, -8, 0, 2, 0),
                            new View(342, -20, 10, -16, 0, 5, -20)),
                    List.of(new Shot(10, "first_portal"), new Shot(26, "large_portals"),
                            new Shot(48, "all_portals"), new Shot(70, "single"), new Shot(125, "barrage"),
                            new Shot(185, "spiral"), new Shot(245, "rain"), new Shot(298, "charge_close"),
                            new Shot(311, "judgment"), new Shot(330, "bursts_close"), new Shot(350, "closing"))),
            new Show(UltimateKind.HEAVENS_DROP, "heaven",
                    List.of(new View(2, -44, 10, -34, 0, 24, 0),
                            new View(55, -4, 2, -6, 0, 38, 0),
                            new View(70, -44, 10, -34, 0, 24, 0),
                            new View(92, -30, 14, -26, 0, 6, 0),
                            new View(222, -40, 12, -30, 0, 30, 0),
                            new View(276, -26, 10, -22, 0, 8, 0),
                            new View(299, -14, 5, -14, 0, 2, 0),
                            new View(315, -30, 12, -26, 0, 14, 0)),
                    List.of(new Shot(25, "dome_rising"), new Shot(60, "dome_below"), new Shot(80, "align"),
                            new Shot(105, "wave_1"), new Shot(150, "wave_2"), new Shot(205, "wave_4"),
                            new Shot(245, "divine_forming"), new Shot(286, "divine_fall"),
                            new Shot(303, "divine_impact_close"), new Shot(330, "rain"))),
            new Show(UltimateKind.ABYSS_HANDS, "hands",
                    List.of(new View(2, -18, 12, -18, 0, 1, 0),
                            new View(100, -7, 4, -8, 0, 2, 0),
                            new View(140, -18, 12, -18, 0, 1, 0),
                            new View(180, -12, 8, -12, 0, 2, 0)),
                    List.of(new Shot(12, "circles"), new Shot(30, "rise"), new Shot(60, "grasp"),
                            new Shot(110, "hold_close"), new Shot(150, "clutch"), new Shot(172, "raise"),
                            new Shot(187, "crush"), new Shot(205, "after"))));

    private enum Step { ARENA, PLACE, WAIT, RUN, DONE }

    private static int show;
    private static Step step = Step.ARENA;
    private static int stepTicks;
    private static int castTicks;
    private static int startedBefore;
    @Nullable
    private static Vec3d home;
    @Nullable
    private static Vec3d centre;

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
        if (player == null || client.world == null) {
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
                    BlockPos built = UltimateArena.centre(client.world.getRegistryKey().getValue().toString());
                    centre = built == null ? null : Vec3d.ofBottomCenter(built);
                    if (centre == null) {
                        problems.add("no ultimate arena centre for " + current.kind().id());
                        nextShow(client, player, command);
                    } else {
                        next(Step.PLACE);
                    }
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
                    nextShow(client, player, command);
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
                    nextShow(client, player, command);
                } else if (castTicks > END_TIMEOUT) {
                    problems.add(String.format(Locale.ROOT, "%s still running after %d ticks", current.kind().id(),
                            castTicks));
                    nextShow(client, player, command);
                }
            }
            default -> {
            }
        }
        return false;
    }

    /** Flies the camera to a placement: first person, the hud hidden, facing what it frames. */
    private static void look(MinecraftClient client, ClientPlayerEntity player, View view,
                             Consumer<String> command) {
        Vec3d origin = centre;
        if (origin == null) {
            return;
        }
        client.options.setPerspective(Perspective.FIRST_PERSON);
        client.options.hudHidden = true;
        player.getAbilities().flying = true;
        player.sendAbilitiesUpdate();
        Vec3d feet = origin.add(view.x(), view.y(), view.z());
        Vec3d facing = origin.add(view.lookX(), view.lookY(), view.lookZ()).subtract(feet.add(0.0, EYE, 0.0));
        double level = Math.sqrt(facing.x * facing.x + facing.z * facing.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-facing.x, facing.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(facing.y, Math.max(1.0e-6, level)));
        command.accept(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", feet.x, feet.y, feet.z, yaw,
                pitch));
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

    private static void nextShow(MinecraftClient client, ClientPlayerEntity player, Consumer<String> command) {
        show++;
        if (show >= SHOWS.size()) {
            land(player, command);
            client.options.hudHidden = false;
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
