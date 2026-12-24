package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.AnimationController;
import com.example.bubblegun.client.geo.AnimationParameters;
import com.example.bubblegun.client.geo.GeoAnimation;
import com.example.bubblegun.client.geo.GeoModel;
import com.example.bubblegun.client.geo.GeoPose;
import com.example.bubblegun.client.geo.GeoRenderer;
import com.example.bubblegun.client.geo.GeoResources;
import com.example.bubblegun.client.ranger.logic.LeviathanLook;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import com.example.bubblegun.ranger.entity.LeviathanEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws the Leviathan Tide's sea dragon ({@link LeviathanLook}): its head at the entity, turned along its way, and
 * its body along the way the head has come ({@link LeviathanEntity#bodySegments}), each segment turned towards the
 * one before it, swaying out of step with it, tapering to the tail. Its phase ({@link LeviathanEntity#phase}, timed
 * from its start) picks what it does: forming out of the bow's core (the body appearing head to tail), swimming,
 * opening its jaws, and breaking into bubbles head to tail. Every part is posed by its own controller, so the
 * segments, which share one model, each stand at their own moment.
 */
@Environment(EnvType.CLIENT)
public final class LeviathanRenderer extends EntityRenderer<LeviathanEntity> {

    private static final String SWIM = "swim";
    private static final String ACTION = "action";
    private static final float TICKS_PER_SECOND = 20.0f;

    /** The controllers and poses of one dragon's parts: the head, then the body segments, then the tail. */
    private static final class Parts {
        private final AnimationController[] controllers;
        private final GeoPose[] poses;
        private final int generation;

        private Parts(GeoModel head, GeoModel segment, GeoModel tail, int segments) {
            controllers = new AnimationController[segments + 2];
            poses = new GeoPose[segments + 2];
            for (int index = 0; index < controllers.length; index++) {
                GeoModel model = index == 0 ? head : index == controllers.length - 1 ? tail : segment;
                controllers[index] = new AnimationController(model);
                poses[index] = new GeoPose(model.boneCount());
            }
            generation = GeoResources.generation();
        }
    }

    /** Frames in which some dragon was drawn, since the client started (read by the CI run). */
    private static int framesDrawn;

    private final Map<LeviathanEntity, Parts> parts = new WeakHashMap<>();
    /** The phase each dragon was last reported in (a line in the log per dragon and phase). */
    private final Map<LeviathanEntity, LeviathanPhase> reported = new WeakHashMap<>();
    private final AnimationParameters parameters = new AnimationParameters();

    /** A renderer for the Leviathan's entity type. */
    public LeviathanRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(LeviathanEntity dragon, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        GeoModel head = model(LeviathanLook.HEAD);
        GeoModel segment = model(LeviathanLook.SEGMENT);
        GeoModel tail = model(LeviathanLook.TAIL);
        List<Vec3d> body = dragon.bodySegments();
        Parts rig = parts.get(dragon);
        if (rig == null || rig.generation != GeoResources.generation()
                || rig.controllers.length != body.size() + 2) {
            rig = new Parts(head, segment, tail, body.size());
            parts.put(dragon, rig);
        }
        LeviathanPhase phase = dragon.phase();
        float phaseTicks = dragon.phaseTicks(tickDelta);
        float age = dragon.age + tickDelta;
        float size = dragon.size();
        // Its position is the middle of its head, on the line it swims (and strikes) along; the body follows the
        // same line, so the model stays centred on it and on the attack's own water effects.
        Vec3d headAt = dragon.getLerpedPos(tickDelta);
        Vec3d facing = body.isEmpty() || headAt.squaredDistanceTo(body.get(0)) < 1.0e-4
                ? Vec3d.fromPolar(dragon.getPitch(), dragon.getYaw())
                : headAt.subtract(body.get(0));
        // Nothing recorded yet (its first frame here): the head alone.
        int count = body.isEmpty() ? 0 : body.size() + 1;
        // The head.
        posePart(rig, 0, LeviathanLook.HEAD, phase, phaseTicks, age, 0, count);
        float headScale = LeviathanLook.HEAD_SCALE * size;
        drawPart(matrices, consumers, head, rig.poses[0], LeviathanLook.HEAD, Vec3d.ZERO, facing, headScale, headScale,
                0.0f);
        int drawn = 1;
        // The body and the tail, each turned towards the part before it.
        Vec3d previous = headAt;
        Vec3d heading = facing;
        for (int index = 0; index < count; index++) {
            boolean last = index == count - 1;
            Vec3d at = last ? tailPoint(body, size) : body.get(index);
            String name = last ? LeviathanLook.TAIL : LeviathanLook.SEGMENT;
            GeoModel model = last ? tail : segment;
            int slot = index + 1;
            float grown = LeviathanLook.formed(phase, phaseTicks, index, count);
            if (grown > 0.0f) {
                posePart(rig, slot, name, phase, phaseTicks, age, index + 1, count);
                if (!last && !LeviathanLook.ringed(index)) {
                    rig.poses[slot].setVisible(model.boneIndex("ring_0"), false);
                }
                // Where the body is still gathered at the point it formed, segments lie on one another: they
                // keep the way of the part before them.
                Vec3d towards = previous.subtract(at);
                if (towards.lengthSquared() < 1.0e-6) {
                    towards = heading;
                }
                heading = towards;
                // Thinner towards the tail but as long as ever, so the segments still meet along the path.
                float across = LeviathanLook.taper(index, count) * size * grown;
                drawPart(matrices, consumers, model, rig.poses[slot], name, at.subtract(headAt), towards, across,
                        size * grown, LeviathanLook.sway(age, index));
                drawn++;
            }
            previous = at;
        }
        framesDrawn++;
        report(dragon, phase, phaseTicks, size, body.size(), drawn, headAt);
        super.render(dragon, yaw, tickDelta, matrices, consumers, light);
    }

    /** Frames in which a dragon was drawn since the client started: proof for the CI run that it was. */
    public static int framesDrawn() {
        return framesDrawn;
    }

    /**
     * Logs a line the first time a dragon is drawn in each phase: what was drawn, how large, from how far, and
     * whether its models were found. Four lines a cast at most.
     */
    private void report(LeviathanEntity dragon, LeviathanPhase phase, float phaseTicks, float size, int segments,
                        int drawn, Vec3d headAt) {
        if (reported.get(dragon) == phase) {
            return;
        }
        reported.put(dragon, phase);
        Vec3d camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        boolean loaded = GeoResources.loaded(RangerEntityModels.model(LeviathanLook.HEAD))
                && GeoResources.loaded(RangerEntityModels.model(LeviathanLook.SEGMENT))
                && GeoResources.loaded(RangerEntityModels.model(LeviathanLook.TAIL));
        BubbleGunMod.LOGGER.info(String.format(Locale.ROOT,
                "Leviathan %d (attack %d) drawn in %s at %.1f ticks: size %.2f, %d segments, %d parts, models %s,"
                        + " head (%.1f, %.1f, %.1f), %.1f blocks from the camera",
                dragon.getId(), dragon.attackId(), phase, phaseTicks, size, segments, drawn,
                loaded ? "loaded" : "MISSING", headAt.x, headAt.y, headAt.z, headAt.distanceTo(camera)));
    }

    /** Where the tail's end lies: past the last segment, along the body's way. */
    private static Vec3d tailPoint(List<Vec3d> body, float size) {
        Vec3d last = body.get(body.size() - 1);
        if (body.size() < 2) {
            return last;
        }
        Vec3d before = body.get(body.size() - 2);
        Vec3d away = last.subtract(before);
        double length = away.length();
        return length < 1.0e-4 ? last : last.add(away.multiply(LeviathanLook.TAIL_GAP * size / length));
    }

    /** Stands one part at its moment: its swim, out of step down the body, and its phase's own animation. */
    private void posePart(Parts rig, int slot, String model, LeviathanPhase phase, float phaseTicks, float age,
                          int order, int count) {
        AnimationController controller = rig.controllers[slot];
        GeoAnimation swim = animation(model, SWIM);
        if (swim != null) {
            controller.layer(SWIM).play(swim).time(LeviathanLook.swimSeconds(age, order)).weight(1.0f);
        }
        String action = LeviathanLook.action(model.equals(LeviathanLook.HEAD), phase);
        GeoAnimation played = action == null ? null : animation(model, action);
        if (played == null) {
            controller.layer(ACTION).stop();
        } else {
            float ticks = LeviathanLook.actionTicks(phase, phaseTicks, order, count);
            controller.layer(ACTION).play(played).time(ticks / TICKS_PER_SECOND).weight(1.0f);
        }
        controller.pose(0.0f, parameters, rig.poses[slot]);
    }

    /**
     * Draws one part at {@code at} (relative to the entity), its -z along {@code towards}, scaled {@code across} its
     * width and height and {@code along} its length.
     */
    private static void drawPart(MatrixStack matrices, VertexConsumerProvider consumers, GeoModel model, GeoPose pose,
                                 String name, Vec3d at, Vec3d towards, float across, float along, float sway) {
        matrices.push();
        matrices.translate(at.x, at.y, at.z);
        RangerEntityModels.face(matrices, towards);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(sway));
        matrices.scale(across, across, along);
        RangerModels.toWeaponSpace(matrices);
        Identifier id = RangerEntityModels.model(name);
        Identifier skin = GeoResources.loaded(id) ? RangerEntityModels.texture(name)
                : MissingSprite.getMissingSpriteId();
        GeoRenderer.render(model, pose, skin, null, matrices, consumers, LightmapTextureManager.MAX_LIGHT_COORDINATE,
                OverlayTexture.DEFAULT_UV, 0xFFFFFFFF, new GeoRenderer.Detail(0.0f, false, true, null));
        matrices.pop();
    }

    private static GeoModel model(String name) {
        return GeoResources.model(RangerEntityModels.model(name));
    }

    @Nullable
    private static GeoAnimation animation(String model, String name) {
        return RangerEntityModels.animation(model, name);
    }

    @Override
    public boolean shouldRender(LeviathanEntity dragon, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(dragon, frustum, x, y, z)) {
            return true;
        }
        // The body trails far behind the head: test a box round all of it.
        Box box = dragon.getBoundingBox();
        for (Vec3d segment : dragon.bodySegments()) {
            box = box.union(new Box(segment, segment).expand(LeviathanEntity.BASE_HEIGHT * dragon.size()));
        }
        return frustum.isVisible(box);
    }

    @Override
    public Identifier getTexture(LeviathanEntity dragon) {
        return RangerEntityModels.texture(LeviathanLook.HEAD);
    }
}
