package com.example.bubblegun.client;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.ModBlocks;
import com.example.bubblegun.client.ranger.RangerSpecialVfx;
import com.example.bubblegun.client.ranger.TidebreakerDrawFx;
import com.example.bubblegun.client.ranger.logic.TideCorona;
import com.example.bubblegun.client.ultimate.UltimateClientState;
import com.example.bubblegun.client.ultimate.UltimateCutscene;
import com.example.bubblegun.client.ultimate.UltimateSelectScreen;
import com.example.bubblegun.client.ultimate.UltimateWheelScreen;
import com.example.bubblegun.client.ultimate.UltimateVfx;
import com.example.bubblegun.client.ultimate.expansion.ExpansionVfx;
import com.example.bubblegun.client.vfx.game.ProjectileTrailRenderer;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxOverlay;
import com.example.bubblegun.ranger.special.SpecialAttacks;
import com.example.bubblegun.ranger.special.VfxShowcase;
import com.example.bubblegun.ultimate.UltimateArena;
import com.example.bubblegun.ultimate.UltimateData;
import com.example.bubblegun.ultimate.Ultimates;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.entity.CascadeBubbleEntity;
import com.example.bubblegun.ultimate.world.Spills;
import com.example.bubblegun.ultimate.world.WorldWork;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The in-world part of the CI client run ({@code -Dbubblegun.smokeWorld=true} with the smoke test): from the title
 * screen it creates a flat creative world, builds the effects arena, runs the effects showcase (every ranger weapon,
 * every special attack) and a stress storm, takes screenshots timed to each step, logs the effects' statistics as it
 * goes, and checks that everything ended and went back to its pools: phases, trails, paths, staged special
 * attacks, running attacks. Then it draws the Divine Tidebreaker itself (the attack key held down) and photographs
 * its water flame at several stages of the pull and held full, in first person and from the front, and looses it.
 * Then it tests the ultimates: builds their arena, photographs the choice screen, chooses
 * one (and checks it is saved on the server), casts Bubble Apocalypse (its cutscene photographed shot by shot) and
 * Abyssal Singularity, counts what the meteor left (bubble blocks, puddles, the protected chest untouched), shows
 * the expansion's four ultimates stage by stage ({@link ExpansionShowcase}), plays the tide weapons' moves and
 * abilities ({@link TideShowcase}) and checks that all of them ended cleanly. It logs {@value #PASSED} or
 * {@value #FAILED} with the reasons, then quits.
 */
@Environment(EnvType.CLIENT)
public final class SmokeWorldRun {

    /** The line CI looks for when everything ended cleanly. */
    public static final String PASSED = "Bubble Gun VFX check passed";
    /** The line CI fails the run on. */
    public static final String FAILED = "Bubble Gun VFX check FAILED";
    /** The system property that turns the run on. */
    public static final String PROPERTY = "bubblegun.smokeWorld";

    private static final int SETTLE_IN_WORLD = 100;
    private static final int ARENA_WAIT = 40;
    private static final int LOG_EVERY = 40;
    private static final int STRESS_COUNT = 300;
    /** Ticks after the stress for everything to end (the longest phase is 15 s). */
    private static final int QUIET_TICKS = 360;
    /** The whole run gives up after this many ticks in the world. */
    private static final int TIMEOUT_TICKS = 20 * 60 * 13;
    /** Screenshots of the Divine Tidebreaker's full-draw shot, ticks after it is loosed. */
    private static final int[] TIDEBREAKER_SHOTS = {3, 7, 11, 15, 22, 32, 50, 80};
    private static final String TIDEBREAKER_STEP = "weapon divine_tidebreaker";
    /** Ticks into the look at the legendary shot's crater when it is photographed. */
    private static final int[] CRATER_SHOTS = {10, 30};
    /** Screenshots of Bubble Apocalypse, ticks after the cast (prepare, form, fall, landing, blast, cascade). */
    private static final int[] APOCALYPSE_SHOTS = {20, 60, 100, 124, 133, 140, 160, 190, 240, 300};
    /** Screenshots of Abyssal Singularity, ticks after the cast (seed, swell, pull, collapse, eruption, residue). */
    private static final int[] SINGULARITY_SHOTS = {10, 30, 60, 85, 98, 104, 115, 150};
    /** Ticks after the ultimates for everything to end and settle. */
    private static final int ULTIMATE_QUIET_TICKS = 200;
    /** Screenshots for each special attack step, ticks after it starts. */
    private static final int[] SPECIAL_SHOTS = {12, 34, 60, 90};
    /** Drawing the Divine Tidebreaker: the string is pulled this many ticks after the bow is put in hand. */
    private static final int DRAW_PULL = 30;
    /** First-person screenshots of the draw, ticks after the pull starts (the draw is full after 32). */
    private static final int[] DRAW_FIRST_PERSON = {4, 10, 18, 27, 34, 50};
    /** ... then the view turns to face the archer (ticks after the pull), for screenshots of the held draw. */
    private static final int DRAW_FACE = 58;
    private static final int[] DRAW_FRONT = {64, 80};
    /** The string is let go, the loosing photographed a few ticks later, and the run goes on after a while. */
    private static final int DRAW_RELEASE = 90;
    private static final int DRAW_LOOSED = 3;
    private static final int DRAW_END = 140;
    /** A weapon step is photographed for every this many weapons, a few ticks after it fires. */
    private static final int WEAPON_SHOT_EVERY = 3;
    private static final int WEAPON_SHOT_DELAY = 4;

    private enum Stage { CREATE, ENTER, FISH_TEST, GUI_ITEM, SETUP, SHOWCASE, STRESS, QUIET, TIDE_DRAW, ULTIMATE_ARENA, ULTIMATE_MENU,
        APOCALYPSE, SINGULARITY, EXPANSION, TIDE, ULTIMATE_QUIET, DONE }

    private static Stage stage = Stage.CREATE;
    private static int ticks;
    private static int inStage;
    private static String lastStep = "";
    private static int stepTicks;
    private static int weaponSteps;
    private static int screenshots;
    private static final List<String> STATS = new ArrayList<>();
    private static final List<String> ULTIMATE_PROBLEMS = new ArrayList<>();
    private static int bubbleBlocks;
    private static int puddles;
    private static int rebuiltAt = -1;

    private SmokeWorldRun() {
    }

    /** Whether the run is switched on. */
    public static boolean enabled() {
        return Boolean.getBoolean(PROPERTY);
    }

    /** Called every client tick once the title screen is up and settled; true once the run has finished. */
    public static boolean tick(MinecraftClient client) {
        ticks++;
        inStage++;
        // Tutorial, recipe and advancement pop-ups would cover the corner of every photograph.
        client.getToastManager().clear();
        switch (stage) {
            case CREATE -> create(client);
            case ENTER -> {
                // The ultimate choice screen greets a new player; the run photographs it later on its own.
                if ((client.currentScreen instanceof UltimateSelectScreen || client.currentScreen instanceof UltimateWheelScreen)
                        && inStage > 20) {
                    client.setScreen(null);
                }
                if (client.world != null && client.player != null && client.currentScreen == null
                        && client.getOverlay() == null && inStage > SETTLE_IN_WORLD) {
                    command(client, "gamerule sendCommandFeedback false");
                    command(client, "gamerule doDaylightCycle false");
                    command(client, "gamerule doWeatherCycle false");
                    command(client, "gamerule doMobSpawning false");
                    command(client, "gamerule announceAdvancements false");
                    command(client, "time set 6000");
                    command(client, "weather clear");
                    // A dedicated glass tank makes the wild Tidefish easy to inspect in CI screenshots.
                    command(client, "fill 4 4 4 8 7 8 minecraft:glass hollow");
                    command(client, "fill 5 5 5 7 6 7 minecraft:water");
                    command(client, "summon bubblegun:tidefish 6 5 6 {NoAI:1b}");
                    command(client, "tp @s 6 4 0 0 0");
                    next(Stage.FISH_TEST);
                }
            }
            case FISH_TEST -> {
                if (inStage == 20) {
                    screenshot(client, "tidefish_front");
                }
                if (inStage == 55) {
                    client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
                    screenshot(client, "tidefish_third_person");
                }
                if (inStage >= 75) {
                    command(client, "kill @e[type=bubblegun:tidefish]");
                    command(client, "fill 4 4 4 8 7 8 minecraft:air");
                    command(client, "tp @s 0 4 0 0 0");
                    command(client, "bubblegun vfx arena");
                    // Exercise the exact null-holder GUI renderer path that draws the Tidal Breaker in inventory.
                    // A crash here catches broken item icons before the artifact is handed to the player.
                    client.player.getInventory().setStack(0, new ItemStack(WarriorWeapons.TIDAL_BREAKER));
                    client.setScreen(new InventoryScreen(client.player));
                    next(Stage.GUI_ITEM);
                }
            }
            case GUI_ITEM -> {
                if (inStage == 10) {
                    screenshot(client, "tidal_breaker_inventory");
                }
                if (inStage >= 20) {
                    client.setScreen(null);
                    next(Stage.SETUP);
                }
            }
            case SETUP -> {
                if (inStage > ARENA_WAIT) {
                    client.options.setPerspective(Perspective.FIRST_PERSON);
                    command(client, "bubblegun vfx showcase");
                    next(Stage.SHOWCASE);
                }
            }
            case SHOWCASE -> {
                follow(client);
                if (inStage > ARENA_WAIT && !VfxShowcase.running()) {
                    client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
                    command(client, "bubblegun vfx stress " + STRESS_COUNT);
                    next(Stage.STRESS);
                }
            }
            case STRESS -> {
                if (inStage == 8 || inStage == 24) {
                    screenshot(client, "stress_" + inStage);
                }
                if (inStage > ARENA_WAIT && !VfxShowcase.running()) {
                    next(Stage.QUIET);
                }
            }
            case QUIET -> {
                if (inStage == 30) {
                    screenshot(client, "stress_after");
                }
                if (inStage >= QUIET_TICKS) {
                    check();
                    client.options.setPerspective(Perspective.FIRST_PERSON);
                    command(client, "item replace entity @s weapon.mainhand with bubblegun:divine_tidebreaker");
                    command(client, "tp @s ~ ~ ~ ~ 5");
                    next(Stage.TIDE_DRAW);
                }
            }
            case TIDE_DRAW -> {
                if (drawTidebreaker(client)) {
                    client.options.setPerspective(Perspective.FIRST_PERSON);
                    command(client, "bubblegun ultimate arena");
                    next(Stage.ULTIMATE_ARENA);
                }
            }
            case ULTIMATE_ARENA -> {
                if (inStage > ARENA_WAIT) {
                    client.setScreen(new UltimateSelectScreen(true));
                    next(Stage.ULTIMATE_MENU);
                }
            }
            case ULTIMATE_MENU -> {
                if (inStage == 24) {
                    screenshot(client, "ultimate_menu");
                }
                if (inStage == 30) {
                    client.setScreen(null);
                    command(client, "ultimate choose bubble_apocalypse");
                }
                if (inStage == 40) {
                    checkChoice(client);
                    command(client, "bubblegun ultimate demo bubble_apocalypse");
                    next(Stage.APOCALYPSE);
                }
            }
            case APOCALYPSE -> {
                for (int at : APOCALYPSE_SHOTS) {
                    if (inStage == at) {
                        screenshot(client, "apocalypse_" + at);
                    }
                }
                if (inStage == 230) {
                    countAftermath(client);
                }
                if (inStage > 60 && Ultimates.active() == 0 && rebuiltAt < 0) {
                    // A fresh field for the singularity, so its photographs are not taken through the meteor's
                    // bubble blocks.
                    command(client, "bubblegun ultimate arena");
                    rebuiltAt = inStage;
                }
                if (rebuiltAt >= 0 && inStage - rebuiltAt == ARENA_WAIT) {
                    client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
                    command(client, "bubblegun ultimate demo abyssal_singularity");
                    next(Stage.SINGULARITY);
                }
            }
            case SINGULARITY -> {
                for (int at : SINGULARITY_SHOTS) {
                    if (inStage == at) {
                        screenshot(client, "singularity_" + at);
                    }
                }
                if (inStage > 60 && Ultimates.active() == 0) {
                    next(Stage.EXPANSION);
                }
            }
            case EXPANSION -> {
                if (ExpansionShowcase.tick(client, name -> screenshot(client, name), line -> command(client, line),
                        ULTIMATE_PROBLEMS)) {
                    next(Stage.TIDE);
                }
            }
            case TIDE -> {
                if (TideShowcase.tick(client, name -> screenshot(client, name), line -> command(client, line),
                        ULTIMATE_PROBLEMS)) {
                    next(Stage.ULTIMATE_QUIET);
                }
            }
            case ULTIMATE_QUIET -> {
                if (inStage >= ULTIMATE_QUIET_TICKS) {
                    checkUltimates(client);
                    next(Stage.DONE);
                }
            }
            case DONE -> {
                return true;
            }
        }
        if (ticks % LOG_EVERY == 0 && stage.ordinal() >= Stage.SETUP.ordinal()) {
            String line = String.join(" | ", VfxOverlay.lines());
            STATS.add(line);
            BubbleGunMod.LOGGER.info("VFX stats [{}{}]: {}", stage.name().toLowerCase(Locale.ROOT),
                    lastStep.isEmpty() ? "" : " " + lastStep, line);
        }
        if (ticks > TIMEOUT_TICKS && stage != Stage.DONE) {
            BubbleGunMod.LOGGER.error("{}: timed out in stage {}", FAILED, stage);
            next(Stage.DONE);
        }
        return false;
    }

    private static void create(MinecraftClient client) {
        String name = "bubblegun-smoke";
        LevelInfo info = new LevelInfo(name, GameMode.CREATIVE, false, Difficulty.EASY, true, new GameRules(),
                DataConfiguration.SAFE_MODE);
        BubbleGunMod.LOGGER.info("Bubble Gun smoke world: creating a flat creative world");
        client.createIntegratedServerLoader().createAndStart(name, info, new GeneratorOptions(1L, false, false),
                registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .value().createDimensionsRegistryHolder(), client.currentScreen);
        next(Stage.ENTER);
    }

    /** Photographs the showcase's steps: some weapons just after they fire, every special attack as it unfolds. */
    private static void follow(MinecraftClient client) {
        String step = VfxShowcase.step();
        if (!step.equals(lastStep)) {
            lastStep = step;
            stepTicks = 0;
            if (step.startsWith("weapon ")) {
                weaponSteps++;
                // The legendary bow is watched from behind the shooter: the spear's flight and its burst.
                client.options.setPerspective(step.equals(TIDEBREAKER_STEP) ? Perspective.THIRD_PERSON_BACK
                        : Perspective.FIRST_PERSON);
            } else if (step.startsWith("special ")) {
                client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            } else if (step.equals(VfxShowcase.CRATER_VIEW)) {
                client.options.setPerspective(Perspective.FIRST_PERSON);
            }
        }
        stepTicks++;
        if (step.equals(TIDEBREAKER_STEP)) {
            // The legendary bow, shot by shot: the spear in flight, the swelling sphere, the burst, the cascade.
            for (int at : TIDEBREAKER_SHOTS) {
                if (stepTicks == at) {
                    screenshot(client, "tidebreaker_" + at);
                }
            }
        } else if (step.equals(VfxShowcase.CRATER_VIEW)) {
            // The crater from above, once the player has been lifted there: soapy lining, splash ring, pool.
            for (int at : CRATER_SHOTS) {
                if (stepTicks == at) {
                    screenshot(client, "tidebreaker_crater_" + at);
                }
            }
        } else if (step.startsWith("weapon ") && weaponSteps % WEAPON_SHOT_EVERY == 1
                && stepTicks == WEAPON_SHOT_DELAY) {
            screenshot(client, step.replace(' ', '_'));
        }
        if (step.startsWith("special ") || step.startsWith("wait ")) {
            for (int at : SPECIAL_SHOTS) {
                if (stepTicks == at) {
                    screenshot(client, step.replace(' ', '_') + "_" + at);
                }
            }
        }
    }

    /**
     * Draws the Divine Tidebreaker as a player would, holding the attack key: photographs the water flame as the
     * pull grows, at the full-draw flare and held, in first person and then facing the archer, checks the corona
     * reached its full draw, then looses the spear.
     *
     * @return whether the draw is over and the run may go on
     */
    private static boolean drawTidebreaker(MinecraftClient client) {
        int pulled = inStage - DRAW_PULL;
        boolean held = pulled >= 0 && pulled < DRAW_RELEASE;
        client.options.attackKey.setPressed(held);
        for (int at : DRAW_FIRST_PERSON) {
            if (pulled == at) {
                screenshot(client, "tidebreaker_draw_first_person_" + at);
            }
        }
        if (pulled == DRAW_FACE) {
            client.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        }
        for (int at : DRAW_FRONT) {
            if (pulled == at) {
                screenshot(client, "tidebreaker_draw_front_" + at);
            }
        }
        if (pulled == DRAW_FRONT[DRAW_FRONT.length - 1]) {
            TideCorona.State corona = TidebreakerDrawFx.get().local();
            if (corona == null || corona.phase() != TideCorona.Phase.FULL) {
                ULTIMATE_PROBLEMS.add("the Divine Tidebreaker's draw never showed its full water flame ("
                        + (corona == null ? "no corona" : corona.phase()) + ")");
            }
            BubbleGunMod.LOGGER.info("Tidebreaker draw: {} water flame(s) drawn", TidebreakerDrawFx.get().count());
        }
        if (pulled == DRAW_RELEASE + DRAW_LOOSED) {
            screenshot(client, "tidebreaker_draw_loosed");
        }
        return pulled >= DRAW_END;
    }

    /** Everything must have ended and gone back to its pools once the storm is over. */
    private static void check() {
        VfxDirector director = VfxDirector.get();
        ProjectileTrailRenderer trails = ProjectileTrailRenderer.get();
        List<String> problems = new ArrayList<>();
        if (director.profileCount() < 70) {
            problems.add("only " + director.profileCount() + " profiles loaded");
        }
        if (director.activeCount() != 0 || director.pool().inUse() != 0) {
            problems.add(director.activeCount() + " phases still playing, " + director.pool().inUse()
                    + " timelines lent");
        }
        if (trails.count() != 0 || trails.paths().inUse() != 0) {
            problems.add(trails.count() + " trails still drawn, " + trails.paths().inUse() + " paths lent");
        }
        if (RangerSpecialVfx.get().count() != 0) {
            problems.add(RangerSpecialVfx.get().count() + " special attacks still staged");
        }
        if (SpecialAttacks.count() != 0) {
            problems.add(SpecialAttacks.count() + " special attacks still running on the server");
        }
        if (screenshots == 0) {
            problems.add("no screenshots taken");
        }
        if (VfxShowcase.craterSoapy() <= 0 || VfxShowcase.craterSolution() <= 0) {
            problems.add("the legendary shot's crater has " + VfxShowcase.craterSoapy() + " soapy blocks and "
                    + VfxShowcase.craterSolution() + " solution cells");
        }
        BubbleGunMod.LOGGER.info("VFX totals: {}", director.describe());
        if (problems.isEmpty()) {
            BubbleGunMod.LOGGER.info("Bubble Gun VFX: weapons and specials clean");
        }
        ULTIMATE_PROBLEMS.addAll(problems);
    }

    /** The choice must be saved with the player on the server. */
    private static void checkChoice(MinecraftClient client) {
        IntegratedServer server = client.getServer();
        if (server == null || client.player == null) {
            ULTIMATE_PROBLEMS.add("no integrated server");
            return;
        }
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(client.player.getUuid());
        UltimateKind saved = player == null ? null : UltimateData.of(player).kind();
        if (saved != UltimateKind.BUBBLE_APOCALYPSE) {
            ULTIMATE_PROBLEMS.add("ultimate choice not saved (" + saved + ")");
        }
        if (UltimateClientState.kind() != UltimateKind.BUBBLE_APOCALYPSE) {
            ULTIMATE_PROBLEMS.add("client was not told the ultimate choice");
        }
    }

    /** What the meteor left: bubble blocks and puddles round the arena's centre, the chest in the hut untouched. */
    private static void countAftermath(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            return;
        }
        BlockPos centre = UltimateArena.centre(client.world.getRegistryKey().getValue().toString());
        if (centre == null) {
            ULTIMATE_PROBLEMS.add("no ultimate arena centre");
            return;
        }
        for (BlockPos pos : BlockPos.iterate(centre.add(-30, -10, -30), centre.add(30, 8, 30))) {
            BlockState state = client.world.getBlockState(pos);
            if (ModBlocks.BUBBLE_TERRAIN.contains(state.getBlock())) {
                bubbleBlocks++;
            } else if (state.isOf(ModBlocks.SOAP_PUDDLE)) {
                puddles++;
            }
        }
        if (!client.world.getBlockState(centre.add(18, 0, 14)).isOf(Blocks.CHEST)) {
            ULTIMATE_PROBLEMS.add("the protected chest in the arena hut was changed");
        }
        BubbleGunMod.LOGGER.info("Bubble Gun ultimate: aftermath {} bubble blocks, {} puddle cells", bubbleBlocks,
                puddles);
    }

    /** Both ultimates must have ended and let go of everything, and changed the world as they should. */
    private static void checkUltimates(MinecraftClient client) {
        List<String> problems = ULTIMATE_PROBLEMS;
        if (Ultimates.active() != 0) {
            problems.add(Ultimates.active() + " ultimates still running");
        }
        if (WorldWork.pending() != 0 || Spills.flowing() != 0) {
            problems.add(WorldWork.pending() + " block jobs and " + Spills.flowing() + " spills left");
        }
        if (UltimateVfx.get().count() != 0) {
            problems.add(UltimateVfx.get().count() + " ultimates still staged");
        }
        if (ExpansionVfx.get().count() != 0) {
            problems.add(ExpansionVfx.get().count() + " expansion ultimates still staged");
        }
        if (UltimateCutscene.get().active()) {
            problems.add("the cutscene never ended");
        }
        if (client.world != null) {
            int left = 0;
            for (Entity entity : client.world.getEntities()) {
                if (entity instanceof CascadeBubbleEntity) {
                    left++;
                }
            }
            if (left != 0) {
                problems.add(left + " cascade bubbles left");
            }
        }
        if (bubbleBlocks < 40) {
            problems.add("the meteor left only " + bubbleBlocks + " bubble blocks");
        }
        if (puddles < 20) {
            problems.add("the meteor left only " + puddles + " puddle cells");
        }
        VfxDirector director = VfxDirector.get();
        if (director.activeCount() != 0 || director.pool().inUse() != 0) {
            problems.add(director.activeCount() + " phases still playing after the ultimates");
        }
        if (screenshots == 0) {
            problems.add("no screenshots taken");
        }
        if (problems.isEmpty()) {
            BubbleGunMod.LOGGER.info("{}: {} screenshots, {} stat lines", PASSED, screenshots, STATS.size());
        } else {
            BubbleGunMod.LOGGER.error("{}: {}", FAILED, String.join("; ", problems));
        }
    }

    private static void screenshot(MinecraftClient client, String name) {
        String file = String.format(Locale.ROOT, "%03d_%s.png", screenshots, name.replaceAll("[^a-z0-9_.]", "_"));
        ScreenshotRecorder.saveScreenshot(client.runDirectory, file, client.getFramebuffer(), message -> { });
        screenshots++;
    }

    private static void command(MinecraftClient client, String line) {
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler != null) {
            handler.sendChatCommand(line);
        }
    }

    private static void next(Stage to) {
        stage = to;
        inStage = 0;
    }
}
