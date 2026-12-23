package com.example.bubblegun.client.slash;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.example.bubblegun.client.warrior.WarriorAnimations;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The swings of warrior weapons held by anyone, in both views: every time a weapon is drawn in a hand it is
 * recorded here ({@link SwingTrail}) and its trail drawn after it ({@link SlashRenderer}) in its weapon's style
 * ({@link SlashStyles}), following the very points of its blade ({@link BladeAnchors}). Nothing is sent over the
 * network: every client sees the same swings because every client plays the same animations.
 */
@Environment(EnvType.CLIENT)
public final class WeaponSlashes {

    /** Draws a ghost of a weapon with the current matrix, tinted with an ARGB colour (for afterimages). */
    @FunctionalInterface
    public interface Ghost {
        void draw(MatrixStack matrices, VertexConsumerProvider consumers, int color);
    }

    /** A trail not drawn for this long (ticks) is forgotten. */
    private static final double STALE_TICKS = 60.0;
    private static final double CLEANUP_TICKS = 100.0;
    /** The game draws held items in first person at this fixed field of view, whatever the setting. */
    private static final double HAND_FOV_DEGREES = 70.0;
    /** A parry is a quick flick: shown as a short blow striking two ticks in. */
    private static final WarriorWeaponSpec.MoveTiming PARRY_TIMING = new WarriorWeaponSpec.MoveTiming(10, 2);

    /** Ticks over which a blade's speed is measured. */
    private static final double VELOCITY_SPAN = 0.5;

    private static final Map<Long, SwingTrail> TRAILS = new HashMap<>();
    private static double lastCleanup;

    private WeaponSlashes() {
    }

    /** Starts the clock and forgets every trail on joining a world. Call once from the client entrypoint. */
    public static void register() {
        SlashClock.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> TRAILS.clear());
    }

    /**
     * Records a weapon just drawn in a hand and draws its trail. Call with the matrices at the weapon's model space
     * (blocks, grip at the origin).
     *
     * @param itemId      the weapon's item id (its style)
     * @param modelId     the model drawn (its blade anchors; a pair's halves have their own)
     * @param offHalf     whether this is a pair's second half
     * @param firstPerson whether it is drawn in first person
     * @param master      whether its trail is golden (Master mastery)
     * @param ghost       draws the weapon for afterimages, or {@code null} for none
     */
    public static void held(LivingEntity holder, String itemId, String modelId, boolean offHalf, boolean firstPerson,
                            boolean master, MatrixStack matrices, VertexConsumerProvider consumers,
                            @Nullable Ghost ghost) {
        VisualConfig config = VisualConfig.get();
        SlashStyle style = SlashStyles.of(itemId);
        WeaponAnchors anchors = BladeAnchors.of(modelId);
        if (!config.weaponTrails() || style == null || anchors == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = client.gameRenderer.getCamera();
        double now = SlashClock.now();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        long key = holder.getId() * 4L + (offHalf ? 1L : 0L) + (firstPerson ? 2L : 0L);
        SwingTrail trail = TRAILS.computeIfAbsent(key, ignored -> new SwingTrail(camera.getPos()));
        Matrix4f model = new Matrix4f(matrices.peek().getPositionMatrix());
        trail.record(now, model, camera.getPos(), firstPerson ? camera.getRotation() : null,
                moment(holder, style, tickDelta));
        SlashRenderer.Scale scale = scale(config.intensity());
        trail.prune(now, style.life() * scale.life() * 1.5f + 2.0f);
        float stretch = firstPerson ? stretch(client) : 1.0f;
        trail.stretch(stretch);
        Matrix4f worldToLocal = new Matrix4f(model).invert().mul(baseFromWorld(trail.origin(), camera, firstPerson,
                stretch));
        Vector3f velocity = tipVelocity(trail, anchors, stretch);
        if (!offHalf) {
            trail.tipVelocity(velocity);
        }
        int glow = master ? SlashRenderer.gold() : offHalf ? style.offGlow() : style.glow();
        SwingSparks.emit(trail, anchors, style, glow, velocity, stretch, firstPerson, now);
        SlashRenderer.draw(trail, anchors, style, glow, scale, now, worldToLocal, stretch, matrices, consumers,
                ghost == null ? null : ghost::draw);
        cleanup(now);
    }

    /**
     * Records a part of a weapon in flight (a thrown chakram, a blade out on its chain) and draws its trail. Call
     * with the matrices at the part's model space (blocks) in the world pass.
     *
     * @param part     tells several trails of one entity apart
     * @param itemId   the weapon's item id (its style)
     * @param anchors  the line its trail sweeps
     * @param glow     colour of the outer glow
     * @param strength how strongly it shows (1 normally; more when it is whipped back)
     * @param ghosts   afterimages it leaves
     */
    public static void flying(Entity entity, int part, String itemId, WeaponAnchors anchors, int glow, float strength,
                              int ghosts, MatrixStack matrices, VertexConsumerProvider consumers,
                              @Nullable Ghost ghost) {
        VisualConfig config = VisualConfig.get();
        SlashStyle style = SlashStyles.of(itemId);
        if (!config.weaponTrails() || style == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = client.gameRenderer.getCamera();
        double now = SlashClock.now();
        long key = -(entity.getId() * 4L + part) - 1L;
        SwingTrail trail = TRAILS.computeIfAbsent(key, ignored -> new SwingTrail(camera.getPos()));
        Matrix4f model = new Matrix4f(matrices.peek().getPositionMatrix());
        trail.record(now, model, camera.getPos(), null, new SwingTrail.Moment(1.0f, strength, 0.0f, ghosts));
        SlashRenderer.Scale scale = scale(config.intensity());
        trail.prune(now, style.life() * scale.life() * 1.5f + 2.0f);
        Matrix4f worldToLocal = new Matrix4f(model).invert().mul(baseFromWorld(trail.origin(), camera, false, 1.0f));
        SlashRenderer.draw(trail, anchors, style, glow, scale, now, worldToLocal, 1.0f, matrices, consumers,
                ghost == null ? null : ghost::draw);
        cleanup(now);
    }

    /**
     * Which way the blade of an entity's main-hand weapon is moving now (a unit vector in the world), from the
     * trail drawn last, or {@code null} if it is not moving or not being drawn. Impacts line their cuts up with it.
     */
    @Nullable
    public static Vec3d swingDirection(int entityId) {
        SwingTrail best = null;
        for (long key : new long[] {entityId * 4L, entityId * 4L + 2L}) {
            SwingTrail trail = TRAILS.get(key);
            if (trail != null && (best == null || trail.lastSeen() > best.lastSeen())) {
                best = trail;
            }
        }
        if (best == null || SlashClock.now() - best.lastSeen() > 2.0 || best.tipVelocity().lengthSquared() < 1.0e-4f) {
            return null;
        }
        Vector3f direction = new Vector3f(best.tipVelocity()).normalize();
        return new Vec3d(direction.x, direction.y, direction.z);
    }

    /**
     * Where a point of an entity's main-hand warrior weapon is in the world as it was drawn last (in either view;
     * in first person, where it shows on screen), for effects that sit on the weapon (a glowing core, a whirlpool
     * round its head). Only weapons with a swing style are followed, and only while trails are on.
     *
     * @param x the point in the weapon's model space, blocks (the grip at the origin, the blade along −z)
     * @return the point, or {@code null} if the weapon has not been drawn in the last two ticks
     */
    @Nullable
    public static Vec3d weaponPoint(int entityId, float x, float y, float z) {
        SwingTrail best = null;
        for (long key : new long[] {entityId * 4L, entityId * 4L + 2L}) {
            SwingTrail trail = TRAILS.get(key);
            if (trail != null && trail.drawable() && (best == null || trail.lastSeen() > best.lastSeen())) {
                best = trail;
            }
        }
        if (best == null || SlashClock.now() - best.lastSeen() > 2.0) {
            return null;
        }
        SwingTrail.Placement pose = new SwingTrail.Placement();
        best.placement(best.newest(), pose);
        Vector3f world = SwingTrail.toWorld(pose, new Vector3f(x, y, z), best.stretch(), new Vector3f());
        return best.origin().add(world.x, world.y, world.z);
    }

    /** How fast and which way the blade's tip moves at the newest frame (blocks per tick, in the world). */
    private static Vector3f tipVelocity(SwingTrail trail, WeaponAnchors anchors, float stretch) {
        if (!trail.drawable()) {
            return new Vector3f();
        }
        WeaponAnchors.Point tip = anchors.bladeTip();
        Vector3f model = new Vector3f(tip.x(), tip.y(), tip.z()).mul(1.0f / 16.0f);
        SwingTrail.Placement now = new SwingTrail.Placement();
        SwingTrail.Placement before = new SwingTrail.Placement();
        double newest = trail.newest();
        trail.placement(newest, now);
        trail.placement(newest - VELOCITY_SPAN, before);
        return SwingTrail.toWorld(now, model, stretch, new Vector3f())
                .sub(SwingTrail.toWorld(before, model, stretch, new Vector3f())).div((float) VELOCITY_SPAN);
    }

    /** What the holder's move is doing now, as far as its swing's look goes. */
    private static SwingTrail.Moment moment(LivingEntity holder, SlashStyle style, float tickDelta) {
        WarriorAnimations.Playing playing = WarriorAnimations.move(holder, tickDelta);
        WarriorWeaponItem weapon = WarriorAnimations.held(holder);
        if (playing == null || weapon == null) {
            return SwingTrail.Moment.IDLE;
        }
        WarriorMove move = playing.move();
        WarriorWeaponSpec spec = weapon.spec();
        float emphasis = emphasis(move, playing.power(), spec);
        if (emphasis <= 0.0f) {
            return SwingTrail.Moment.IDLE;
        }
        WarriorWeaponSpec.MoveTiming timing = move == WarriorMove.PARRY ? PARRY_TIMING : spec.timing(move);
        float strike = timing == null ? 0.0f : strike(timing, playing.elapsed(holder, tickDelta));
        boolean heavy = move == WarriorMove.CHARGED || move == WarriorMove.SPECIAL;
        float air = heavy ? style.heavyAir() * (move == WarriorMove.CHARGED ? 0.6f + 0.4f * playing.power() : 1.0f)
                : style.air();
        float ghosts = style.ghostMoves().contains(move) ? style.ghosts() : 0.0f;
        return new SwingTrail.Moment(strike, emphasis, air, ghosts);
    }

    /**
     * How strongly a move's swing shows: an ordinary blow 1, the combo's last blow more, a charged blow by its
     * charge, a special most; drawing and parrying a little; holding a block or a charge nothing.
     */
    private static float emphasis(WarriorMove move, float power, WarriorWeaponSpec spec) {
        if (move.combo()) {
            return move.comboIndex() == spec.comboLength() - 1 ? 1.2f : 1.0f;
        }
        return switch (move) {
            case AIR -> 1.1f;
            case COUNTER -> 1.25f;
            case CHARGED -> 1.15f + 0.35f * MathHelper.clamp(power, 0.0f, 1.0f);
            case SPECIAL -> 1.5f;
            case EQUIP -> 0.55f;
            case PARRY -> 0.75f;
            default -> 0.0f;
        };
    }

    /**
     * 0..1: how far into a strike of the move the weapon is: rising through the swing before each blow lands and
     * falling through its follow-through.
     */
    static float strike(WarriorWeaponSpec.MoveTiming timing, float elapsed) {
        float best = 0.0f;
        for (int index = 0; index < timing.strikes(); index++) {
            float at = timing.strikeAt(index);
            float lead = MathHelper.clamp(at * 0.7f, 2.0f, 7.0f);
            float follow = MathHelper.clamp((timing.duration() - at) * 0.5f, 1.5f, 5.0f);
            if (elapsed < at - lead || elapsed > at + follow) {
                continue;
            }
            float rise = SlashRenderer.smoothstep(at - lead, at - lead * 0.45f, elapsed);
            float fall = SlashRenderer.smoothstep(at + follow, at + follow * 0.4f, elapsed);
            best = Math.max(best, Math.min(rise, fall));
        }
        return best;
    }

    /** How the visual intensity scales the swings. */
    private static SlashRenderer.Scale scale(VisualConfig.Intensity intensity) {
        return switch (intensity) {
            case LOW -> new SlashRenderer.Scale(0.65f, 0.0f, false, -1);
            case STANDARD -> new SlashRenderer.Scale(1.0f, 1.0f, true, 0);
            case MAX -> new SlashRenderer.Scale(1.25f, 1.25f, true, 1);
        };
    }

    /**
     * The matrix from the world (relative to {@code origin}) to the space the weapon is drawn in: the world shifted
     * by the camera in third person; in first person the held item's view space, whose field of view is fixed.
     */
    static Matrix4f baseFromWorld(Vec3d origin, Camera camera, boolean firstPerson, float stretch) {
        Vec3d cameraPos = camera.getPos();
        Matrix4f matrix = new Matrix4f();
        if (firstPerson) {
            matrix.scale(1.0f / stretch, 1.0f / stretch, 1.0f)
                    .rotate(new Quaternionf(camera.getRotation()).conjugate());
        }
        return matrix.translate((float) (origin.x - cameraPos.x), (float) (origin.y - cameraPos.y),
                (float) (origin.z - cameraPos.z));
    }

    /** How much wider the world's view is than the held item's (see {@code WarriorFirstPerson#mainHandPoint}). */
    static float stretch(MinecraftClient client) {
        double worldFov = client.options.getFov().getValue();
        return (float) (Math.tan(Math.toRadians(worldFov) / 2.0) / Math.tan(Math.toRadians(HAND_FOV_DEGREES) / 2.0));
    }

    private static void cleanup(double now) {
        if (now - lastCleanup < CLEANUP_TICKS && now >= lastCleanup) {
            return;
        }
        lastCleanup = now;
        TRAILS.values().removeIf(trail -> now - trail.lastSeen() > STALE_TICKS || trail.lastSeen() > now);
    }
}
