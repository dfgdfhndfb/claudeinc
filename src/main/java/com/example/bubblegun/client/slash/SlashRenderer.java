package com.example.bubblegun.client.slash;

import com.example.bubblegun.client.anim.motion.warrior.WeaponAnchors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a weapon's swing from its {@link SwingTrail}: the surface its blade line swept through the air, sampled
 * densely enough to be smooth, as layers of textured light:
 * <ol>
 *   <li>the outer glow of the arc, broad, fading and dissolving behind the blade;</li>
 *   <li>the inner cut, a crisp line along the blade's path that thins and fades sooner (outside a strike, a
 *       short, faint trail follows any fast blade);</li>
 *   <li>the weapon's own third layer: wavering magic or a dark shadow;</li>
 *   <li>rippling air spreading away from the cut behind heavy and fast blows;</li>
 *   <li>afterimages of the weapon itself along its path on its fastest moves.</li>
 * </ol>
 * Every layer shows only where the blade moved fast (by its real speed), so a trail grows out of the blade as it
 * speeds up and ends where it slows down, and narrows towards its end.
 */
@Environment(EnvType.CLIENT)
final class SlashRenderer {

    /** Draws a ghost of the weapon with the current matrix, tinted with an ARGB colour. */
    @FunctionalInterface
    interface GhostDrawer {
        void draw(MatrixStack matrices, VertexConsumerProvider consumers, int color);
    }

    /**
     * How lavish the swings are at the visual intensity in force.
     *
     * @param life       trail lengths scale
     * @param air        rippling air scale (0: none)
     * @param extras     whether the third layer is drawn
     * @param ghostBonus afterimages added on the moves that leave them (-1 for none at all)
     */
    record Scale(float life, float air, boolean extras, int ghostBonus) {
    }

    private static final int MAX_ROWS = 110;
    private static final float CORE_LIFE = 0.55f;
    private static final float EXTRA_LIFE = 0.9f;
    private static final float AIR_LIFE = 1.25f;
    /** How far the air band spreads by the end of its life, as a share of the blade line's size. */
    private static final float AIR_SPREAD = 0.7f;
    private static final float PLAIN_STRENGTH = 0.5f;
    private static final float GHOST_SPACING = 0.75f;
    private static final float GHOST_STRENGTH = 0.6f;
    private static final float UV_INSET = 0.004f;
    private static final float PIXEL = 1.0f / 16.0f;
    private static final int FULL_BRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;
    private static final int GOLD = 0xFFD66E;

    private SlashRenderer() {
    }

    /**
     * Draws a trail.
     *
     * @param glow         colour of the outer glow (the half's own, or gold at Master mastery)
     * @param now          the {@link SlashClock} time
     * @param worldToLocal from the world (relative to the trail's origin) to the current matrix's space
     * @param stretch      first person: how much wider the world's view is than the held item's
     * @param ghost        draws the weapon's model for afterimages, or {@code null} for none
     */
    static void draw(SwingTrail trail, WeaponAnchors anchors, SlashStyle style, int glow, Scale scale, double now,
                     Matrix4f worldToLocal, float stretch, MatrixStack matrices, VertexConsumerProvider consumers,
                     @Nullable GhostDrawer ghost) {
        if (!trail.drawable()) {
            return;
        }
        float life = style.life() * scale.life();
        List<Double> times = new ArrayList<>();
        trail.sampleTimes(now - life * AIR_LIFE, times, MAX_ROWS);
        int rows = times.size();
        if (rows < 2) {
            return;
        }
        SwingTrail.Placement[] poses = new SwingTrail.Placement[rows];
        float[] age = new float[rows];
        for (int row = 0; row < rows; row++) {
            poses[row] = new SwingTrail.Placement();
            trail.placement(times.get(row), poses[row]);
            age[row] = (float) (now - times.get(row));
        }
        for (WeaponAnchors.Blade blade : anchors.blades()) {
            Sheet sheet = Sheet.of(blade, style, poses, times, stretch);
            drawLayers(sheet, style, glow, scale, life, age, poses, matrices.peek(), worldToLocal, consumers, now);
        }
        if (ghost != null && scale.ghostBonus() >= 0) {
            ghosts(trail, anchors, style, glow, scale, worldToLocal, stretch, matrices, consumers, ghost);
        }
    }

    private static void drawLayers(Sheet sheet, SlashStyle style, int glow, Scale scale, float life, float[] age,
                                   SwingTrail.Placement[] poses, MatrixStack.Entry entry, Matrix4f worldToLocal,
                                   VertexConsumerProvider consumers, double now) {
        int rows = age.length;
        float[] arc = new float[rows];
        float[] plain = new float[rows];
        for (int row = 0; row < rows; row++) {
            SwingTrail.Placement pose = poses[row];
            arc[row] = sheet.gate[row] * pose.strike * pose.emphasis;
            float active = pose.emphasis > 0.0f ? 1.0f : 0.0f;
            plain[row] = sheet.gate[row] * active * PLAIN_STRENGTH
                    * MathHelper.clamp(1.0f - age[row] / (style.bladeLife() * scale.life()), 0.0f, 1.0f);
        }
        boolean evenly = sheet.evenly;
        // Outer glow.
        float[] glowStrength = new float[rows];
        for (int row = 0; row < rows; row++) {
            glowStrength[row] = Math.max(arc[row], plain[row] * 0.6f) * 0.9f;
        }
        int[] glowColors = colors(rows, style.rainbow() ? -1 : glow, age, now);
        emit(consumers.getBuffer(SlashLayers.glow(style.glowTexture())), entry, worldToLocal, sheet, age, life,
                glowStrength, glowColors, true, style.taper(), 0.0f);
        // Inner cut.
        float[] coreStrength = new float[rows];
        for (int row = 0; row < rows; row++) {
            coreStrength[row] = Math.max(arc[row], plain[row]);
        }
        Identifier core = evenly ? SlashTextures.EDGE_CORE : SlashTextures.CORE;
        emit(consumers.getBuffer(SlashLayers.glow(core)), entry, worldToLocal, sheet, age, life * CORE_LIFE,
                coreStrength, colors(rows, style.core(), age, now), true, style.taper(), 0.0f);
        // The weapon's own third layer.
        SlashStyle.Extra extra = style.extra();
        if (extra != null && scale.extras()) {
            float[] extraStrength = new float[rows];
            for (int row = 0; row < rows; row++) {
                extraStrength[row] = arc[row] * extra.strength();
            }
            boolean additive = extra.kind() == SlashStyle.ExtraKind.MAGIC;
            emit(consumers.getBuffer(additive ? SlashLayers.glow(extra.texture())
                            : SlashLayers.soft(extra.texture())), entry, worldToLocal, sheet, age, life * EXTRA_LIFE,
                    extraStrength, colors(rows, extra.color(), age, now), additive, style.taper() * 0.5f, 0.0f);
        }
        // Rippling air.
        if (scale.air() > 0.0f) {
            float[] airStrength = new float[rows];
            boolean any = false;
            for (int row = 0; row < rows; row++) {
                airStrength[row] = arc[row] * poses[row].air * scale.air();
                any |= airStrength[row] > 0.01f;
            }
            if (any) {
                emit(consumers.getBuffer(SlashLayers.soft(SlashTextures.AIR)), entry, worldToLocal, sheet, age,
                        life * AIR_LIFE, airStrength, colors(rows, mix(glow, 0xFFFFFF, 0.6f), age, now), false,
                        0.0f, AIR_SPREAD);
            }
        }
    }

    /**
     * Emits one layer of a sheet: quads between neighbouring rows and columns, each row's points pulled towards
     * the sheet's anchor as it ages ({@code taper}) or spread away from it ({@code spread}).
     */
    private static void emit(VertexConsumer buffer, MatrixStack.Entry entry, Matrix4f worldToLocal, Sheet sheet,
                             float[] age, float life, float[] strength, int[] colors, boolean additive, float taper,
                             float spread) {
        int rows = age.length;
        int columns = sheet.v.length;
        Vector3f[] previous = null;
        float previousU = 0.0f;
        float previousStrength = 0.0f;
        int previousColor = 0;
        for (int row = 0; row < rows; row++) {
            float u = age[row] / life;
            Vector3f[] current = new Vector3f[columns];
            float factor = 1.0f - taper * Math.min(1.0f, u) + spread * Math.min(1.0f, u);
            Vector3f anchor = sheet.anchor(row, spread > 0.0f);
            for (int column = 0; column < columns; column++) {
                Vector3f world = new Vector3f(sheet.world[row][column]).sub(anchor).mul(factor).add(anchor);
                current[column] = worldToLocal.transformPosition(world);
            }
            float rowStrength = strength[row];
            if (previous != null && (rowStrength > 0.004f || previousStrength > 0.004f)) {
                float u0 = MathHelper.clamp(previousU, UV_INSET, 1.0f - UV_INSET);
                float u1 = MathHelper.clamp(u, UV_INSET, 1.0f - UV_INSET);
                for (int column = 0; column + 1 < columns; column++) {
                    float v0 = MathHelper.clamp(sheet.v[column], UV_INSET, 1.0f - UV_INSET);
                    float v1 = MathHelper.clamp(sheet.v[column + 1], UV_INSET, 1.0f - UV_INSET);
                    vertex(buffer, entry, previous[column], u0, v0, previousColor, previousStrength, additive);
                    vertex(buffer, entry, previous[column + 1], u0, v1, previousColor, previousStrength, additive);
                    vertex(buffer, entry, current[column + 1], u1, v1, colors[row], rowStrength, additive);
                    vertex(buffer, entry, current[column], u1, v0, colors[row], rowStrength, additive);
                }
            }
            if (u >= 1.0f) {
                break;
            }
            previous = current;
            previousU = u;
            previousStrength = rowStrength;
            previousColor = colors[row];
        }
    }

    private static void vertex(VertexConsumer buffer, MatrixStack.Entry entry, Vector3f at, float u, float v,
                               int color, float strength, boolean additive) {
        float amount = MathHelper.clamp(strength, 0.0f, 1.0f);
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        if (additive) {
            red = Math.round(red * amount);
            green = Math.round(green * amount);
            blue = Math.round(blue * amount);
        }
        buffer.vertex(entry, at.x, at.y, at.z)
                .color(red, green, blue, additive ? 255 : Math.round(255 * amount))
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(FULL_BRIGHT)
                .normal(entry, 0.0f, 1.0f, 0.0f);
    }

    /** Afterimages of the weapon along its path, fading with their age. */
    private static void ghosts(SwingTrail trail, WeaponAnchors anchors, SlashStyle style, int glow, Scale scale,
                               Matrix4f worldToLocal, float stretch, MatrixStack matrices,
                               VertexConsumerProvider consumers, GhostDrawer ghost) {
        double newest = trail.newest();
        SwingTrail.Placement pose = new SwingTrail.Placement();
        SwingTrail.Placement before = new SwingTrail.Placement();
        trail.placement(newest, pose);
        if (pose.ghosts <= 0.0f) {
            return;
        }
        int count = Math.round(pose.ghosts) + scale.ghostBonus();
        Vector3f tip = new Vector3f(anchors.bladeTip().x(), anchors.bladeTip().y(), anchors.bladeTip().z())
                .mul(PIXEL);
        for (int index = 1; index <= count; index++) {
            double time = newest - index * GHOST_SPACING;
            trail.placement(time, pose);
            trail.placement(time - 0.25, before);
            float speed = SwingTrail.toWorld(pose, tip, stretch, new Vector3f())
                    .distance(SwingTrail.toWorld(before, tip, stretch, new Vector3f())) / 0.25f;
            float gate = smoothstep(style.minSpeed(), style.fullSpeed(), speed);
            float strength = gate * Math.min(1.0f, pose.ghosts) * GHOST_STRENGTH * (1.0f - index / (count + 1.0f));
            if (strength < 0.03f) {
                continue;
            }
            int color = scaled(style.rainbow() ? rainbow((float) time * 0.05f) : glow, strength);
            matrices.push();
            matrices.multiplyPositionMatrix(new Matrix4f(worldToLocal).mul(SwingTrail.modelToWorld(pose, stretch)));
            ghost.draw(matrices, consumers, 0xFF000000 | color);
            matrices.pop();
        }
    }

    /** Per-row colours: one colour, or the rainbow running along the trail for {@code color} -1. */
    private static int[] colors(int rows, int color, float[] age, double now) {
        int[] colors = new int[rows];
        for (int row = 0; row < rows; row++) {
            colors[row] = color == -1 ? rainbow((float) (now * 0.03) + age[row] * 0.06f) : color;
        }
        return colors;
    }

    private static int rainbow(float hue) {
        return MathHelper.hsvToRgb(MathHelper.fractionalPart(hue), 0.35f, 1.0f);
    }

    /** A colour between two. */
    static int mix(int from, int to, float amount) {
        int red = Math.round(MathHelper.lerp(amount, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
        int green = Math.round(MathHelper.lerp(amount, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
        int blue = Math.round(MathHelper.lerp(amount, from & 0xFF, to & 0xFF));
        return (red << 16) | (green << 8) | blue;
    }

    private static int scaled(int color, float amount) {
        return mix(0x000000, color, MathHelper.clamp(amount, 0.0f, 1.0f));
    }

    /** The colour of Master mastery's golden trails. */
    static int gold() {
        return GOLD;
    }

    static float smoothstep(float edge0, float edge1, float value) {
        float t = MathHelper.clamp((value - edge0) / (edge1 - edge0), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    /**
     * The points of one blade's swept surface: a row per sampled time (newest first), a column per point of its
     * trail line (plus, for a pointed blade, one past its tip for the glow), in the world relative to the trail's
     * origin; with how fast the blade moved at each row.
     */
    private static final class Sheet {
        final Vector3f[][] world;
        final float[] v;
        final float[] gate;
        final boolean evenly;
        final int tipColumn;

        private Sheet(Vector3f[][] world, float[] v, float[] gate, boolean evenly, int tipColumn) {
            this.world = world;
            this.v = v;
            this.gate = gate;
            this.evenly = evenly;
            this.tipColumn = tipColumn;
        }

        static Sheet of(WeaponAnchors.Blade blade, SlashStyle style, SwingTrail.Placement[] poses, List<Double> times,
                        float stretch) {
            List<WeaponAnchors.Point> line = blade.trail();
            int points = line.size();
            boolean evenly = blade.evenly();
            boolean halo = !evenly && style.halo() > 0.0f;
            int columns = points + (halo ? 1 : 0);
            float[] v = new float[columns];
            float[] along = new float[points];
            for (int index = 1; index < points; index++) {
                along[index] = along[index - 1] + distance(line.get(index - 1), line.get(index));
            }
            float total = Math.max(1.0e-4f, along[points - 1]);
            for (int index = 0; index < points; index++) {
                v[index] = along[index] / total * (evenly ? 1.0f : SlashTextures.TIP_V);
            }
            if (halo) {
                v[columns - 1] = 1.0f;
            }
            int rows = poses.length;
            Vector3f[][] world = new Vector3f[rows][columns];
            for (int row = 0; row < rows; row++) {
                for (int index = 0; index < points; index++) {
                    WeaponAnchors.Point point = line.get(index);
                    world[row][index] = SwingTrail.toWorld(poses[row],
                            new Vector3f(point.x(), point.y(), point.z()).mul(PIXEL), stretch, new Vector3f());
                }
                if (halo) {
                    Vector3f tip = world[row][points - 1];
                    Vector3f out = new Vector3f(tip).sub(world[row][points - 2]);
                    if (out.lengthSquared() > 1.0e-10f) {
                        out.normalize().mul(style.halo());
                    }
                    world[row][columns - 1] = new Vector3f(tip).add(out);
                }
            }
            float[] speed = new float[rows];
            for (int row = 0; row + 1 < rows; row++) {
                float elapsed = (float) Math.max(1.0e-3, times.get(row) - times.get(row + 1));
                speed[row] = world[row][points - 1].distance(world[row + 1][points - 1]) / elapsed;
            }
            speed[rows - 1] = rows > 1 ? speed[rows - 2] : 0.0f;
            float[] gate = new float[rows];
            for (int row = 0; row < rows; row++) {
                // Averaged with the neighbours, so one uneven frame does not make the trail flicker.
                float averaged = (speed[Math.max(0, row - 1)] + 2.0f * speed[row] + speed[Math.min(rows - 1, row + 1)])
                        / 4.0f;
                gate[row] = smoothstep(style.minSpeed(), style.fullSpeed(), averaged);
            }
            return new Sheet(world, v, gate, evenly, points - 1);
        }

        /**
         * The point a row's line narrows towards as it ages (the tip of a pointed blade, the middle of an even
         * one), or spreads from ({@code spreading}: the inner end of a pointed blade).
         */
        Vector3f anchor(int row, boolean spreading) {
            Vector3f[] line = world[row];
            if (evenly) {
                return new Vector3f(line[0]).add(line[tipColumn]).mul(0.5f);
            }
            return spreading ? line[0] : line[tipColumn];
        }

        private static float distance(WeaponAnchors.Point a, WeaponAnchors.Point b) {
            float dx = a.x() - b.x();
            float dy = a.y() - b.y();
            float dz = a.z() - b.z();
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }
}
