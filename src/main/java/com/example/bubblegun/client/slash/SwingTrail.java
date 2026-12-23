package com.example.bubblegun.client.slash;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The recent poses of one moving weapon (one half of it, in one view), as it was drawn frame by frame: where its
 * model was and how it was turned, and what the move was doing then. Between two recorded frames the pose is
 * interpolated (a smooth curve through the positions, the turn eased along the shortest way), so trails drawn
 * from it have the same smooth shape at 20 frames per second as at 200.
 *
 * <p>Positions are kept relative to an origin near the weapon, so they keep their precision far from the world's
 * centre. A pose drawn in first person is kept in the view space of the held item together with the camera at
 * that moment, and turned into the world with it (see {@link #toWorld}).
 */
@Environment(EnvType.CLIENT)
final class SwingTrail {

    /** Frames closer together than this (ticks) add nothing: at very high frame rates every other one is skipped. */
    private static final double MIN_FRAME_SPACING = 0.04;
    private static final int MAX_FRAMES = 200;
    /** A jump further than this (blocks) between frames is a teleport, not a swing: the trail starts over. */
    private static final float TELEPORT_DISTANCE = 6.0f;
    /** The largest turn between two samples of a drawn trail (radians); faster turns are cut into more samples. */
    private static final float MAX_STEP_ANGLE = 0.14f;
    private static final float MAX_STEP_DISTANCE = 0.12f;
    private static final int MAX_STEPS_PER_FRAME = 10;

    /**
     * What the move was doing when a frame was drawn.
     *
     * @param strike   0..1: 1 while a blow is being struck (from the swing into the follow-through), 0 outside
     * @param emphasis how strongly the move shows: 1 for an ordinary blow, more for charged blows and specials, 0
     *                 when no move plays
     * @param air      strength 0..1 of the air rippling behind the blade
     * @param ghosts   afterimages the blade leaves
     */
    record Moment(float strike, float emphasis, float air, float ghosts) {

        static final Moment IDLE = new Moment(0.0f, 0.0f, 0.0f, 0.0f);
    }

    /** One recorded pose. {@code view} is the camera's turn for a first person pose, {@code null} otherwise. */
    private record Frame(double time, Vector3f position, Quaternionf rotation, float scale,
                         @Nullable Quaternionf view, Vector3f viewOffset, Moment moment) {
    }

    /** A pose between frames, filled in by {@link #placement}. */
    static final class Placement {
        final Vector3f position = new Vector3f();
        final Quaternionf rotation = new Quaternionf();
        float scale = 1.0f;
        boolean firstPerson;
        final Quaternionf view = new Quaternionf();
        final Vector3f viewOffset = new Vector3f();
        float strike;
        float emphasis;
        float air;
        float ghosts;
    }

    private final Vec3d origin;
    private final List<Frame> frames = new ArrayList<>();
    private double lastSeen;
    private final Vector3f tipVelocity = new Vector3f();
    /** How much wider the world's view is than the held item's, as last drawn (first person; 1 otherwise). */
    private float stretch = 1.0f;

    /** A trail whose positions are kept relative to {@code origin} (a point near the weapon). */
    /** When fragments were last thrown off along this trail (see {@code SwingSparks}), and the share left over. */
    private double sparkTime = Double.NaN;
    private float sparkCarry;

    SwingTrail(Vec3d origin) {
        this.origin = origin;
    }

    /** The point positions are relative to. */
    Vec3d origin() {
        return origin;
    }

    /** How the blade's tip was last moving (blocks per tick, in the world). */
    Vector3f tipVelocity() {
        return tipVelocity;
    }

    /** Sets how the blade's tip is moving now (blocks per tick, in the world). */
    void tipVelocity(Vector3f velocity) {
        tipVelocity.set(velocity);
    }

    /** How much wider the world's view was than the held item's when it was last drawn (1 in third person). */
    float stretch() {
        return stretch;
    }

    /** Sets how much wider the world's view is than the held item's (first person; 1 otherwise). */
    void stretch(float value) {
        stretch = Float.isFinite(value) && value > 0.0f ? value : 1.0f;
    }

    /** When the weapon was last drawn, in ticks of the {@link SlashClock}. */
    double lastSeen() {
        return lastSeen;
    }

    /**
     * Records the weapon as drawn now.
     *
     * @param model      the model's matrix (model space in blocks to the drawing space)
     * @param camera     the camera's position (third person: the drawing space is the world shifted by it)
     * @param view       the camera's turn for first person (the drawing space is then the held item's view
     *                   space), {@code null} for third person
     */
    void record(double time, Matrix4f model, Vec3d camera, @Nullable Quaternionf view, Moment moment) {
        lastSeen = time;
        if (!frames.isEmpty() && time - frames.get(frames.size() - 1).time() < MIN_FRAME_SPACING) {
            return;
        }
        Vector3f position = model.getTranslation(new Vector3f());
        Quaternionf rotation = model.getNormalizedRotation(new Quaternionf());
        float scale = model.getScale(new Vector3f()).x;
        Vector3f offset = new Vector3f((float) (camera.x - origin.x), (float) (camera.y - origin.y),
                (float) (camera.z - origin.z));
        Frame frame;
        if (view == null) {
            frame = new Frame(time, position.add(offset), rotation, scale, null, new Vector3f(), moment);
        } else {
            frame = new Frame(time, position, rotation, scale, new Quaternionf(view), offset, moment);
        }
        if (!frames.isEmpty()) {
            Frame last = frames.get(frames.size() - 1);
            boolean viewChanged = (last.view() == null) != (frame.view() == null);
            if (viewChanged || worldPosition(last).distance(worldPosition(frame)) > TELEPORT_DISTANCE
                    || time < last.time()) {
                frames.clear();
            }
        }
        frames.add(frame);
        if (frames.size() > MAX_FRAMES) {
            frames.remove(0);
        }
    }

    /** Forgets the frames older than {@code keep} ticks before {@code now}, keeping one older for the edge. */
    void prune(double now, double keep) {
        int drop = 0;
        while (drop + 1 < frames.size() && frames.get(drop + 1).time() < now - keep) {
            drop++;
        }
        if (drop > 0) {
            frames.subList(0, drop).clear();
        }
    }

    /**
     * How many fragments to throw off now for a rate per tick: the ticks since the last call times the rate, with
     * the fraction carried over, so the count is the same at any frame rate. The first call (or one after a long
     * gap) throws none.
     *
     * @return {ticks since the last call, how many}
     */
    double[] sparkStep(double now, float ratePerTick) {
        double elapsed = Double.isNaN(sparkTime) || now < sparkTime || now - sparkTime > 4.0 ? 0.0 : now - sparkTime;
        sparkTime = now;
        float expected = (float) (ratePerTick * elapsed) + sparkCarry;
        int count = (int) Math.floor(expected);
        sparkCarry = expected - count;
        return new double[] {elapsed, count};
    }

    /** Whether there is anything to draw: two frames or more. */
    boolean drawable() {
        return frames.size() >= 2;
    }

    /** Time of the newest frame. */
    double newest() {
        return frames.isEmpty() ? Double.NEGATIVE_INFINITY : frames.get(frames.size() - 1).time();
    }

    /**
     * Times to sample a drawn trail at, newest first, from the newest frame back to {@code from} (or the oldest
     * frame), close enough together that the blade never turns more than a few degrees between two of them.
     *
     * @param out filled with the times
     * @param max the most times to give
     */
    void sampleTimes(double from, List<Double> out, int max) {
        out.clear();
        if (!drawable()) {
            return;
        }
        for (int index = frames.size() - 1; index > 0 && out.size() < max; index--) {
            Frame newer = frames.get(index);
            Frame older = frames.get(index - 1);
            if (newer.time() <= from) {
                break;
            }
            float angle = angle(older.rotation(), newer.rotation());
            if (older.view() != null && newer.view() != null) {
                angle += angle(older.view(), newer.view());
            }
            float distance = worldPosition(older).distance(worldPosition(newer));
            int steps = Math.max(1, Math.min(MAX_STEPS_PER_FRAME,
                    (int) Math.ceil(Math.max(angle / MAX_STEP_ANGLE, distance / MAX_STEP_DISTANCE))));
            double span = newer.time() - older.time();
            for (int step = 0; step < steps && out.size() < max; step++) {
                double time = newer.time() - span * step / steps;
                if (time <= from) {
                    break;
                }
                out.add(time);
            }
        }
        double oldest = Math.max(from, frames.get(0).time());
        if (out.size() < max && (out.isEmpty() || out.get(out.size() - 1) > oldest)) {
            out.add(oldest);
        }
    }

    /**
     * Fills {@code out} with the pose at a time between the oldest and the newest frame (clamped to them).
     *
     * @throws IllegalStateException if there are fewer than two frames
     */
    void placement(double time, Placement out) {
        if (!drawable()) {
            throw new IllegalStateException("a trail needs two frames to be sampled");
        }
        int last = frames.size() - 1;
        double clamped = Math.max(frames.get(0).time(), Math.min(frames.get(last).time(), time));
        int index = segment(clamped);
        Frame a = frames.get(index);
        Frame b = frames.get(index + 1);
        double span = b.time() - a.time();
        float t = span <= 0.0 ? 1.0f : (float) ((clamped - a.time()) / span);
        hermite(index, t, Frame::position, out.position);
        out.rotation.set(a.rotation()).slerp(b.rotation(), t);
        out.scale = a.scale() + (b.scale() - a.scale()) * t;
        out.firstPerson = b.view() != null;
        if (a.view() != null && b.view() != null) {
            out.view.set(a.view()).slerp(b.view(), t);
            hermite(index, t, Frame::viewOffset, out.viewOffset);
        } else {
            out.view.identity();
            out.viewOffset.zero();
        }
        Moment from = a.moment();
        Moment to = b.moment();
        out.strike = from.strike() + (to.strike() - from.strike()) * t;
        out.emphasis = from.emphasis() + (to.emphasis() - from.emphasis()) * t;
        out.air = from.air() + (to.air() - from.air()) * t;
        out.ghosts = from.ghosts() + (to.ghosts() - from.ghosts()) * t;
    }

    /**
     * Where a point of the model (in blocks) is in the world, relative to {@link #origin}, in a pose.
     *
     * @param stretch how much wider the world's view is than the held item's (first person; see
     *                {@code WarriorFirstPerson#mainHandPoint})
     */
    static Vector3f toWorld(Placement pose, Vector3f model, float stretch, Vector3f out) {
        out.set(model).mul(pose.scale);
        pose.rotation.transform(out);
        out.add(pose.position);
        if (pose.firstPerson) {
            out.mul(stretch, stretch, 1.0f);
            pose.view.transform(out);
            out.add(pose.viewOffset);
        }
        return out;
    }

    /** The matrix taking the model (in blocks) to the world, relative to {@link #origin}, in a pose. */
    static Matrix4f modelToWorld(Placement pose, float stretch) {
        Matrix4f matrix = new Matrix4f();
        if (pose.firstPerson) {
            matrix.translate(pose.viewOffset).rotate(pose.view).scale(stretch, stretch, 1.0f);
        }
        return matrix.translate(pose.position).rotate(pose.rotation).scale(pose.scale);
    }

    private int segment(double time) {
        int low = 0;
        int high = frames.size() - 1;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (frames.get(middle).time() <= time) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** A smooth curve through the frames' vectors (cubic Hermite with Catmull-Rom slopes over uneven times). */
    private void hermite(int index, float t, Function<Frame, Vector3f> value, Vector3f out) {
        Frame a = frames.get(index);
        Frame b = frames.get(index + 1);
        float span = (float) (b.time() - a.time());
        Vector3f slopeA = slope(index, value);
        Vector3f slopeB = slope(index + 1, value);
        float t2 = t * t;
        float t3 = t2 * t;
        float h00 = 2.0f * t3 - 3.0f * t2 + 1.0f;
        float h10 = t3 - 2.0f * t2 + t;
        float h01 = -2.0f * t3 + 3.0f * t2;
        float h11 = t3 - t2;
        out.set(value.apply(a)).mul(h00)
                .add(slopeA.mul(h10 * span))
                .add(new Vector3f(value.apply(b)).mul(h01))
                .add(slopeB.mul(h11 * span));
    }

    /** Slope of the frames' vectors at a frame, per tick (one-sided at the ends). */
    private Vector3f slope(int index, Function<Frame, Vector3f> value) {
        int before = Math.max(0, index - 1);
        int after = Math.min(frames.size() - 1, index + 1);
        double span = frames.get(after).time() - frames.get(before).time();
        if (span <= 0.0) {
            return new Vector3f();
        }
        return new Vector3f(value.apply(frames.get(after))).sub(value.apply(frames.get(before)))
                .div((float) span);
    }

    /** Where a frame's model origin is in the world (relative to the origin), for spotting jumps. */
    private static Vector3f worldPosition(Frame frame) {
        Vector3f position = new Vector3f(frame.position());
        if (frame.view() != null) {
            frame.view().transform(position);
            position.add(frame.viewOffset());
        }
        return position;
    }

    /** The angle between two turns, radians. */
    private static float angle(Quaternionf a, Quaternionf b) {
        float dot = Math.abs(a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w);
        return 2.0f * (float) Math.acos(Math.min(1.0f, dot));
    }
}
