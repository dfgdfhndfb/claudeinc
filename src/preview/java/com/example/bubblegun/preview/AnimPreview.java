package com.example.bubblegun.preview;

import com.example.bubblegun.client.anim.Channel;
import com.example.bubblegun.client.anim.Follower;
import com.example.bubblegun.client.anim.Inertializer;
import com.example.bubblegun.client.anim.Pose;
import com.example.bubblegun.client.anim.Rig;
import com.example.bubblegun.client.anim.RigSpec;
import com.example.bubblegun.client.anim.motion.AmberHopperMotion;
import com.example.bubblegun.client.anim.motion.AstralGuardianMotion;
import com.example.bubblegun.client.anim.motion.BlowerMotion;
import com.example.bubblegun.client.anim.motion.BubbleCrabMotion;
import com.example.bubblegun.client.anim.motion.BubbleKrakenMotion;
import com.example.bubblegun.client.anim.motion.BubbleMimicMotion;
import com.example.bubblegun.client.anim.motion.BubbleMotion;
import com.example.bubblegun.client.anim.motion.BubblelingMotion;
import com.example.bubblegun.client.anim.motion.CapeMotion;
import com.example.bubblegun.client.anim.motion.CreatureInput;
import com.example.bubblegun.client.anim.motion.CrystalGuardianMotion;
import com.example.bubblegun.client.anim.motion.FoamGolemMotion;
import com.example.bubblegun.client.anim.motion.FoamRamMotion;
import com.example.bubblegun.client.anim.motion.FoamSlimeBomberMotion;
import com.example.bubblegun.client.anim.motion.GlowJellyfishMotion;
import com.example.bubblegun.client.anim.motion.GrenadeMotion;
import com.example.bubblegun.client.anim.motion.GunMotion;
import com.example.bubblegun.client.anim.motion.HatMotion;
import com.example.bubblegun.client.anim.motion.JellyfishMotion;
import com.example.bubblegun.client.anim.motion.MopMotion;
import com.example.bubblegun.client.anim.motion.PearlTurtleMotion;
import com.example.bubblegun.client.anim.motion.SlimeMotion;
import com.example.bubblegun.client.anim.motion.SoapBeeMotion;
import com.example.bubblegun.client.anim.motion.SoapDancerMotion;
import com.example.bubblegun.client.anim.motion.SoapMothMotion;
import com.example.bubblegun.client.anim.motion.StormJellyfishMotion;
import com.example.bubblegun.client.anim.motion.warrior.CataclysmMaulMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChainbladeMotion;
import com.example.bubblegun.client.anim.motion.warrior.ChakramsMotion;
import com.example.bubblegun.client.anim.motion.warrior.DragonSlayerMotion;
import com.example.bubblegun.client.anim.motion.warrior.GauntletsMotion;
import com.example.bubblegun.client.anim.motion.warrior.GlaiveMotion;
import com.example.bubblegun.client.anim.motion.warrior.QuadrupleReaperMotion;
import com.example.bubblegun.client.anim.motion.warrior.ScytheMotion;
import com.example.bubblegun.client.anim.motion.warrior.TidalBreakerMotion;
import com.example.bubblegun.client.anim.motion.warrior.TitanbreakerAxeMotion;
import com.example.bubblegun.client.anim.motion.warrior.TwinBladesMotion;
import com.example.bubblegun.client.anim.motion.warrior.WeaponKinematics;
import com.example.bubblegun.client.anim.motion.warrior.WeaponMotion;
import com.example.bubblegun.client.anim.motion.warrior.WorldsplitterMotion;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import com.example.bubblegun.warrior.weapon.WarriorSpecs;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Renders the mod's animations outside the game, with the very same animation code the mod runs: for each scene
 * an animated GIF at real speed, a contact sheet of frames and a chart of the animated values (where any jump or
 * kink shows at once). Used to check animations before trying them in the game.
 *
 * <p>Usage: {@code AnimPreview <resources dir> <output dir>}; see {@code tools/anim_preview.sh}.
 */
public final class AnimPreview {

    private static final float TICKS_PER_FRAME = 0.8f;
    /** 0.8 ticks per frame at 25 frames per second is the game's speed (20 ticks per second). */
    private static final int FRAME_DELAY = 4;
    private static final int BACKGROUND_TOP = 0x2B3550;
    private static final int BACKGROUND_BOTTOM = 0x141826;
    private static final int GROUND = 0xFF2A3146;
    private static final int SHEET_COLUMNS = 4;
    private static final int SHEET_ROWS = 3;
    /** The creature script, in ticks. */
    private static final float CREATURE_MOVE_START = 20.0f;
    private static final float CREATURE_MOVE_END = 56.0f;
    private static final float CREATURE_ATTACK = 62.0f;
    private static final float CREATURE_SPECIAL = 80.0f;
    private static final float CREATURE_HURT = 98.0f;
    private static final float CREATURE_DEATH = 112.0f;
    private static final float CREATURE_LENGTH = 140.0f;
    /** Ticks the attack and special animations last (ActionAnimations.ACTION_ANIMATION_TICKS). */
    private static final float CREATURE_ACTION_TICKS = 12.0f;
    /** Ticks a lasting special state takes to set in. */
    private static final float CREATURE_STATE_RAMP_TICKS = 8.0f;

    private final Path assets;
    private final Path output;
    private final StringBuilder report = new StringBuilder();

    private AnimPreview(Path assets, Path output) {
        this.assets = assets;
        this.output = output;
    }

    /** Entry point. */
    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("usage: AnimPreview <resources dir> <output dir>");
            System.exit(2);
        }
        AnimPreview preview = new AnimPreview(Path.of(args[0]).resolve("assets/bubblegun"), Path.of(args[1]));
        try {
            preview.jellyfish("jellyfish", false);
            preview.jellyfish("kamikaze_jellyfish", true);
            preview.slime();
            preview.creature("bubbleling", BubblelingMotion.SPEC, BubblelingMotion::pose, true, 0.4, 260.0,
                    "body", Channel.SCALE_Y);
            preview.creature("foam_ram", FoamRamMotion.SPEC, FoamRamMotion::pose, false, 0.45, 230.0,
                    "head", Channel.PITCH);
            preview.creature("glow_jellyfish", GlowJellyfishMotion.SPEC, GlowJellyfishMotion::pose, true, 0.6,
                    200.0, "bell", Channel.SCALE_X);
            preview.creature("soap_bee", SoapBeeMotion.SPEC, SoapBeeMotion::pose, false, 0.25, 420.0,
                    "wing_left", Channel.ROLL);
            preview.creature("crystal_guardian", CrystalGuardianMotion.SPEC, CrystalGuardianMotion::pose, true,
                    0.8, 170.0, "hand_left", Channel.Z);
            preview.creature("foam_slime_bomber", FoamSlimeBomberMotion.SPEC, FoamSlimeBomberMotion::pose, false,
                    0.45, 230.0, "body", Channel.SCALE_Y);
            preview.creature("soap_dancer", SoapDancerMotion.SPEC, SoapDancerMotion::pose, true, 0.65, 200.0,
                    "arm_left", Channel.PITCH);
            preview.creature("storm_jellyfish", StormJellyfishMotion.SPEC, StormJellyfishMotion::pose, true, 0.75,
                    220.0, "body", Channel.SCALE_X);
            preview.creature("bubble_kraken", BubbleKrakenMotion.SPEC, BubbleKrakenMotion::pose, true, 0.7, 210.0,
                    "arm_left_0", Channel.PITCH, true);
            preview.creature("astral_guardian", AstralGuardianMotion.SPEC, AstralGuardianMotion::pose, true, 0.85,
                    210.0, "body", Channel.SCALE_X);
            preview.creature("bubble_crab", BubbleCrabMotion.SPEC, BubbleCrabMotion::pose, false, 0.3, 300.0,
                    "body", Channel.YAW);
            preview.creature("foam_golem", FoamGolemMotion.SPEC, FoamGolemMotion::pose, true, 0.85, 150.0,
                    "arm_left", Channel.PITCH);
            preview.creature("amber_hopper", AmberHopperMotion.SPEC, AmberHopperMotion::pose, true, 0.3, 300.0,
                    "body", Channel.SCALE_Y);
            preview.creature("soap_moth", SoapMothMotion.SPEC, SoapMothMotion::pose, true, 0.5, 300.0,
                    "wing_left", Channel.ROLL);
            preview.creature("pearl_turtle", PearlTurtleMotion.SPEC, PearlTurtleMotion::pose, true, 0.35, 250.0,
                    "head", Channel.Z, true);
            preview.creature("bubble_mimic", BubbleMimicMotion.SPEC, BubbleMimicMotion::pose, true, 0.45, 200.0,
                    "upper", Channel.PITCH, true);
            preview.mopThirdPerson();
            preview.mopFirstPerson();
            preview.warriorThirdPerson("abyssal_glaive", WarriorSpecs.ABYSSAL_GLAIVE, GlaiveMotion.INSTANCE);
            preview.warriorFirstPerson("abyssal_glaive", WarriorSpecs.ABYSSAL_GLAIVE, GlaiveMotion.INSTANCE);
            preview.warriorThirdPerson("dragon_slayer", WarriorSpecs.DRAGON_SLAYER, DragonSlayerMotion.INSTANCE);
            preview.warriorFirstPerson("dragon_slayer", WarriorSpecs.DRAGON_SLAYER, DragonSlayerMotion.INSTANCE);
            preview.warriorThirdPerson("cataclysm_maul", WarriorSpecs.CATACLYSM_MAUL, CataclysmMaulMotion.INSTANCE);
            preview.warriorFirstPerson("cataclysm_maul", WarriorSpecs.CATACLYSM_MAUL, CataclysmMaulMotion.INSTANCE);
            preview.warriorThirdPerson("tidal_breaker", WarriorSpecs.TIDAL_BREAKER, TidalBreakerMotion.INSTANCE);
            preview.warriorFirstPerson("tidal_breaker", WarriorSpecs.TIDAL_BREAKER, TidalBreakerMotion.INSTANCE);
            preview.warriorThirdPerson("titanbreaker_axe", WarriorSpecs.TITANBREAKER_AXE,
                    TitanbreakerAxeMotion.INSTANCE);
            preview.warriorFirstPerson("titanbreaker_axe", WarriorSpecs.TITANBREAKER_AXE,
                    TitanbreakerAxeMotion.INSTANCE);
            preview.warriorThirdPerson("twin_abyss_blades", WarriorSpecs.TWIN_ABYSS_BLADES, TwinBladesMotion.INSTANCE);
            preview.warriorFirstPerson("twin_abyss_blades", WarriorSpecs.TWIN_ABYSS_BLADES, TwinBladesMotion.INSTANCE);
            preview.warriorThirdPerson("bubblebreaker_gauntlets", WarriorSpecs.BUBBLEBREAKER_GAUNTLETS,
                    GauntletsMotion.INSTANCE);
            preview.warriorFirstPerson("bubblebreaker_gauntlets", WarriorSpecs.BUBBLEBREAKER_GAUNTLETS,
                    GauntletsMotion.INSTANCE);
            preview.warriorThirdPerson("royal_chakrams", WarriorSpecs.ROYAL_CHAKRAMS, ChakramsMotion.INSTANCE);
            preview.warriorFirstPerson("royal_chakrams", WarriorSpecs.ROYAL_CHAKRAMS, ChakramsMotion.INSTANCE);
            preview.warriorThirdPerson("serpent_chainblade", WarriorSpecs.SERPENT_CHAINBLADE,
                    ChainbladeMotion.INSTANCE);
            preview.warriorFirstPerson("serpent_chainblade", WarriorSpecs.SERPENT_CHAINBLADE,
                    ChainbladeMotion.INSTANCE);
            preview.warriorThirdPerson("eclipse_scythe", WarriorSpecs.ECLIPSE_SCYTHE, ScytheMotion.INSTANCE);
            preview.warriorFirstPerson("eclipse_scythe", WarriorSpecs.ECLIPSE_SCYTHE, ScytheMotion.INSTANCE);
            preview.warriorThirdPerson("quadruple_reaper", WarriorSpecs.QUADRUPLE_REAPER,
                    QuadrupleReaperMotion.INSTANCE);
            preview.warriorFirstPerson("quadruple_reaper", WarriorSpecs.QUADRUPLE_REAPER,
                    QuadrupleReaperMotion.INSTANCE);
            preview.warriorThirdPerson("worldsplitter_greatblade", WarriorSpecs.WORLDSPLITTER_GREATBLADE,
                    WorldsplitterMotion.INSTANCE);
            preview.warriorFirstPerson("worldsplitter_greatblade", WarriorSpecs.WORLDSPLITTER_GREATBLADE,
                    WorldsplitterMotion.INSTANCE);
            preview.blowerThirdPerson();
            preview.blowerFirstPerson();
            preview.gunFirstPerson();
            preview.bubbleHat();
            preview.cape();
            preview.grenade();
            preview.bubbleTiming();
        } catch (IOException failure) {
            System.err.println("error: " + failure.getMessage());
            System.exit(1);
        }
        System.out.print(preview.report);
    }

    // ---- Scenes ----

    private void jellyfish(String name, boolean kamikaze) throws IOException {
        String texture = kamikaze ? "kamikaze_jellyfish" : "bubble_jellyfish";
        SoftRenderer.Texture skin = SoftRenderer.Texture.load(assets.resolve("textures/entity/" + texture + ".png"));
        SoftRenderer.Texture eyes =
                SoftRenderer.Texture.load(assets.resolve("textures/entity/" + texture + "_eyes.png"));
        Set<String> hidden = kamikaze ? Set.of() : JellyfishMotion.KAMIKAZE_PARTS;
        Pose pose = new Pose(JellyfishMotion.RIG);
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot(name + ": dome, bob, tentacle tip");
        plot.mark(40, "sting");
        plot.mark(60, "swims off");
        List<BufferedImage> frames = new ArrayList<>();
        float length = 104.0f;
        for (float t = 0.0f; t < length; t += TICKS_PER_FRAME) {
            float flare = t >= 40.0f ? Math.max(0.0f, 1.0f - (t - 40.0f) / 14.0f) : 0.0f;
            float moving = t >= 60.0f && t <= 92.0f ? (float) Math.sin((t - 60.0f) / 32.0f * Math.PI) : 0.0f;
            JellyfishMotion.pose(new JellyfishMotion.Input(t, flare, moving), pose);
            plot.add("dome width", t, pose.get(JellyfishMotion.RIG.part("dome"), Channel.SCALE_X));
            plot.add("body bob", t, pose.get(JellyfishMotion.RIG.part("body"), Channel.Y));
            plot.add("tentacle tip bend", t,
                    pose.get(JellyfishMotion.RIG.part(JellyfishMotion.segmentName(0, 2)), Channel.PITCH));
            renderer.orthographic(orbit(0.0, 0.75, 0.0, 30.0, 14.0), 190.0);
            ground(renderer);
            Mat4 base = Mat4.identity().translate(0.0, 0.35, 0.0).rotateY(Math.PI).scale(-1.0, -1.0, 1.0)
                    .scale(0.7, 0.7, 0.7).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, JellyfishMotion.SPEC, pose, base, skin, part -> 0,
                    SoftRenderer.Material.TRANSLUCENT, hidden);
            BoxMesh.draw(renderer, JellyfishMotion.SPEC, pose, base, eyes, part -> 0, SoftRenderer.Material.GLOW,
                    hidden);
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), name, t,
                    t >= 40 && t < 54 ? "sting" : moving > 0.05f ? "swimming" : "idle"));
        }
        finish(name, frames, plot);
    }

    /** A summoner-expansion creature's motion, as in the creature's motion class. */
    @FunctionalInterface
    private interface CreatureMotion {
        void pose(CreatureInput input, Pose out);
    }

    /**
     * One scene for every summoner-expansion creature, running the same script: idle, moving, an attack, its
     * special ability, a hit, and death.
     *
     * @param glows       whether the creature has a glow layer ({@code <name>_glow.png})
     * @param lookHeight  camera target height, in blocks
     * @param zoom        pixels per block
     * @param plotPart    part whose {@code plotChannel} is charted
     */
    private void creature(String name, RigSpec spec, CreatureMotion motion, boolean glows, double lookHeight,
                          double zoom, String plotPart, Channel plotChannel) throws IOException {
        creature(name, spec, motion, glows, lookHeight, zoom, plotPart, plotChannel, false);
    }

    /**
     * As above; {@code specialIsState} is for creatures whose special value is a lasting state (a turtle hiding,
     * a mimic revealed): it then rises from 0 to 1 at the special mark and stays.
     */
    private void creature(String name, RigSpec spec, CreatureMotion motion, boolean glows, double lookHeight,
                          double zoom, String plotPart, Channel plotChannel, boolean specialIsState)
            throws IOException {
        SoftRenderer.Texture skin = SoftRenderer.Texture.load(assets.resolve("textures/entity/" + name + ".png"));
        SoftRenderer.Texture glow = glows
                ? SoftRenderer.Texture.load(assets.resolve("textures/entity/" + name + "_glow.png")) : null;
        Pose pose = new Pose(spec.rig());
        int plotted = spec.rig().part(plotPart);
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot(name + ": " + plotPart + " " + plotChannel.name().toLowerCase(Locale.ROOT));
        plot.mark(CREATURE_MOVE_START, "moves");
        plot.mark(CREATURE_ATTACK, "attack");
        plot.mark(CREATURE_SPECIAL, "special");
        plot.mark(CREATURE_HURT, "hurt");
        plot.mark(CREATURE_DEATH, "death");
        List<BufferedImage> frames = new ArrayList<>();
        float walked = 0.0f;
        for (float t = 0.0f; t < CREATURE_LENGTH; t += TICKS_PER_FRAME) {
            float moving = t >= CREATURE_MOVE_START && t < CREATURE_MOVE_END
                    ? (float) Math.sin((t - CREATURE_MOVE_START) / (CREATURE_MOVE_END - CREATURE_MOVE_START) * Math.PI)
                    : 0.0f;
            walked += moving * TICKS_PER_FRAME;
            float attack = countdown(t, CREATURE_ATTACK);
            float special = specialIsState
                    ? Math.max(0.0f, Math.min(1.0f, (t - CREATURE_SPECIAL) / CREATURE_STATE_RAMP_TICKS))
                    : countdown(t, CREATURE_SPECIAL);
            float hurt = t >= CREATURE_HURT ? Math.max(0.0f, 1.0f - (t - CREATURE_HURT) / 10.0f) : 0.0f;
            float death = t >= CREATURE_DEATH ? Math.min(1.0f, (t - CREATURE_DEATH) / 20.0f) : 0.0f;
            motion.pose(new CreatureInput(t, walked * 0.6f, moving, attack, special, hurt, death, 0.0f, 0.0f), pose);
            plot.add(plotPart, t, pose.get(plotted, plotChannel));
            renderer.orthographic(orbit(0.0, lookHeight, 0.0, 30.0, 14.0), zoom);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).scale(-1.0, -1.0, 1.0).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, spec, pose, base, skin, part -> 0, SoftRenderer.Material.TRANSLUCENT, Set.of());
            if (glow != null) {
                BoxMesh.draw(renderer, spec, pose, base, glow, part -> 0, SoftRenderer.Material.GLOW, Set.of());
            }
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), name, t, creatureState(t, moving)));
        }
        finish(name, frames, plot);
    }

    /** An action value that starts at 1 at {@code start} and runs down to 0, as the entities send it. */
    private static float countdown(float t, float start) {
        return t >= start ? Math.max(0.0f, 1.0f - (t - start) / CREATURE_ACTION_TICKS) : 0.0f;
    }

    private static String creatureState(float t, float moving) {
        if (t >= CREATURE_DEATH) {
            return "death";
        }
        if (t >= CREATURE_HURT) {
            return "hurt";
        }
        if (t >= CREATURE_SPECIAL && t < CREATURE_SPECIAL + CREATURE_ACTION_TICKS) {
            return "special";
        }
        if (t >= CREATURE_ATTACK && t < CREATURE_ATTACK + CREATURE_ACTION_TICKS) {
            return "attack";
        }
        return moving > 0.05f ? "moving" : "idle";
    }

    private void slime() throws IOException {
        SoftRenderer.Texture skin = SoftRenderer.Texture.load(assets.resolve("textures/entity/soap_slug.png"));
        SoftRenderer.Texture eyes = SoftRenderer.Texture.load(assets.resolve("textures/entity/soap_slug_eyes.png"));
        Pose pose = new Pose(SlimeMotion.RIG);
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot("soap slime: height, lift, core");
        plot.mark(0, "hopping");
        plot.mark(50, "stops");
        plot.mark(85, "leap");
        List<BufferedImage> frames = new ArrayList<>();
        float phase = 0.0f;
        for (float t = 0.0f; t < 120.0f; t += TICKS_PER_FRAME) {
            float moving = t < 50.0f ? Math.min(1.0f, t / 6.0f) * 0.8f : Math.max(0.0f, 0.8f - (t - 50.0f) / 8.0f);
            phase += moving * TICKS_PER_FRAME;
            float leap = t >= 85.0f ? Math.max(0.0f, 1.0f - (t - 85.0f) / 16.0f) : 0.0f;
            SlimeMotion.pose(new SlimeMotion.Input(t, phase, moving, leap, 0.0f), pose);
            int body = SlimeMotion.RIG.part("body");
            plot.add("height", t, pose.get(body, Channel.SCALE_Y));
            plot.add("lift", t, pose.get(body, Channel.Y));
            plot.add("core height", t, pose.get(SlimeMotion.RIG.part("core"), Channel.SCALE_Y));
            renderer.orthographic(orbit(0.0, 0.32, 0.0, 30.0, 16.0), 300.0);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).scale(-1.0, -1.0, 1.0).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, SlimeMotion.SPEC, pose, base, skin, part -> 0, SoftRenderer.Material.TRANSLUCENT,
                    Set.of());
            BoxMesh.draw(renderer, SlimeMotion.SPEC, pose, base, eyes, part -> 0, SoftRenderer.Material.GLOW, Set.of());
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "soap slime", t,
                    t >= 85 ? "leap" : t < 50 ? "hopping" : "idle"));
        }
        finish("soap_slime", frames, plot);
    }

    private void mopThirdPerson() throws IOException {
        PreviewModels.LoadedRig mop = PreviewModels.mopHandle(assets);
        MopScript script = MopScript.standard();
        Rig rig = MopMotion.THIRD_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        Pose biped = new Pose(PreviewModels.BIPED.rig());
        SoftRenderer renderer = new SoftRenderer(400, 400);
        CurvePlot plot = new CurvePlot("mop, third person (raw main pitch: the target before smoothing)");
        script.mark(plot);
        List<BufferedImage> frames = new ArrayList<>();
        int main = rig.part("main_arm");
        int support = rig.part("support_arm");
        int body = rig.part("body");
        for (float t = 0.0f; t < script.length(); t += TICKS_PER_FRAME) {
            MopMotion.Input input = script.input(t);
            MopMotion.thirdPerson(input, target);
            Pose pose = smoothing.update(MopMotion.stateKey(input), target, t, MopMotion.blendTicks(input));
            plot.add("main arm pitch", t, pose.get(main, Channel.PITCH));
            plot.add("main arm yaw", t, pose.get(main, Channel.YAW));
            plot.add("main arm forward", t, pose.get(main, Channel.Z));
            plot.add("support arm pitch", t, pose.get(support, Channel.PITCH));
            plot.add("body twist", t, pose.get(body, Channel.YAW));
            plot.add("pole elevation", t, pose.get(rig.part("pole"), Channel.PITCH));
            plot.add("raw main pitch", t, target.get(main, Channel.PITCH));

            biped.reset();
            copyArm(pose, main, biped, "right_arm");
            copyArm(pose, support, biped, "left_arm");
            biped.set(PreviewModels.BIPED.rig().part("body"), Channel.YAW, pose.get(body, Channel.YAW));
            walkLegs(biped, input.walkPhase(), input.walkAmount());

            renderer.orthographic(orbit(0.0, 1.0, 0.9, 75.0, 12.0), 66.0);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).rotateY(MopMotion.sweepSpin(input))
                    .scale(-1.0, -1.0, 1.0).scale(0.9375, 0.9375, 0.9375).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, PreviewModels.BIPED, biped, base, null, PreviewModels::bipedColor,
                    SoftRenderer.Material.OPAQUE, Set.of());
            Mat4 hand = heldItem(base, biped, "right_arm");
            hand.translate(0.0, 1.35 / 16.0, 1.6 / 16.0).rotateX(Math.PI / 2.0).translate(0.0, -0.1125, 0.084)
                    .rotateX(MopMotion.gripAngle(pose));
            PreviewModels.drawMop(renderer, mop, hand);
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "mop, third person", t,
                    stepName(input)));
        }
        finish("mop_third_person", frames, plot);
    }

    private void mopFirstPerson() throws IOException {
        PreviewModels.LoadedRig mop = PreviewModels.mopHandle(assets);
        MopScript script = MopScript.standard();
        Rig rig = MopMotion.FIRST_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        SoftRenderer renderer = new SoftRenderer(480, 270);
        CurvePlot plot = new CurvePlot("mop, first person");
        script.mark(plot);
        List<BufferedImage> frames = new ArrayList<>();
        int item = rig.part("item");
        for (float t = 0.0f; t < script.length(); t += TICKS_PER_FRAME) {
            MopMotion.Input input = script.input(t);
            MopMotion.firstPerson(input, target);
            Pose pose = smoothing.update(MopMotion.stateKey(input), target, t, MopMotion.blendTicks(input));
            for (Channel channel : new Channel[] {Channel.X, Channel.Y, Channel.Z, Channel.PITCH, Channel.YAW,
                    Channel.ROLL}) {
                plot.add(channel.name().toLowerCase(), t, pose.get(item, channel));
            }
            renderer.perspective(Mat4.identity(), 70.0);
            Mat4 transform = Mat4.identity().translate(0.56, -0.52, -0.72).rotateX(Math.toRadians(10.0))
                    .rotateY(Math.toRadians(7.0));
            itemPose(transform, pose, item, 1.0);
            PreviewModels.drawMop(renderer, mop, transform);
            BufferedImage frame = renderer.render(0x5A7FA8, 0x2C3A52);
            crosshair(frame);
            frames.add(label(frame, "mop, first person", t, stepName(input)));
        }
        finish("mop_first_person", frames, plot);
    }

    /**
     * A warrior weapon in third person: its whole scripted fight, held by the biped (a paired weapon's second half,
     * {@code <id>_off}, in the left hand).
     */
    private void warriorThirdPerson(String id, WarriorWeaponSpec spec, WeaponMotion motion) throws IOException {
        PreviewModels.LoadedRig weapon = PreviewModels.warriorWeapon(assets, id);
        PreviewModels.LoadedRig offWeapon = spec.paired() ? PreviewModels.warriorWeapon(assets, id + "_off") : null;
        motion.bind(spec, PreviewAnchors.load(assets, id), PreviewAnchors.load(assets, id + "_off"));
        WarriorScript script = WarriorScript.of(spec);
        Rig rig = WeaponMotion.THIRD_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        Pose biped = new Pose(PreviewModels.BIPED.rig());
        SoftRenderer renderer = new SoftRenderer(400, 400);
        CurvePlot plot = new CurvePlot(id + ", third person");
        script.mark(plot);
        List<BufferedImage> frames = new ArrayList<>();
        int main = rig.part("main_arm");
        int support = rig.part("support_arm");
        int body = rig.part("body");
        int grip = rig.part("item");
        int offGrip = rig.part("off_item");
        for (float t = 0.0f; t < script.length(); t += TICKS_PER_FRAME) {
            WeaponMotion.Input input = script.input(t);
            motion.thirdPerson(input, target);
            Pose pose = smoothing.update(motion.stateKey(input), target, t, motion.blendTicks(input));
            plot.add("main arm pitch", t, pose.get(main, Channel.PITCH));
            plot.add("main arm yaw", t, pose.get(main, Channel.YAW));
            plot.add("support arm pitch", t, pose.get(support, Channel.PITCH));
            plot.add("body twist", t, pose.get(body, Channel.YAW));
            plot.add("grip pitch", t, pose.get(grip, Channel.PITCH));
            plot.add("grip yaw", t, pose.get(grip, Channel.YAW));

            biped.reset();
            warriorArm(pose, true, biped);
            warriorArm(pose, false, biped);
            biped.set(PreviewModels.BIPED.rig().part("body"), Channel.YAW, pose.get(body, Channel.YAW));
            walkLegs(biped, input.walkPhase(), input.walkAmount());

            renderer.orthographic(orbit(0.0, 1.0, 0.6, 60.0, 14.0), 62.0);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).rotateY(motion.bodySpin(input))
                    .scale(-1.0, -1.0, 1.0).scale(0.9375, 0.9375, 0.9375).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, PreviewModels.BIPED, biped, base, null, PreviewModels::bipedColor,
                    SoftRenderer.Material.OPAQUE, Set.of());
            Mat4 hand = heldItem(base, biped, "right_arm");
            hand.translate(0.0, 1.35 / 16.0, 1.6 / 16.0).rotateX(Math.PI / 2.0).translate(0.0, -0.1125, 0.084)
                    .rotateX(motion.gripPitch(pose)).rotateY(pose.get(grip, Channel.YAW))
                    .rotateZ(pose.get(grip, Channel.ROLL));
            PreviewModels.drawWeapon(renderer, weapon, hand);
            if (offWeapon != null) {
                Mat4 offHand = heldItem(base, biped, "left_arm", -1.0);
                offHand.translate(0.0, 1.35 / 16.0, 1.6 / 16.0).rotateX(Math.PI / 2.0).translate(0.0, -0.1125, 0.084)
                        .rotateX(motion.offGripPitch(pose)).rotateY(pose.get(offGrip, Channel.YAW))
                        .rotateZ(pose.get(offGrip, Channel.ROLL));
                PreviewModels.drawWeapon(renderer, offWeapon, offHand);
            }
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), id + ", third person", t,
                    script.label(t)));
        }
        finish(id + "_third_person", frames, plot);
    }

    /** A warrior weapon in first person: its whole scripted fight as the player sees it (both halves of a pair). */
    private void warriorFirstPerson(String id, WarriorWeaponSpec spec, WeaponMotion motion) throws IOException {
        PreviewModels.LoadedRig weapon = PreviewModels.warriorWeapon(assets, id);
        PreviewModels.LoadedRig offWeapon = spec.paired() ? PreviewModels.warriorWeapon(assets, id + "_off") : null;
        motion.bind(spec, PreviewAnchors.load(assets, id), PreviewAnchors.load(assets, id + "_off"));
        WarriorScript script = WarriorScript.of(spec);
        Rig rig = WeaponMotion.FIRST_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        SoftRenderer renderer = new SoftRenderer(480, 270);
        CurvePlot plot = new CurvePlot(id + ", first person");
        script.mark(plot);
        List<BufferedImage> frames = new ArrayList<>();
        int item = rig.part("item");
        int offItem = rig.part("off_item");
        for (float t = 0.0f; t < script.length(); t += TICKS_PER_FRAME) {
            WeaponMotion.Input input = script.input(t);
            motion.firstPerson(input, target);
            Pose pose = smoothing.update(motion.stateKey(input), target, t, motion.blendTicks(input));
            for (Channel channel : new Channel[] {Channel.X, Channel.Y, Channel.Z, Channel.PITCH, Channel.YAW,
                    Channel.ROLL}) {
                plot.add(channel.name().toLowerCase(), t, pose.get(item, channel));
            }
            renderer.perspective(Mat4.identity(), 70.0);
            Mat4 transform = Mat4.identity().translate(0.56, -0.52, -0.72).rotateX(Math.toRadians(10.0))
                    .rotateY(Math.toRadians(7.0));
            itemPose(transform, pose, item, 1.0);
            double scale = motion.firstPersonScale();
            transform.scale(scale, scale, scale);
            PreviewModels.drawWeapon(renderer, weapon, transform);
            if (offWeapon != null) {
                Mat4 offTransform = Mat4.identity().translate(-0.56, -0.52, -0.72).rotateX(Math.toRadians(10.0))
                        .rotateY(Math.toRadians(-7.0));
                itemPose(offTransform, pose, offItem, -1.0);
                offTransform.scale(scale, scale, scale);
                PreviewModels.drawWeapon(renderer, offWeapon, offTransform);
            }
            BufferedImage frame = renderer.render(0x5A7FA8, 0x2C3A52);
            crosshair(frame);
            frames.add(label(frame, id + ", first person", t, script.label(t)));
        }
        finish(id + "_first_person", frames, plot);
    }

    private void blowerThirdPerson() throws IOException {
        List<PreviewModels.Element> blower = PreviewModels.itemElements(assets, "bubble_blower", "toy_parts");
        Rig rig = BlowerMotion.THIRD_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        Pose biped = new Pose(PreviewModels.BIPED.rig());
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot("bubble blower, third person: arm");
        plot.mark(15, "blow");
        plot.mark(75, "release");
        plot.mark(100, "short blow");
        plot.mark(110, "release");
        List<BufferedImage> frames = new ArrayList<>();
        int arm = rig.part("arm");
        for (float t = 0.0f; t < 130.0f; t += TICKS_PER_FRAME) {
            BlowerMotion.Input input = blowerInput(t, 0.0f);
            BlowerMotion.thirdPerson(input, target);
            Pose pose = smoothing.update(input.blowing(), target, t, BlowerMotion.BLEND_TICKS);
            plot.add("arm pitch", t, pose.get(arm, Channel.PITCH));
            plot.add("arm yaw", t, pose.get(arm, Channel.YAW));
            plot.add("raw arm pitch", t, target.get(arm, Channel.PITCH));
            biped.reset();
            int right = PreviewModels.BIPED.rig().part("right_arm");
            biped.set(right, Channel.PITCH, pose.get(arm, Channel.PITCH));
            biped.set(right, Channel.YAW, pose.get(arm, Channel.YAW));
            biped.set(right, Channel.ROLL, pose.get(arm, Channel.ROLL));
            renderer.orthographic(orbit(0.0, 1.2, 0.0, 35.0, 10.0), 130.0);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).scale(-1.0, -1.0, 1.0).scale(0.9375, 0.9375, 0.9375)
                    .translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, PreviewModels.BIPED, biped, base, null, PreviewModels::bipedColor,
                    SoftRenderer.Material.OPAQUE, Set.of());
            Mat4 hand = heldItem(base, biped, "right_arm");
            hand.translate(0.0, 1.35 / 16.0, 1.6 / 16.0).rotateX(Math.PI / 2.0).scale(0.45, 0.45, 0.45);
            PreviewModels.drawElements(renderer, blower, hand);
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "bubble blower", t,
                    input.blowing() ? "blowing" : "idle"));
        }
        finish("blower_third_person", frames, plot);
    }

    private void blowerFirstPerson() throws IOException {
        List<PreviewModels.Element> blower = PreviewModels.itemElements(assets, "bubble_blower", "toy_parts");
        Rig rig = BlowerMotion.FIRST_PERSON;
        Inertializer smoothing = new Inertializer(rig);
        Pose target = new Pose(rig);
        SoftRenderer renderer = new SoftRenderer(480, 270);
        CurvePlot plot = new CurvePlot("bubble blower, first person");
        plot.mark(15, "blow");
        plot.mark(75, "release");
        plot.mark(100, "short blow");
        plot.mark(110, "release");
        List<BufferedImage> frames = new ArrayList<>();
        int item = rig.part("item");
        for (float t = 0.0f; t < 130.0f; t += TICKS_PER_FRAME) {
            BlowerMotion.Input input = blowerInput(t, 1.0f);
            BlowerMotion.firstPerson(input, target);
            Pose pose = smoothing.update(input.blowing(), target, t, BlowerMotion.BLEND_TICKS);
            for (Channel channel : new Channel[] {Channel.X, Channel.Y, Channel.Z, Channel.PITCH, Channel.ROLL}) {
                plot.add(channel.name().toLowerCase(), t, pose.get(item, channel));
            }
            renderer.perspective(Mat4.identity(), 70.0);
            Mat4 transform = Mat4.identity().translate(0.56, -0.52, -0.72);
            itemPose(transform, pose, item, 1.0);
            transform.translate(1.5 / 16.0, 1.0 / 16.0, -3.0 / 16.0).rotateY(Math.toRadians(4.0))
                    .scale(0.45, 0.45, 0.45);
            PreviewModels.drawElements(renderer, blower, transform);
            BufferedImage frame = renderer.render(0x5A7FA8, 0x2C3A52);
            crosshair(frame);
            frames.add(label(frame, "bubble blower, first person", t, input.blowing() ? "blowing" : "idle"));
        }
        finish("blower_first_person", frames, plot);
    }

    private void gunFirstPerson() throws IOException {
        List<PreviewModels.Element> gun = PreviewModels.itemElements(assets, "bubble_gun_small_full_0", "toy_parts");
        GunMotion.Sway sway = new GunMotion.Sway();
        Pose pose = new Pose(GunMotion.FIRST_PERSON);
        int item = GunMotion.FIRST_PERSON.part("item");
        SoftRenderer renderer = new SoftRenderer(480, 270);
        CurvePlot plot = new CurvePlot("bubble gun, first person: sway and recoil");
        plot.mark(20, "turn right");
        plot.mark(45, "strafe");
        plot.mark(70, "single");
        plot.mark(90, "burst");
        plot.mark(115, "big bubble");
        List<BufferedImage> frames = new ArrayList<>();
        int steppedTicks = 0;
        float lastStrafe = 0.0f;
        for (float t = 0.0f; t < 145.0f; t += TICKS_PER_FRAME) {
            while (steppedTicks < (int) t) {
                steppedTicks++;
                float turn = steppedTicks >= 20 && steppedTicks < 30 ? 6.0f : 0.0f;
                float strafe = steppedTicks >= 45 && steppedTicks < 60 ? 0.15f : 0.0f;
                sway.step(turn, 0.0f, strafe, strafe - lastStrafe);
                lastStrafe = strafe;
            }
            float delta = t - (int) t;
            GunMotion.Input input = gunInput(t, sway, delta);
            GunMotion.firstPerson(input, pose);
            for (Channel channel : new Channel[] {Channel.Z, Channel.Y, Channel.PITCH, Channel.YAW, Channel.ROLL}) {
                plot.add(channel.name().toLowerCase(), t, pose.get(item, channel));
            }
            plot.add("soap slosh", t, sway.soap(delta));
            renderer.perspective(Mat4.identity(), 70.0);
            Mat4 transform = Mat4.identity().translate(0.56, -0.52, -0.72);
            itemPose(transform, pose, item, 1.0);
            transform.translate(1.5 / 16.0, 1.0 / 16.0, -3.0 / 16.0).rotateY(Math.toRadians(4.0))
                    .scale(0.45, 0.45, 0.45);
            PreviewModels.drawElements(renderer, gun, transform);
            BufferedImage frame = renderer.render(0x5A7FA8, 0x2C3A52);
            crosshair(frame);
            frames.add(label(frame, "bubble gun, first person", t, gunState(t)));
        }
        finish("gun_first_person", frames, plot);
    }

    /** Shots: a single at 70, a burst at 90, the big bubble at 115. */
    private static GunMotion.Input gunInput(float t, GunMotion.Sway sway, float delta) {
        float yaw = sway.yaw(delta);
        float pitch = sway.pitch(delta);
        float roll = sway.roll(delta);
        if (t >= 115.0f) {
            return new GunMotion.Input(yaw, pitch, roll, t - 115.0f, 1, 0.0f, 1.6f, true);
        }
        if (t >= 90.0f) {
            return new GunMotion.Input(yaw, pitch, roll, t - 90.0f, 3, 2.0f, 0.75f, false);
        }
        if (t >= 70.0f) {
            return new GunMotion.Input(yaw, pitch, roll, t - 70.0f, 1, 0.0f, 1.0f, false);
        }
        return new GunMotion.Input(yaw, pitch, roll, -1.0f, 0, 0.0f, 0.0f, false);
    }

    private static String gunState(float t) {
        if (t >= 115.0f) {
            return "big bubble";
        }
        if (t >= 90.0f) {
            return "burst";
        }
        if (t >= 70.0f) {
            return "single shot";
        }
        if (t >= 45.0f && t < 60.0f) {
            return "strafing";
        }
        return t >= 20.0f && t < 30.0f ? "turning" : "idle";
    }

    private void bubbleHat() throws IOException {
        SoftRenderer.Texture hatTexture =
                SoftRenderer.Texture.load(assets.resolve("textures/models/armor/bubble_king_bubble_hat.png"));
        HatMotion.Wobble wobble = new HatMotion.Wobble();
        Pose hat = new Pose(HatMotion.RIG);
        Pose biped = new Pose(PreviewModels.BIPED.rig());
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot("bubble hat: jelly springs");
        plot.mark(15, "run");
        plot.mark(45, "stop");
        plot.mark(60, "jump");
        plot.mark(85, "strafe");
        List<BufferedImage> frames = new ArrayList<>();
        int steppedTicks = 0;
        double height = 0.0;
        double verticalSpeed = 0.0;
        float walkPhase = 0.0f;
        for (float t = 0.0f; t < 130.0f; t += TICKS_PER_FRAME) {
            while (steppedTicks < (int) t) {
                steppedTicks++;
                double forward = steppedTicks >= 15 && steppedTicks < 45 ? 0.28 : 0.0;
                double side = steppedTicks >= 85 && steppedTicks < 100 ? 0.2 : 0.0;
                if (steppedTicks == 60) {
                    verticalSpeed = 0.42;
                }
                double before = height;
                if (height > 0.0 || verticalSpeed > 0.0) {
                    height = Math.max(0.0, height + verticalSpeed);
                    verticalSpeed = height > 0.0 ? (verticalSpeed - 0.08) * 0.98 : 0.0;
                }
                wobble.step(forward, side, height - before, 0.0f);
            }
            float delta = t - (int) t;
            boolean running = t >= 15.0f && t < 45.0f;
            walkPhase += running ? TICKS_PER_FRAME * 0.9f : 0.0f;
            HatMotion.pose(new HatMotion.Input(wobble.forwardLean(delta), wobble.sideLean(delta),
                    wobble.squash(delta), 1.33f, t), hat);
            int bubble = HatMotion.RIG.part("bubble");
            plot.add("forward lean", t, hat.get(bubble, Channel.PITCH));
            plot.add("side lean", t, hat.get(bubble, Channel.ROLL));
            plot.add("height", t, hat.get(bubble, Channel.SCALE_Y));
            biped.reset();
            walkLegs(biped, walkPhase, running ? 0.9f : 0.0f);
            renderer.orthographic(orbit(0.0, 1.6, 0.0, 60.0, 10.0), 110.0);
            ground(renderer);
            Mat4 base = Mat4.identity().translate(0.0, height, 0.0).rotateY(Math.PI).scale(-1.0, -1.0, 1.0)
                    .scale(0.9375, 0.9375, 0.9375).translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, PreviewModels.BIPED, biped, base, null, PreviewModels::bipedColor,
                    SoftRenderer.Material.OPAQUE, Set.of());
            BoxMesh.draw(renderer, HatMotion.SPEC, hat, base.copy().translate(0.0, -0.5, 0.0), hatTexture,
                    part -> 0, SoftRenderer.Material.TRANSLUCENT, Set.of());
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "bubble hat", t,
                    running ? "running" : t >= 60 && t < 80 ? "jump" : t >= 85 && t < 100 ? "strafing" : "idle"));
        }
        finish("bubble_hat", frames, plot);
    }

    private void cape() throws IOException {
        PreviewModels.LoadedRig decor = PreviewModels.boxModel(assets.resolve("armor_decor/summoner.json"),
                List.of("chest_body"), assets.resolve("textures/models/armor/bubble_king_decor.png"),
                Integer.MAX_VALUE);
        Pose decorPose = new Pose(decor.spec().rig());
        Pose biped = new Pose(PreviewModels.BIPED.rig());
        Follower lift = new Follower(CapeMotion.FOLLOW_TICKS);
        SoftRenderer renderer = new SoftRenderer(320, 320);
        CurvePlot plot = new CurvePlot("cape: lift follows speed");
        plot.mark(15, "walk");
        plot.mark(40, "sprint");
        plot.mark(65, "stop");
        plot.mark(90, "sneak");
        List<BufferedImage> frames = new ArrayList<>();
        float walkPhase = 0.0f;
        for (float t = 0.0f; t < 120.0f; t += TICKS_PER_FRAME) {
            float speed = t >= 15.0f && t < 40.0f ? 0.22f : t >= 40.0f && t < 65.0f ? 0.36f : 0.0f;
            float limbs = speed > 0.0f ? Math.min(1.0f, speed * 3.5f) : 0.0f;
            boolean sneaking = t >= 90.0f && t < 110.0f;
            walkPhase += limbs * TICKS_PER_FRAME;
            float smoothed = lift.update(CapeMotion.targetLift(speed, limbs, sneaking), t);
            float pitch = CapeMotion.pitch(smoothed, limbs, t);
            plot.add("target lift", t, CapeMotion.targetLift(speed, limbs, sneaking));
            plot.add("cape pitch", t, pitch);
            decorPose.copyFrom(decor.rest());
            for (int i = 0; i < decor.spec().parts().size(); i++) {
                if (decor.spec().parts().get(i).name().startsWith("cape_")) {
                    decorPose.set(i, Channel.PITCH, pitch);
                }
            }
            biped.reset();
            walkLegs(biped, walkPhase, limbs);
            renderer.orthographic(orbit(0.0, 1.0, 0.0, 120.0, 12.0), 120.0);
            ground(renderer);
            Mat4 base = Mat4.identity().rotateY(Math.PI).scale(-1.0, -1.0, 1.0).scale(0.9375, 0.9375, 0.9375)
                    .translate(0.0, -1.501, 0.0);
            BoxMesh.draw(renderer, PreviewModels.BIPED, biped, base, null, PreviewModels::bipedColor,
                    SoftRenderer.Material.OPAQUE, Set.of());
            BoxMesh.draw(renderer, decor.spec(), decorPose, base, decor.texture(), part -> 0,
                    SoftRenderer.Material.TRANSLUCENT, Set.of());
            String state = sneaking ? "sneaking" : speed > 0.3f ? "sprinting" : speed > 0.0f ? "walking" : "idle";
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "summoner cape", t, state));
        }
        finish("cape", frames, plot);
    }

    private void grenade() throws IOException {
        List<PreviewModels.Element> model = PreviewModels.itemElements(assets, "soap_grenade", "toy_parts");
        Pose pose = new Pose(GrenadeMotion.RIG);
        int part = GrenadeMotion.RIG.part("grenade");
        SoftRenderer renderer = new SoftRenderer(400, 300);
        CurvePlot plot = new CurvePlot("soap grenade: tumble");
        List<BufferedImage> frames = new ArrayList<>();
        float spin = 0.0f;
        float spinSpeed = 30.0f;
        for (float t = 0.0f; t < 40.0f; t += TICKS_PER_FRAME) {
            spinSpeed *= (float) Math.pow(0.985, TICKS_PER_FRAME);
            spin += spinSpeed * TICKS_PER_FRAME;
            GrenadeMotion.pose(90.0f, spin, pose);
            plot.add("tumble", t, pose.get(part, Channel.PITCH) % (float) (Math.PI * 2.0));
            plot.add("rock", t, pose.get(part, Channel.ROLL));
            double x = -1.4 + t * 0.07;
            double y = 0.4 + 0.09 * t - 0.0042 * t * t;
            renderer.orthographic(orbit(0.0, 0.8, 0.0, 0.0, 8.0), 110.0);
            ground(renderer);
            Mat4 transform = Mat4.identity().translate(x, y, 0.0)
                    .rotateY(pose.get(part, Channel.YAW)).rotateX(pose.get(part, Channel.PITCH))
                    .rotateZ(pose.get(part, Channel.ROLL)).scale(0.7, 0.7, 0.7);
            PreviewModels.drawElements(renderer, model, transform);
            frames.add(label(renderer.render(BACKGROUND_TOP, BACKGROUND_BOTTOM), "soap grenade", t, "flying"));
        }
        finish("grenade", frames, plot);
    }

    /** Charts of the film bubble timing (no frames: the film itself is drawn by the game's own mesh code). */
    private void bubbleTiming() throws IOException {
        CurvePlot plot = new CurvePlot("film bubbles: release, omen, held, burst droplet");
        for (float t = 0.0f; t <= 30.0f; t += 0.25f) {
            BubbleMotion.Floating floating = BubbleMotion.floating(t, 6.0f, 0.5f);
            plot.add("release: detach", t, floating.detach());
            plot.add("release: wobble", t, floating.wobble());
            plot.add("release: pull", t, floating.pull());
            BubbleMotion.Held held = BubbleMotion.held(t, Math.min(1.0f, t / 30.0f));
            plot.add("held: tremble", t, held.tremble());
            BubbleMotion.Omen omen = BubbleMotion.omen(t / 30.0f, t / 6.0f);
            plot.add("omen: shrink (0..1 over chart)", t, omen.shrink());
            BubbleMotion.Droplet droplet = BubbleMotion.droplet(t / 30.0f);
            plot.add("droplet: spread", t, droplet.spread());
            plot.add("droplet: rise", t, droplet.rise());
        }
        Files.createDirectories(output);
        plot.write(output.resolve("bubble_timing_curves.png"));
        report.append("bubble_timing (chart only)\n").append(plot.roughness());
    }

    // ---- Helpers ----

    /** Blowing from tick 15 to 75 and briefly from 100 to 110; growth fills up over 50 ticks of blowing. */
    private static BlowerMotion.Input blowerInput(float t, float growthScale) {
        boolean blowing = (t >= 15.0f && t < 75.0f) || (t >= 100.0f && t < 110.0f);
        float start = t >= 100.0f ? 100.0f : 15.0f;
        float held = blowing ? t - start : 0.0f;
        float growth = Math.min(1.0f, held / 50.0f) * growthScale;
        float idlePitch = (float) Math.sin(t * 0.067f) * 0.05f;
        float idleRoll = (float) Math.cos(t * 0.09f) * 0.05f + 0.05f;
        return new BlowerMotion.Input(blowing, held, growth, t, 0.0f, 0.0f, idlePitch, 0.0f, idleRoll);
    }

    private static String stepName(MopMotion.Input input) {
        if (input.swinging()) {
            return "swing";
        }
        if (input.move() != null) {
            return input.move().name().toLowerCase().replace('_', ' ');
        }
        if (input.sprinting()) {
            return "sprint";
        }
        return input.walkAmount() > 0.0f ? "walk" : "idle";
    }

    /** A warrior's arm on the biped: its angles, and its shoulder carried round with the body's twist. */
    private static void warriorArm(Pose pose, boolean main, Pose biped) {
        int part = main ? WeaponMotion.THIRD_PERSON.part("main_arm") : WeaponMotion.THIRD_PERSON.part("support_arm");
        int index = PreviewModels.BIPED.rig().part(main ? "right_arm" : "left_arm");
        var arm = PreviewModels.BIPED.parts().get(index);
        double[] shoulder = WeaponKinematics.shoulder(pose, main);
        biped.set(index, Channel.PITCH, pose.get(part, Channel.PITCH));
        biped.set(index, Channel.YAW, pose.get(part, Channel.YAW));
        biped.set(index, Channel.ROLL, pose.get(part, Channel.ROLL));
        biped.set(index, Channel.X, (float) shoulder[0] - arm.pivotX());
        biped.set(index, Channel.Z, (float) shoulder[2] - arm.pivotZ());
    }

    private static void copyArm(Pose from, int part, Pose biped, String arm) {
        int index = PreviewModels.BIPED.rig().part(arm);
        biped.set(index, Channel.PITCH, from.get(part, Channel.PITCH));
        biped.set(index, Channel.YAW, from.get(part, Channel.YAW));
        biped.set(index, Channel.ROLL, from.get(part, Channel.ROLL));
        biped.set(index, Channel.Z, from.get(part, Channel.Z));
    }

    private static void walkLegs(Pose biped, float phase, float amount) {
        float swing = (float) Math.cos(phase * 0.6662f) * 1.4f * amount;
        biped.set(PreviewModels.BIPED.rig().part("right_leg"), Channel.PITCH, swing);
        biped.set(PreviewModels.BIPED.rig().part("left_leg"), Channel.PITCH, -swing);
    }

    /** Where a held item starts: the arm's transform, then the game's held item offsets. */
    private static Mat4 heldItem(Mat4 base, Pose biped, String arm) {
        return heldItem(base, biped, arm, 1.0);
    }

    /** As {@link #heldItem(Mat4, Pose, String)}; {@code side} is -1 for the left arm (the game mirrors the offset). */
    private static Mat4 heldItem(Mat4 base, Pose biped, String arm, double side) {
        int index = PreviewModels.BIPED.rig().part(arm);
        var part = PreviewModels.BIPED.parts().get(index);
        return base.copy()
                .translate((part.pivotX() + biped.get(index, Channel.X)) / 16.0,
                        (part.pivotY() + biped.get(index, Channel.Y)) / 16.0,
                        (part.pivotZ() + biped.get(index, Channel.Z)) / 16.0)
                .rotateZ(biped.get(index, Channel.ROLL))
                .rotateY(biped.get(index, Channel.YAW))
                .rotateX(biped.get(index, Channel.PITCH))
                .rotateX(-Math.PI / 2.0).rotateY(Math.PI).translate(side / 16.0, 0.125, -0.625);
    }

    /**
     * The first person item pose as the game applies it: offset, then yaw, pitch and roll; {@code side} is -1 for
     * the left hand, which mirrors the sideways offset, yaw and roll.
     */
    private static void itemPose(Mat4 transform, Pose pose, int item, double side) {
        transform.translate(side * pose.get(item, Channel.X) / 16.0, pose.get(item, Channel.Y) / 16.0,
                        pose.get(item, Channel.Z) / 16.0)
                .rotateY(side * pose.get(item, Channel.YAW))
                .rotateX(pose.get(item, Channel.PITCH))
                .rotateZ(side * pose.get(item, Channel.ROLL));
    }

    /** A camera circling the point: yaw from the front (where models face), pitch from above, in degrees. */
    private static Mat4 orbit(double x, double y, double z, double yawDegrees, double pitchDegrees) {
        return Mat4.identity().rotateX(Math.toRadians(pitchDegrees)).rotateY(-Math.toRadians(yawDegrees))
                .translate(-x, -y, -z);
    }

    private static void ground(SoftRenderer renderer) {
        double size = 1.5;
        renderer.quad(new double[][] {{-size, 0, -size}, {size, 0, -size}, {size, 0, size}, {-size, 0, size}},
                null, null, GROUND, SoftRenderer.Material.OPAQUE);
    }

    private static void crosshair(BufferedImage frame) {
        int cx = frame.getWidth() / 2;
        int cy = frame.getHeight() / 2;
        for (int d = -5; d <= 5; d++) {
            frame.setRGB(cx + d, cy, 0xFFFFFF);
            frame.setRGB(cx, cy + d, 0xFFFFFF);
        }
    }

    private static BufferedImage label(BufferedImage frame, String scene, float time, String state) {
        Graphics2D g = frame.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            g.setColor(Color.WHITE);
            g.drawString(scene, 8, 18);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
            g.setColor(new Color(0xCFE3FF));
            g.drawString(String.format("t=%5.1f  %s", time, state), 8, 34);
        } finally {
            g.dispose();
        }
        return frame;
    }

    private void finish(String name, List<BufferedImage> frames, CurvePlot plot) throws IOException {
        Files.createDirectories(output);
        GifWriter.write(output.resolve(name + ".gif"), frames, FRAME_DELAY);
        writeSheet(output.resolve(name + "_frames.png"), frames);
        plot.write(output.resolve(name + "_curves.png"));
        report.append(name).append(" (").append(frames.size()).append(" frames)\n").append(plot.roughness());
    }

    private static void writeSheet(Path file, List<BufferedImage> frames) throws IOException {
        int count = SHEET_COLUMNS * SHEET_ROWS;
        int width = frames.get(0).getWidth() / 2;
        int height = frames.get(0).getHeight() / 2;
        BufferedImage sheet = new BufferedImage(width * SHEET_COLUMNS, height * SHEET_ROWS, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            for (int i = 0; i < count; i++) {
                int frame = (int) ((long) i * (frames.size() - 1) / Math.max(1, count - 1));
                g.drawImage(frames.get(frame), (i % SHEET_COLUMNS) * width, (i / SHEET_COLUMNS) * height, width,
                        height, null);
            }
        } finally {
            g.dispose();
        }
        if (!ImageIO.write(sheet, "png", file.toFile())) {
            throw new IOException("No PNG writer");
        }
    }
}
