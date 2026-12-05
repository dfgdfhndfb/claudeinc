package com.example.bubblegun.client.warrior;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import com.example.bubblegun.client.blower.BubbleShell;
import com.example.bubblegun.client.slash.BladeAnchors;
import com.example.bubblegun.client.slash.EffectMesh;
import com.example.bubblegun.client.slash.SlashLayers;
import com.example.bubblegun.client.slash.SlashTextures;
import com.example.bubblegun.client.slash.WeaponSlashes;
import com.example.bubblegun.client.visual.TrailFx;
import com.example.bubblegun.visual.VisualConfig;
import com.example.bubblegun.visual.WeaponVisuals;
import com.example.bubblegun.warrior.weapon.ChainBladeEntity;
import com.example.bubblegun.warrior.weapon.HandAnchor;
import com.example.bubblegun.warrior.weapon.WarriorWeapons;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the Serpent Chainblade's blade out on its chain: the sickle blade ({@code serpent_chainblade_head}) at the
 * end, pointing away along the chain, and the chain itself as real links (each a flat loop of metal, every other
 * one turned a quarter round, with small glowing inserts between them) hanging from the player's hand along a
 * simulated chain ({@link ChainRope}) that sags, swings and trails behind the blade. Wrapped around a creature
 * (Serpent Bind), the chain coils round its body before the blade. The blade leaves its swept trail
 * ({@link WeaponSlashes}), harder with an afterimage when the chain snaps it back, and a whipped chain glows taut
 * with energy along its links.
 */
@Environment(EnvType.CLIENT)
public class ChainBladeRenderer extends EntityRenderer<ChainBladeEntity> {

    private static final int LINKS = 18;
    private static final float PIXEL = 1.0f / 16.0f;
    private static final float LINK_WIDTH = 0.11f;
    private static final float LINK_WIRE = 0.028f;
    private static final float LINK_OVERLAP = 1.35f;
    private static final float INSERT_SIZE = 0.035f;
    private static final int METAL = 0x8C80A8;
    private static final int INSERT = 0x40E8D8;
    private static final int VIOLET = 0xAA64EB;
    private static final String WEAPON_ID = "serpent_chainblade";
    private static final String HEAD_MODEL = "serpent_chainblade_head";
    /** Faster than this (blocks per tick) the chain starts to glow taut; twice as fast, fully. */
    private static final double TENSION_SPEED = 0.6;
    /** Coming back faster than this, the blade is snapped back: a harder trail and an afterimage. */
    private static final double SNAP_SPEED = 0.9;
    private static final float TENSION_WIDTH = 0.1f;
    private static final int COIL_SEGMENTS = 26;
    private static final double COIL_TURNS = 2.5;
    private static final long STALE_NANOS = 2_000_000_000L;
    private static final double SHED_SPEED_SQUARED = 0.04;
    /** First person: the hand's place in front of the eyes (right, down, forward), in blocks. */
    private static final double[] FIRST_PERSON_HAND = {0.32, 0.32, 0.55};
    /** The tip of the chainblade's handle, where the chain leaves it, in the handle model (blocks from the grip). */
    private static final Vector3f HANDLE_TIP = new Vector3f(0.0f, 0.0f, -10.0f / 16.0f);

    private record Rope(ChainRope chain, long[] lastNanos) {
    }

    private final Map<Integer, Rope> ropes = new HashMap<>();

    public ChainBladeRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(ChainBladeEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ChainBladeEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider consumers, int light) {
        if (!(entity.getOwner() instanceof PlayerEntity owner)) {
            return;
        }
        Vec3d origin = entity.getLerpedPos(tickDelta);
        Vec3d hand = handOf(owner, tickDelta);
        Entity hooked = entity.hooked();
        Vec3d[] coil = hooked != null ? coil(hooked, tickDelta, entity.age + tickDelta) : null;
        Vec3d chainEnd = coil != null ? coil[0] : origin;
        Vec3d bladeAt = coil != null ? coil[coil.length - 1] : origin;

        long now = System.nanoTime();
        Rope rope = ropes.computeIfAbsent(entity.getId(),
                id -> new Rope(new ChainRope(LINKS, hand, chainEnd), new long[] {now}));
        rope.chain().step((now - rope.lastNanos()[0]) / 1.0e9, hand, chainEnd);
        rope.lastNanos()[0] = now;
        ropes.values().removeIf(other -> now - other.lastNanos()[0] > STALE_NANOS);

        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(BubbleShell.TEXTURE));
        MatrixStack.Entry entry = matrices.peek();
        links(buffer, entry, rope.chain().points(), origin, light);
        if (coil != null) {
            links(buffer, entry, coil, origin, light);
        }
        Vec3d[] points = rope.chain().points();
        Vec3d lastLink = coil != null ? coil[coil.length - 2] : points[points.length - 2];
        // Whipped out or snapped back, the chain is taut with energy and the blade cuts harder.
        Vec3d velocity = entity.getVelocity();
        double speed = velocity.length();
        boolean snapping = velocity.dotProduct(hand.subtract(bladeAt)) > 0.0 && speed > SNAP_SPEED;
        float tension = (float) MathHelper.clamp((speed - TENSION_SPEED) / TENSION_SPEED, 0.0, 1.0);
        blade(entity, matrices, consumers, bladeAt.subtract(origin), bladeAt.subtract(lastLink), light,
                snapping ? 1.35f : 1.0f, snapping ? 1 : 0);
        if (VisualConfig.get().weaponTrails() && tension > 0.02f && coil == null) {
            tension(matrices, consumers, points, origin, tension);
        }
        if (VisualConfig.get().trails() && entity.getVelocity().lengthSquared() > SHED_SPEED_SQUARED) {
            TrailFx.emit(TrailFx.Source.CHAIN_BLADE, entity.getId(), bladeAt.x, bladeAt.y, bladeAt.z,
                    WeaponVisuals.of(WarriorWeapons.SERPENT_CHAINBLADE));
        }
        super.render(entity, yaw, tickDelta, matrices, consumers, light);
    }

    /** Where the chain leaves the owner's hand: in front of the eyes in first person, at the body otherwise. */
    private static Vec3d handOf(PlayerEntity owner, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (owner == client.player && client.options.getPerspective() == Perspective.FIRST_PERSON) {
            // Where the handle's tip is actually drawn; the fixed guess below only until it has been drawn.
            Vec3d tip = WarriorFirstPerson.mainHandPoint(HANDLE_TIP, client.gameRenderer.getCamera());
            if (tip != null) {
                return tip;
            }
            Vec3d forward = owner.getRotationVec(tickDelta);
            Vec3d right = forward.crossProduct(new Vec3d(0.0, 1.0, 0.0));
            right = right.lengthSquared() < 1.0e-6 ? new Vec3d(1.0, 0.0, 0.0) : right.normalize();
            Vec3d up = right.crossProduct(forward).normalize();
            return owner.getCameraPosVec(tickDelta).add(right.multiply(FIRST_PERSON_HAND[0]))
                    .subtract(up.multiply(FIRST_PERSON_HAND[1])).add(forward.multiply(FIRST_PERSON_HAND[2]));
        }
        return HandAnchor.hand(owner, false, tickDelta);
    }

    /** Points of a coil of chain wound round a creature's body, turning slowly; the first is where it starts. */
    private static Vec3d[] coil(Entity target, float tickDelta, float time) {
        Vec3d base = target.getLerpedPos(tickDelta);
        double radius = target.getWidth() * 0.5 + 0.12;
        double bottom = target.getHeight() * 0.3;
        double top = target.getHeight() * 0.8;
        Vec3d[] points = new Vec3d[COIL_SEGMENTS + 1];
        for (int i = 0; i <= COIL_SEGMENTS; i++) {
            double share = i / (double) COIL_SEGMENTS;
            double angle = share * COIL_TURNS * Math.PI * 2.0 + time * 0.05;
            points[i] = base.add(Math.cos(angle) * radius, bottom + (top - bottom) * share,
                    Math.sin(angle) * radius);
        }
        return points;
    }

    /**
     * Draws a link between each pair of neighbouring points (a flat loop of four bars, every other link turned a
     * quarter round its length) and a glowing insert at every other joint. Positions are made relative to
     * {@code origin}, where the matrices are.
     */
    private static void links(VertexConsumer buffer, MatrixStack.Entry entry, Vec3d[] points, Vec3d origin,
                              int light) {
        for (int i = 0; i < points.length - 1; i++) {
            Vec3d a = points[i].subtract(origin);
            Vec3d b = points[i + 1].subtract(origin);
            Vec3d along = b.subtract(a);
            double length = along.length();
            if (length < 1.0e-4) {
                continue;
            }
            Vector3f axis = new Vector3f((float) (along.x / length), (float) (along.y / length),
                    (float) (along.z / length));
            Vector3f side = perpendicular(axis);
            if (i % 2 == 1) {
                side = new Vector3f(axis).cross(side).normalize();
            }
            Vector3f normal = new Vector3f(axis).cross(side).normalize();
            Vector3f center = new Vector3f((float) (a.x + b.x) * 0.5f, (float) (a.y + b.y) * 0.5f,
                    (float) (a.z + b.z) * 0.5f);
            float half = (float) length * LINK_OVERLAP * 0.5f;
            float wire = LINK_WIRE * 0.5f;
            float halfWidth = LINK_WIDTH * 0.5f;
            // Two long bars along the link, one at each side, and two short bars across its ends.
            for (float sideways : new float[] {-1.0f, 1.0f}) {
                Vector3f bar = new Vector3f(center).add(new Vector3f(side).mul(sideways * (halfWidth - wire)));
                BoxQuads.box(buffer, entry, bar, axis, side, normal, new Vector3f(half, wire, wire), METAL, 255,
                        light);
                Vector3f end = new Vector3f(center).add(new Vector3f(axis).mul(sideways * (half - wire)));
                BoxQuads.box(buffer, entry, end, axis, side, normal, new Vector3f(wire, halfWidth, wire), METAL,
                        255, light);
            }
            if (i % 2 == 0 && i > 0) {
                Vector3f insert = new Vector3f((float) a.x, (float) a.y, (float) a.z);
                float size = INSERT_SIZE * 0.5f;
                BoxQuads.box(buffer, entry, insert, axis, side, normal, new Vector3f(size, size, size), INSERT, 255,
                        LightmapTextureManager.MAX_LIGHT_COORDINATE);
            }
        }
    }

    /** A unit vector at right angles to {@code axis}. */
    private static Vector3f perpendicular(Vector3f axis) {
        Vector3f helper = Math.abs(axis.y) < 0.9f ? new Vector3f(0.0f, 1.0f, 0.0f) : new Vector3f(1.0f, 0.0f, 0.0f);
        return new Vector3f(axis).cross(helper).normalize();
    }

    /** Energy running along a taut chain: a glowing thread through its links, brightest at the blade. */
    private void tension(MatrixStack matrices, VertexConsumerProvider consumers, Vec3d[] points, Vec3d origin,
                         float tension) {
        Vec3d camera = dispatcher.camera.getPos();
        Vector3f[] local = new Vector3f[points.length];
        float[] strengths = new float[points.length];
        for (int index = 0; index < points.length; index++) {
            Vec3d point = points[index].subtract(origin);
            local[index] = new Vector3f((float) point.x, (float) point.y, (float) point.z);
            strengths[index] = tension * 0.55f * (0.35f + 0.65f * index / (float) (points.length - 1));
        }
        Vector3f eye = new Vector3f((float) (camera.x - origin.x), (float) (camera.y - origin.y),
                (float) (camera.z - origin.z));
        EffectMesh.strip(consumers.getBuffer(SlashLayers.glow(SlashTextures.CUT)), matrices.peek(), local,
                strengths, eye, TENSION_WIDTH, INSERT, true);
    }

    /**
     * The sickle blade at {@code at} (relative to the matrices), pointing along {@code direction} (from the chain
     * out), its grip end on the chain, leaving its swept trail.
     *
     * @param strength how strongly its trail shows
     * @param ghosts   afterimages it leaves
     */
    private static void blade(ChainBladeEntity entity, MatrixStack matrices, VertexConsumerProvider consumers,
                              Vec3d at, Vec3d direction, int light, float strength, int ghosts) {
        matrices.push();
        matrices.translate(at.x, at.y, at.z);
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (direction.lengthSquared() > 1.0e-8) {
            // The model points along -z: turn -z onto the direction.
            float yaw = (float) Math.atan2(-direction.x, -direction.z);
            float pitch = (float) Math.atan2(direction.y, horizontal);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotation(yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(pitch));
        }
        matrices.translate(0.0f, 0.0f, 2.0f * PIXEL);
        WarriorModels.draw(HEAD_MODEL, matrices, consumers, light, OverlayTexture.DEFAULT_UV);
        WeaponAnchors anchors = BladeAnchors.of(HEAD_MODEL);
        if (anchors != null) {
            WeaponSlashes.flying(entity, 0, WEAPON_ID, anchors, VIOLET, strength, ghosts, matrices, consumers,
                    (ghostMatrices, ghostConsumers, color) -> WarriorModels.drawGhost(HEAD_MODEL, ghostMatrices,
                            ghostConsumers, color));
        }
        matrices.pop();
    }

    @Override
    public Identifier getTexture(ChainBladeEntity entity) {
        return BubbleShell.TEXTURE;
    }
}
