package com.example.bubblegun.client.slash;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.anim.motion.warrior.LashShape;
import com.example.bubblegun.client.warrior.WarriorAnimations;
import com.example.bubblegun.client.warrior.WarriorModels;
import com.example.bubblegun.summoner.whip.WhipItem;
import com.example.bubblegun.visual.BubbleParticles;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.warrior.WarriorMove;
import com.example.bubblegun.warrior.WarriorWeaponItem;
import com.example.bubblegun.warrior.WarriorWeaponSpec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The lashes of the summoner's whips held by anyone, in both views. The handle is drawn as a weapon model; the lash
 * hangs from its tip, shaped by where the handle has pointed lately ({@link LashShape}), so it trails a swing, rolls
 * out when the handle stops and snaps straight in the crack. It is drawn as a braided tube with its own texture
 * (and what of it glows), its tip ({@code <id>_tip}) at the end. At rest only part of it hangs out (the rest wound
 * in the hand); drawing the whip uncoils it with a crack; every move swings it out in full.
 *
 * <p>Around it: a ribbon of light behind the fast tip, a flash and shock ring where it cracks with sparks thrown
 * off, bubbles along the lash as it uncoils and, when the whip is put away, the lash bursting into bubbles. Like
 * the swing trails ({@link WeaponSlashes}) nothing is sent over the network: every client plays the same moves.
 */
@Environment(EnvType.CLIENT)
public final class WhipLashes {

    /**
     * How one whip's lash looks.
     *
     * @param id        the whip's id: its textures {@code textures/item/whip/<id>_lash(_glow).png} and tip model
     * @param length    how long the lash is fully out, blocks (its crack lands this far past the hand)
     * @param rootZ     where the lash leaves the handle, pixels from the grip along -z
     * @param rootWidth how thick the lash is at the handle, pixels
     * @param tipWidth  how thick it is at the tip, pixels
     * @param color     its light (0xRRGGBB): ribbon, flash, sparks
     * @param secondary its second colour: the core of its ribbon, bubbles
     * @param heads     how many tips the lash ends in (fanned out round its end, each swaying on its own)
     * @param orbiters  how many crystals ({@code <id>_crystal}) float round the handle
     */
    public record Style(String id, float length, float rootZ, float rootWidth, float tipWidth, int color,
                        int secondary, int heads, int orbiters) {

        /**
         * @throws IllegalArgumentException if a size is not positive, or there is no tip or a negative number of
         *                                  crystals
         */
        public Style {
            if (length <= 0.0f || rootWidth <= 0.0f || tipWidth <= 0.0f) {
                throw new IllegalArgumentException("bad lash size for " + id);
            }
            if (heads < 1 || orbiters < 0) {
                throw new IllegalArgumentException("bad heads " + heads + " or crystals " + orbiters + " for " + id);
            }
        }

        /** A lash with one tip and nothing round its handle. */
        public Style(String id, float length, float rootZ, float rootWidth, float tipWidth, int color,
                     int secondary) {
            this(id, length, rootZ, rootWidth, tipWidth, color, secondary, 1, 0);
        }

        String crystalModel() {
            return id + "_crystal";
        }

        Identifier lashTexture() {
            return Identifier.of(BubbleGunMod.MOD_ID, "textures/item/whip/" + id + "_lash.png");
        }

        Identifier glowTexture() {
            return Identifier.of(BubbleGunMod.MOD_ID, "textures/item/whip/" + id + "_lash_glow.png");
        }

        String tipModel() {
            return id + "_tip";
        }
    }

    private static final float PIXEL = 1.0f / 16.0f;
    /** Several heads: how far apart they fan (radians) and how much wider as they bite. */
    private static final float HEAD_SPREAD = 0.45f;
    private static final float HEAD_LUNGE = 0.35f;
    /** Crystals round the handle: how fast they circle (radians per tick), how far out, where along it, bobbing. */
    private static final float ORBIT_RATE = 0.05f;
    private static final float ORBIT_RADIUS = 7.0f * PIXEL;
    private static final float ORBIT_Z = -5.5f * PIXEL;
    private static final float ORBIT_BOB = 0.6f * PIXEL;
    private static final int SEGMENTS = 20;
    /** How far back the handle's poses are kept (the lash's tip lags at most this much), ticks. */
    private static final double HISTORY_TICKS = 8.0;
    /** How much of the lash hangs out at rest. */
    private static final float REST_SHARE = 0.32f;
    /** How much of it a charge whirls round. */
    private static final float CHARGE_SHARE = 0.7f;
    /** How long ago the handle pointed the way the tip points (ticks): at rest, swinging, cracking, whirling. */
    private static final float LAG_REST = 3.2f;
    private static final float LAG_SWING = 2.4f;
    private static final float LAG_CRACK = 1.2f;
    private static final float LAG_CHARGE = 1.6f;
    /** How much it sags: at rest, swinging, cracking (pulled straight), whirling. */
    private static final float DROOP_REST = 1.8f;
    private static final float DROOP_SWING = 0.7f;
    private static final float DROOP_CRACK = 0.05f;
    private static final float DROOP_CHARGE = 0.25f;
    private static final float SWAY_REST = 0.35f;
    /** How fast the lash pays out and is wound back, and how fast its sag and lag follow the move, per tick. */
    private static final float PAY_OUT_RATE = 0.7f;
    private static final float WIND_IN_RATE = 0.12f;
    private static final float FOLLOW_RATE = 1.2f;
    /** Ticks after the drawing crack the lash starts winding back in. */
    private static final float EQUIP_HOLD = 4.0f;
    /** The crack comes this long after the blow, once the tip has caught up with the stopped handle (ticks). */
    private static final float CRACK_DELAY = 0.5f;
    private static final float FLASH_TICKS = 5.0f;
    /** The ribbon behind the tip: how long it lasts (ticks), its width (blocks) and the tip speeds it shows from. */
    private static final double RIBBON_TICKS = 3.0;
    private static final float RIBBON_WIDTH = 0.26f;
    private static final float RIBBON_CORE_WIDTH = 0.08f;
    private static final float RIBBON_SLOW = 0.25f;
    private static final float RIBBON_FAST = 0.9f;
    /** Bubbles along an uncoiling lash, per tick. */
    private static final float EQUIP_BUBBLES = 3.0f;
    /** A lash not drawn for this long (ticks) has been put away (or is out of sight). */
    private static final double PUT_AWAY_TICKS = 2.0;
    private static final double STALE_TICKS = 60.0;

    /** A crack of the lash being shown. */
    private record Flash(double time, Vector3f position, Vector3f along, float size) {
    }

    /** Where the tip was at one frame (relative to the lash's origin) and how fast it went, blocks per tick. */
    private record TipFrame(double time, Vector3f position, float speed) {
    }

    /** One lash (one holder, one view). */
    private static final class Lash {
        final SwingTrail handle;
        final int holderId;
        final int color;
        final int secondary;
        final ArrayDeque<TipFrame> tips = new ArrayDeque<>();
        final List<Flash> flashes = new ArrayList<>();
        double lastTime = Double.NaN;
        float extension;
        float lag = LAG_REST;
        float droop = DROOP_REST;
        float sway = SWAY_REST;
        @Nullable
        WarriorMove lastMove;
        float lastMoveStart;
        float lastElapsed;
        float bubbleCarry;
        @Nullable
        double[][] points;

        Lash(Vec3d origin, int holderId, Style style) {
            this.handle = new SwingTrail(origin);
            this.holderId = holderId;
            this.color = style.color();
            this.secondary = style.secondary();
        }
    }

    private static final Map<Long, Lash> LASHES = new HashMap<>();

    private WhipLashes() {
    }

    /** Forgets every lash on joining a world and bursts put-away lashes. Call once from the client entrypoint. */
    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> LASHES.clear());
        ClientTickEvents.END_CLIENT_TICK.register(WhipLashes::tick);
    }

    /**
     * Draws the lash of a whip just drawn in a hand. Call with the matrices at the handle's model space (blocks,
     * grip at the origin).
     *
     * @param light the light at the holder
     */
    public static void held(LivingEntity holder, Style style, boolean firstPerson, int light, MatrixStack matrices,
                            VertexConsumerProvider consumers) {
        MinecraftClient client = MinecraftClient.getInstance();
        Camera camera = client.gameRenderer.getCamera();
        double now = SlashClock.now();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        long key = holder.getId() * 2L + (firstPerson ? 1L : 0L);
        Lash lash = LASHES.computeIfAbsent(key, ignored -> new Lash(camera.getPos(), holder.getId(), style));
        WarriorAnimations.Playing playing = WarriorAnimations.move(holder, tickDelta);
        WarriorWeaponItem weapon = WarriorAnimations.held(holder);
        WarriorMove move = playing == null ? null : playing.move();
        float elapsed = playing == null ? 0.0f : playing.elapsed(holder, tickDelta);
        WarriorWeaponSpec.MoveTiming timing = move == null || weapon == null ? null : weapon.spec().timing(move);
        float strike = timing == null ? 0.0f : WeaponSlashes.strike(timing, elapsed);

        Matrix4f model = new Matrix4f(matrices.peek().getPositionMatrix());
        lash.handle.record(now, model, camera.getPos(), firstPerson ? camera.getRotation() : null,
                new SwingTrail.Moment(strike, move == null ? 0.0f : 1.0f, 0.0f, 0.0f));
        lash.handle.prune(now, HISTORY_TICKS);
        double previousTime = lash.lastTime;
        follow(lash, move, elapsed, timing, strike, now);
        if (!lash.handle.drawable()) {
            return;
        }
        float stretch = firstPerson ? WeaponSlashes.stretch(client) : 1.0f;
        Vec3d origin = lash.handle.origin();
        double floor = holder.isOnGround() ? holder.getY() + 0.04 - origin.y : Double.NEGATIVE_INFINITY;
        double[][] points = LashShape.points(handleOf(lash.handle, style, stretch),
                new LashShape.Params(style.length(), REST_SHARE + (1.0f - REST_SHARE) * lash.extension, SEGMENTS,
                        lash.lag, lash.droop, lash.sway, holder.age + tickDelta, floor));
        lash.points = points;
        Vector3f tip = vector(points[SEGMENTS]);
        trackTip(lash, tip, now);
        crack(lash, move, playing, elapsed, timing, points, origin, now, client.world);
        lash.lastTime = now;

        Matrix4f worldToLocal = new Matrix4f(model).invert().mul(WeaponSlashes.baseFromWorld(origin, camera,
                firstPerson, stretch));
        float localPerWorld = 1.0f / Math.max(1.0e-4f, model.getScale(new Vector3f()).x);
        Vector3f[] local = toLocal(points, worldToLocal, style);
        Vec3d cameraPos = camera.getPos();
        Vector3f eye = worldToLocal.transformPosition(new Vector3f((float) (cameraPos.x - origin.x),
                (float) (cameraPos.y - origin.y), (float) (cameraPos.z - origin.z)));
        MatrixStack.Entry entry = matrices.peek();
        float charge = WarriorAnimations.charging(holder, tickDelta) ? WarriorAnimations.charge(holder, tickDelta)
                : 0.0f;
        float glow = Math.max(0.5f + 0.5f * charge, strike);
        VisualConfig config = VisualConfig.get();
        tube(consumers.getBuffer(RenderLayer.getEntityTranslucent(style.lashTexture())), entry, local, style, light,
                false, 1.0f);
        if (config.glow()) {
            tube(SlashLayers.glow(consumers, style.glowTexture()), entry, local, style, light, true, glow);
        }
        drawTip(style, local, light, holder.age + tickDelta, strike, matrices, consumers);
        drawOrbiters(style, light, holder.age + tickDelta, matrices, consumers);
        if (config.weaponTrails()) {
            ribbon(lash, worldToLocal, eye, localPerWorld, now, entry, consumers);
        }
        flashes(lash, worldToLocal, eye, localPerWorld, now, entry, consumers);
        if (move == WarriorMove.EQUIP && client.world != null) {
            equipBubbles(lash, points, origin, now - previousTime, client.world);
        }
    }

    /** Moves the lash's payout, lag, sag and sway towards what the move wants. */
    private static void follow(Lash lash, @Nullable WarriorMove move, float elapsed,
                               @Nullable WarriorWeaponSpec.MoveTiming timing, float strike, double now) {
        float extension;
        float lag;
        float droop;
        float sway = 0.0f;
        if (move == null || move == WarriorMove.CANCEL) {
            extension = 0.0f;
            lag = LAG_REST;
            droop = DROOP_REST;
            sway = SWAY_REST;
        } else if (move == WarriorMove.CHARGE) {
            extension = CHARGE_SHARE;
            lag = LAG_CHARGE;
            droop = DROOP_CHARGE;
        } else {
            boolean wound = move == WarriorMove.EQUIP && timing != null
                    && elapsed > timing.strikeAt(0) + EQUIP_HOLD;
            extension = wound ? 0.0f : 1.0f;
            lag = MathHelper.lerp(strike, LAG_SWING, LAG_CRACK);
            droop = MathHelper.lerp(strike, DROOP_SWING, DROOP_CRACK);
        }
        if (Double.isNaN(lash.lastTime) || now < lash.lastTime) {
            lash.extension = move == WarriorMove.EQUIP ? 0.0f : extension;
            lash.lag = lag;
            lash.droop = droop;
            lash.sway = sway;
            return;
        }
        float ticks = (float) Math.min(5.0, now - lash.lastTime);
        float payRate = extension > lash.extension ? PAY_OUT_RATE : WIND_IN_RATE;
        lash.extension = approach(lash.extension, extension, payRate, ticks);
        lash.lag = approach(lash.lag, lag, FOLLOW_RATE, ticks);
        lash.droop = approach(lash.droop, droop, FOLLOW_RATE, ticks);
        lash.sway = approach(lash.sway, sway, FOLLOW_RATE, ticks);
    }

    /** {@code value} eased towards {@code target} at {@code rate} per tick for {@code ticks}. */
    private static float approach(float value, float target, float rate, float ticks) {
        return value + (target - value) * (1.0f - (float) Math.exp(-rate * ticks));
    }

    /** The handle as the lash sees it: where the lash leaves it and the way it points, from its recorded poses. */
    private static LashShape.Handle handleOf(SwingTrail trail, Style style, float stretch) {
        SwingTrail.Placement pose = new SwingTrail.Placement();
        Vector3f rootModel = new Vector3f(0.0f, 0.0f, -style.rootZ() * PIXEL);
        Vector3f aheadModel = new Vector3f(0.0f, 0.0f, -style.rootZ() * PIXEL - 1.0f);
        Vector3f root = new Vector3f();
        Vector3f ahead = new Vector3f();
        double newest = trail.newest();
        return (ticksAgo, rootOut, directionOut) -> {
            trail.placement(newest - ticksAgo, pose);
            SwingTrail.toWorld(pose, rootModel, stretch, root);
            SwingTrail.toWorld(pose, aheadModel, stretch, ahead);
            rootOut[0] = root.x;
            rootOut[1] = root.y;
            rootOut[2] = root.z;
            directionOut[0] = ahead.x - root.x;
            directionOut[1] = ahead.y - root.y;
            directionOut[2] = ahead.z - root.z;
        };
    }

    /** Remembers where the tip is and how fast it goes, forgetting what the ribbon no longer shows. */
    private static void trackTip(Lash lash, Vector3f tip, double now) {
        TipFrame last = lash.tips.peekLast();
        float speed = 0.0f;
        if (last != null && now > last.time()) {
            speed = tip.distance(last.position()) / (float) (now - last.time());
        }
        if (last == null || now - last.time() >= 0.04) {
            lash.tips.addLast(new TipFrame(now, tip, speed));
        }
        while (lash.tips.size() > 2 && now - lash.tips.peekFirst().time() > RIBBON_TICKS + 1.0) {
            lash.tips.removeFirst();
        }
    }

    /** Cracks the lash when a blow of the move has just landed: a flash at its tip and sparks thrown off. */
    private static void crack(Lash lash, @Nullable WarriorMove move,
                              @Nullable WarriorAnimations.Playing playing, float elapsed,
                              @Nullable WarriorWeaponSpec.MoveTiming timing, double[][] points, Vec3d origin,
                              double now, @Nullable ClientWorld world) {
        if (move == null || playing == null || timing == null || move.held()) {
            lash.lastMove = move;
            return;
        }
        boolean same = move == lash.lastMove && playing.startAge() == lash.lastMoveStart;
        float from = same ? lash.lastElapsed : -1.0f;
        for (int index = 0; index < timing.strikes(); index++) {
            float at = timing.strikeAt(index) + CRACK_DELAY;
            if (from < at && elapsed >= at) {
                Vector3f tip = vector(points[SEGMENTS]);
                Vector3f along = vector(points[SEGMENTS]).sub(vector(points[SEGMENTS - 2]));
                if (along.lengthSquared() < 1.0e-8f) {
                    along.set(0.0f, 0.0f, 1.0f);
                }
                float size = crackSize(move, playing.power(), index, timing.strikes());
                lash.flashes.add(new Flash(now, tip, along.normalize(), size));
                if (world != null) {
                    sparks(world, lash, tip, origin, size);
                }
            }
        }
        lash.lastMove = move;
        lash.lastMoveStart = playing.startAge();
        lash.lastElapsed = elapsed;
    }

    /** How big a move's crack is: the spin's quick ones small, a charged crack by its charge, the ability's big. */
    private static float crackSize(WarriorMove move, float power, int strike, int strikes) {
        return switch (move) {
            case COMBO_3 -> strike == strikes - 1 ? 0.9f : 0.7f;
            case CHARGED -> 1.0f + 0.8f * MathHelper.clamp(power, 0.0f, 1.0f);
            case SPECIAL -> 1.5f;
            case AIR -> 1.1f;
            case EQUIP -> 0.6f;
            default -> 1.0f;
        };
    }

    /** Sparks and little bubbles thrown off a crack. */
    private static void sparks(ClientWorld world, Lash lash, Vector3f tip, Vec3d origin, float size) {
        VisualConfig config = VisualConfig.get();
        if (!config.particles()) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double x = origin.x + tip.x;
        double y = origin.y + tip.y;
        double z = origin.z + tip.z;
        int sparks = config.count(Math.round(6 * size));
        for (int index = 0; index < sparks; index++) {
            world.addParticle(BubbleParticles.MAGIC_SPARK.of(lash.color), x, y, z,
                    random.nextGaussian() * 0.12 * size, random.nextGaussian() * 0.12 * size + 0.03,
                    random.nextGaussian() * 0.12 * size);
        }
        int bubbles = config.count(Math.round(3 * size));
        for (int index = 0; index < bubbles; index++) {
            world.addParticle(BubbleParticles.GLOWING_BUBBLE.of(lash.secondary, 0.5f + 0.3f * size), x, y, z,
                    random.nextGaussian() * 0.05, random.nextGaussian() * 0.05 + 0.02, random.nextGaussian() * 0.05);
        }
    }

    /** Bubbles rising off the lash as it uncoils, for {@code ticks} since the last frame. */
    private static void equipBubbles(Lash lash, double[][] points, Vec3d origin, double ticks, ClientWorld world) {
        VisualConfig config = VisualConfig.get();
        if (!config.particles() || Double.isNaN(ticks)) {
            return;
        }
        float expected = (float) Math.min(5.0, Math.max(0.0, ticks)) * EQUIP_BUBBLES
                * config.intensity().countScale() + lash.bubbleCarry;
        int count = (int) Math.floor(expected);
        lash.bubbleCarry = expected - count;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int index = 0; index < count; index++) {
            double[] point = points[1 + random.nextInt(SEGMENTS)];
            world.addParticle(BubbleParticles.GLOWING_BUBBLE.of(lash.color, 0.4f), origin.x + point[0],
                    origin.y + point[1], origin.z + point[2], 0.0, 0.03, 0.0);
        }
    }

    /**
     * The lash's points in the space it is drawn in, the first pinned to the handle exactly (between recorded
     * frames the handle may be a little ahead of its last record; the difference fades out along the lash).
     */
    private static Vector3f[] toLocal(double[][] points, Matrix4f worldToLocal, Style style) {
        Vector3f[] local = new Vector3f[points.length];
        for (int index = 0; index < points.length; index++) {
            local[index] = worldToLocal.transformPosition(vector(points[index]));
        }
        Vector3f offset = new Vector3f(0.0f, 0.0f, -style.rootZ() * PIXEL).sub(local[0]);
        for (int index = 0; index < local.length; index++) {
            float fade = 1.0f - index / (float) (local.length - 1);
            local[index].add(offset.x * fade, offset.y * fade, offset.z * fade);
        }
        return local;
    }

    /**
     * The lash as a square tube through its points, thinning to the tip, its texture's four faces round it and
     * repeating along it. Lit by {@code light} or, for the glow, added at {@code strength}.
     */
    private static void tube(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f[] points, Style style,
                             int light, boolean glow, float strength) {
        int count = points.length;
        Vector3f[] normals = new Vector3f[count];
        Vector3f[] binormals = new Vector3f[count];
        float[] distance = new float[count];
        Vector3f lastTangent = new Vector3f(0.0f, 0.0f, -1.0f);
        Vector3f normal = null;
        for (int index = 0; index < count; index++) {
            Vector3f tangent = new Vector3f(points[Math.min(count - 1, index + 1)])
                    .sub(points[Math.max(0, index - 1)]);
            if (tangent.lengthSquared() < 1.0e-10f) {
                tangent.set(lastTangent);
            }
            tangent.normalize();
            if (normal == null) {
                normal = new Vector3f(tangent).cross(0.0f, 1.0f, 0.0f);
                if (normal.lengthSquared() < 1.0e-6f) {
                    normal = new Vector3f(tangent).cross(1.0f, 0.0f, 0.0f);
                }
            } else {
                // Carried along without twisting: what of the last normal is still across the lash.
                normal = new Vector3f(normal).sub(new Vector3f(tangent).mul(normal.dot(tangent)));
                if (normal.lengthSquared() < 1.0e-10f) {
                    normal = new Vector3f(tangent).cross(1.0f, 0.0f, 0.0f);
                }
            }
            normal.normalize();
            normals[index] = new Vector3f(normal);
            binormals[index] = new Vector3f(tangent).cross(normal).normalize();
            distance[index] = index == 0 ? 0.0f : distance[index - 1] + points[index].distance(points[index - 1]);
            lastTangent.set(tangent);
        }
        float rootWidth = style.rootWidth() * PIXEL;
        float tipWidth = style.tipWidth() * PIXEL;
        // The texture's faces are 4 texels across and it is 64 long: it repeats every 16 widths of the lash.
        float repeat = rootWidth * 16.0f;
        for (int index = 0; index + 1 < count; index++) {
            for (int face = 0; face < 4; face++) {
                float u0 = face * 0.25f;
                float u1 = u0 + 0.25f;
                Vector3f a0 = corner(points[index], normals[index], binormals[index], face,
                        width(index, count, rootWidth, tipWidth));
                Vector3f a1 = corner(points[index], normals[index], binormals[index], face + 1,
                        width(index, count, rootWidth, tipWidth));
                Vector3f b1 = corner(points[index + 1], normals[index + 1], binormals[index + 1], face + 1,
                        width(index + 1, count, rootWidth, tipWidth));
                Vector3f b0 = corner(points[index + 1], normals[index + 1], binormals[index + 1], face,
                        width(index + 1, count, rootWidth, tipWidth));
                float v0 = distance[index] / repeat;
                float v1 = distance[index + 1] / repeat;
                Vector3f faceNormal = faceNormal(normals[index], binormals[index], face);
                if (glow) {
                    EffectMesh.vertex(buffer, entry, a0, u0, v0, 0xFFFFFF, strength, true);
                    EffectMesh.vertex(buffer, entry, a1, u1, v0, 0xFFFFFF, strength, true);
                    EffectMesh.vertex(buffer, entry, b1, u1, v1, 0xFFFFFF, strength, true);
                    EffectMesh.vertex(buffer, entry, b0, u0, v1, 0xFFFFFF, strength, true);
                } else {
                    lit(buffer, entry, a0, u0, v0, light, faceNormal);
                    lit(buffer, entry, a1, u1, v0, light, faceNormal);
                    lit(buffer, entry, b1, u1, v1, light, faceNormal);
                    lit(buffer, entry, b0, u0, v1, light, faceNormal);
                }
            }
        }
    }

    private static float width(int index, int count, float root, float tip) {
        return MathHelper.lerp(index / (float) (count - 1), root, tip);
    }

    /** A corner of the tube's square section: {@code corner} 0..4 going round (4 is 0 again). */
    private static Vector3f corner(Vector3f center, Vector3f normal, Vector3f binormal, int corner, float width) {
        double angle = Math.PI * 0.25 + corner * Math.PI * 0.5;
        float radius = width * 0.5f * (float) Math.sqrt(2.0);
        return new Vector3f(normal).mul((float) Math.cos(angle) * radius)
                .add(new Vector3f(binormal).mul((float) Math.sin(angle) * radius)).add(center);
    }

    /** The outward normal of a face of the tube (the face between corners {@code face} and {@code face + 1}). */
    private static Vector3f faceNormal(Vector3f normal, Vector3f binormal, int face) {
        double angle = Math.PI * 0.5 + face * Math.PI * 0.5;
        return new Vector3f(normal).mul((float) Math.cos(angle)).add(new Vector3f(binormal)
                .mul((float) Math.sin(angle)));
    }

    private static void lit(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, float u, float v,
                            int light, Vector3f normal) {
        buffer.vertex(entry, at.x, at.y, at.z)
                .color(255, 255, 255, 255)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, normal.x, normal.y, normal.z);
    }

    /** The lash's tip model at its end, pointing on along the lash and turning slowly. */
    private static void drawTip(Style style, Vector3f[] local, int light, float time, float strike,
                                MatrixStack matrices, VertexConsumerProvider consumers) {
        Vector3f end = local[local.length - 1];
        Vector3f along = new Vector3f(end).sub(local[local.length - 2]);
        if (along.lengthSquared() < 1.0e-10f) {
            along.set(0.0f, -1.0f, 0.0f);
        }
        along.normalize();
        Quaternionf pointing = new Quaternionf().rotationTo(0.0f, 0.0f, -1.0f, along.x, along.y, along.z);
        if (style.heads() == 1) {
            matrices.push();
            matrices.translate(end.x, end.y, end.z);
            matrices.multiply(new Quaternionf(pointing).rotateZ(time * 0.1f));
            WarriorModels.draw(style.tipModel(), matrices, consumers, light, OverlayTexture.DEFAULT_UV);
            matrices.pop();
            return;
        }
        // Several heads fan out round the end, each swaying on its own, and spread wide as they bite.
        float spread = HEAD_SPREAD + HEAD_LUNGE * strike;
        for (int head = 0; head < style.heads(); head++) {
            float offset = head - (style.heads() - 1) * 0.5f;
            float sway = 0.15f * MathHelper.sin(time * 0.2f + head * 2.1f);
            float nod = 0.12f * MathHelper.sin(time * 0.17f + head * 1.3f);
            matrices.push();
            matrices.translate(end.x, end.y, end.z);
            matrices.multiply(new Quaternionf(pointing).rotateY(offset * spread + sway).rotateX(nod));
            WarriorModels.draw(style.tipModel(), matrices, consumers, light, OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
    }

    /** The crystals floating round the handle, circling it and bobbing. */
    private static void drawOrbiters(Style style, int light, float time, MatrixStack matrices,
                                     VertexConsumerProvider consumers) {
        for (int index = 0; index < style.orbiters(); index++) {
            float angle = time * ORBIT_RATE + index * MathHelper.TAU / style.orbiters();
            float bob = MathHelper.sin(time * 0.1f + index * 1.7f) * ORBIT_BOB;
            matrices.push();
            matrices.translate(MathHelper.cos(angle) * ORBIT_RADIUS, MathHelper.sin(angle) * ORBIT_RADIUS + bob,
                    ORBIT_Z);
            matrices.multiply(new Quaternionf().rotationZ(angle).rotateX(time * 0.07f));
            WarriorModels.draw(style.crystalModel(), matrices, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
    }

    /** The ribbon of light the fast tip leaves behind it. */
    private static void ribbon(Lash lash, Matrix4f worldToLocal, Vector3f eye, float localPerWorld, double now,
                               MatrixStack.Entry entry, VertexConsumerProvider consumers) {
        List<Vector3f> points = new ArrayList<>();
        List<Float> strengths = new ArrayList<>();
        Iterator<TipFrame> frames = lash.tips.descendingIterator();
        boolean visible = false;
        while (frames.hasNext()) {
            TipFrame frame = frames.next();
            double age = now - frame.time();
            if (age > RIBBON_TICKS) {
                break;
            }
            float fast = SlashRenderer.smoothstep(RIBBON_SLOW, RIBBON_FAST, frame.speed());
            float strength = fast * (float) (1.0 - age / RIBBON_TICKS);
            visible |= strength > 0.02f;
            points.add(worldToLocal.transformPosition(new Vector3f(frame.position())));
            strengths.add(strength);
        }
        if (!visible || points.size() < 2) {
            return;
        }
        Vector3f[] line = points.toArray(new Vector3f[0]);
        float[] strength = new float[strengths.size()];
        for (int index = 0; index < strength.length; index++) {
            strength[index] = strengths.get(index);
        }
        EffectMesh.strip(SlashLayers.glow(consumers, SlashTextures.GLOW), entry, line, strength, eye,
                RIBBON_WIDTH * localPerWorld, lash.color, true);
        EffectMesh.strip(SlashLayers.glow(consumers, SlashTextures.CORE), entry, line, strength, eye,
                RIBBON_CORE_WIDTH * localPerWorld, lash.secondary, true);
    }

    /** The cracks being shown: a star of light at the tip and a shock ring thrown forward round the lash. */
    private static void flashes(Lash lash, Matrix4f worldToLocal, Vector3f eye, float localPerWorld, double now,
                                MatrixStack.Entry entry, VertexConsumerProvider consumers) {
        lash.flashes.removeIf(flash -> now - flash.time() > FLASH_TICKS || now < flash.time());
        if (lash.flashes.isEmpty() || !VisualConfig.get().combatEffects()) {
            return;
        }
        // Each layer's shapes together: a buffer fetched again for another layer may already be drawn.
        VertexConsumer star = SlashLayers.glow(consumers, SlashTextures.STAR);
        for (Flash flash : lash.flashes) {
            float progress = (float) ((now - flash.time()) / FLASH_TICKS);
            float fade = (1.0f - progress) * (1.0f - progress);
            Vector3f center = worldToLocal.transformPosition(new Vector3f(flash.position()));
            Vector3f toEye = new Vector3f(eye).sub(center);
            if (toEye.lengthSquared() < 1.0e-8f) {
                continue;
            }
            toEye.normalize();
            Vector3f across = new Vector3f(toEye).cross(0.0f, 1.0f, 0.0f);
            if (across.lengthSquared() < 1.0e-6f) {
                across.set(1.0f, 0.0f, 0.0f);
            }
            across.normalize();
            Vector3f up = new Vector3f(across).cross(toEye).normalize();
            float size = flash.size() * localPerWorld;
            EffectMesh.square(star, entry, center, across, up, (0.25f + 0.45f * progress) * size, lash.color,
                    fade * 1.2f, true);
            EffectMesh.square(star, entry, center, up, across, (0.12f + 0.2f * progress) * size, 0xFFFFFF, fade,
                    true);
        }
        VertexConsumer ring = SlashLayers.glow(consumers, SlashTextures.RING);
        for (Flash flash : lash.flashes) {
            float progress = (float) ((now - flash.time()) / FLASH_TICKS);
            float fade = (1.0f - progress) * (1.0f - progress);
            Vector3f center = worldToLocal.transformPosition(new Vector3f(flash.position()));
            Vector3f along = worldToLocal.transformDirection(new Vector3f(flash.along()));
            if (along.lengthSquared() < 1.0e-10f) {
                continue;
            }
            along.normalize();
            Vector3f axisA = new Vector3f(along).cross(0.0f, 1.0f, 0.0f);
            if (axisA.lengthSquared() < 1.0e-6f) {
                axisA = new Vector3f(along).cross(1.0f, 0.0f, 0.0f);
            }
            axisA.normalize();
            Vector3f axisB = new Vector3f(along).cross(axisA).normalize();
            float size = flash.size() * localPerWorld;
            float radius = (0.15f + 0.85f * (float) Math.sqrt(progress)) * size;
            Vector3f ahead = new Vector3f(along).mul(0.3f * progress * size).add(center);
            EffectMesh.ring(ring, entry, ahead, axisA, axisB, radius * 0.7f, radius, 16, progress * 0.25f,
                    lash.color, fade, true);
        }
    }

    /** Bursts the lashes put away into bubbles and forgets the stale ones. */
    private static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || LASHES.isEmpty()) {
            return;
        }
        double now = SlashClock.now();
        Iterator<Lash> lashes = LASHES.values().iterator();
        while (lashes.hasNext()) {
            Lash lash = lashes.next();
            double unseen = now - lash.lastTime;
            if (Double.isNaN(lash.lastTime) || unseen < PUT_AWAY_TICKS) {
                continue;
            }
            Entity holder = world.getEntityById(lash.holderId);
            boolean stillHeld = holder instanceof LivingEntity living
                    && living.getMainHandStack().getItem() instanceof WhipItem;
            if (!stillHeld && holder != null && lash.points != null) {
                burst(world, lash, lash.handle.origin());
                lashes.remove();
            } else if (!stillHeld || unseen > STALE_TICKS || unseen < 0.0) {
                lashes.remove();
            }
        }
    }

    /** The lash of a whip put away bursting into bubbles along its length. */
    private static void burst(ClientWorld world, Lash lash, Vec3d origin) {
        VisualConfig config = VisualConfig.get();
        double[][] points = lash.points;
        if (!config.particles() || points == null) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int index = 1; index < points.length; index += 2) {
            double x = origin.x + points[index][0];
            double y = origin.y + points[index][1];
            double z = origin.z + points[index][2];
            world.addParticle(BubbleParticles.GLOWING_BUBBLE.of(lash.color, 0.45f), x, y, z,
                    random.nextGaussian() * 0.02, 0.04, random.nextGaussian() * 0.02);
            if (config.detailed()) {
                world.addParticle(BubbleParticles.BUBBLE_POP, x, y, z, 0.0, 0.0, 0.0);
            }
        }
    }

    private static Vector3f vector(double[] point) {
        return new Vector3f((float) point[0], (float) point[1], (float) point[2]);
    }

}
