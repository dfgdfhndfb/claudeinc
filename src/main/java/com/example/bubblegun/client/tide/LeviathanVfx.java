package com.example.bubblegun.client.tide;

import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.tide.logic.LeviathanShapes;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.ranger.core.LeviathanPath;
import com.example.bubblegun.ranger.core.LeviathanPhase;
import com.example.bubblegun.ranger.core.SpecialGeometry;
import com.example.bubblegun.ranger.entity.LeviathanEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * LEVIATHAN TIDE's water, layered round the sea dragon ({@link LeviathanEntity}, whose model WP-D draws): while it
 * forms, the head, then the body, the fins, the rings of water and last the eyes take shape out of water; while it
 * swims, a skin of flowing water over its body and a wake of water and foam behind its tail; a burst of water where
 * it passes through each foe; the torrent from its jaws; and at the end the body breaking into huge bubbles that
 * burst one after another where the server set them off, leaving an area of foam. The moments come from the
 * special's stages ({@link Beat}); the body from the entity's recorded path.
 */
@Environment(EnvType.CLIENT)
public final class LeviathanVfx {

    /** The dragon and its moments are drawn within this distance of the camera, blocks. */
    public static final double REACH = 128.0;
    /** Wake points beyond the body's tail, along the path the head has come. */
    private static final int WAKE_POINTS = 8;
    /** The break's huge bubbles sit this far above the ground found under them, blocks, at most. */
    private static final double GROUND_BELOW = 2.5;
    private static final double SECONDS_PER_TICK = 0.05;

    private static final BudgetWriter BUDGET = new BudgetWriter();
    private static final double[] SPINE = new double[(LeviathanPath.SEGMENTS + 1) * 3];
    private static final double[] WAKE = new double[(WAKE_POINTS + 1) * 3];
    private static final double[] BURSTS = new double[LeviathanPath.SEGMENTS * 3];

    /** What a moment of the special is. */
    public enum BeatKind {
        /** It passed through a foe (at: the foe's middle). */
        IMPACT,
        /** Its jaws opened (at: the mouth; direction: the stream's axis times its reach). */
        BREATH,
        /** One of its huge bubbles burst (index 0..5, head to tail). */
        BURST
    }

    /** A moment of the special, {@code time} on the effects clock (seconds). */
    public record Beat(BeatKind kind, Vec3d at, Vec3d direction, int index, float time) {
    }

    private LeviathanVfx() {
    }

    /**
     * Draws the dragon's water and its moments.
     *
     * @param dragon the head entity, or null once it is gone (its moments still play out)
     * @param beats  the special's moments so far, in the order they came
     * @param now    the effects clock, seconds
     * @param fade   1 while the special runs, falling to 0 as it ends
     */
    public static void draw(FxGeometry.Writer writer, @Nullable LeviathanEntity dragon, List<Beat> beats, float now,
                            float tickDelta, long seed, float fade) {
        if (!(fade > 0.0f)) {
            return;
        }
        if (dragon != null && !dragon.isRemoved()) {
            body(writer, dragon, now, tickDelta, seed, fade);
        }
        int bursts = 0;
        float firstBurst = Float.NaN;
        double lowest = Double.MAX_VALUE;
        for (Beat beat : beats) {
            float age = now - beat.time();
            switch (beat.kind()) {
                case IMPACT -> {
                    ExpansionDetail detail = TideDetail.at(beat.at(), REACH);
                    if (detail != null) {
                        LeviathanShapes.hit(BUDGET.start(writer, detail.budget()), beat.at().x, beat.at().y,
                                beat.at().z, age, now, detail, seed + beat.index() * 13L, fade);
                    }
                }
                case BREATH -> {
                    ExpansionDetail detail = TideDetail.at(beat.at(), REACH);
                    if (detail != null) {
                        Vec3d axis = beat.direction();
                        LeviathanShapes.jaws(BUDGET.start(writer, detail.budget()), beat.at().x, beat.at().y,
                                beat.at().z, axis.x, axis.y, axis.z, age, now, detail, seed + 7, fade);
                    }
                }
                case BURST -> {
                    if (bursts < LeviathanPath.SEGMENTS) {
                        BURSTS[bursts * 3] = beat.at().x;
                        BURSTS[bursts * 3 + 1] = beat.at().y;
                        BURSTS[bursts * 3 + 2] = beat.at().z;
                        bursts++;
                        firstBurst = Float.isNaN(firstBurst) ? beat.time() : Math.min(firstBurst, beat.time());
                        lowest = Math.min(lowest, beat.at().y);
                    }
                }
            }
        }
        if (bursts > 0) {
            Vec3d centre = new Vec3d(BURSTS[0], BURSTS[1], BURSTS[2]);
            ExpansionDetail detail = TideDetail.at(centre, REACH);
            if (detail != null) {
                LeviathanShapes.breakApart(BUDGET.start(writer, detail.budget()), BURSTS, bursts,
                        lowest - GROUND_BELOW, now - firstBurst, now, detail, seed + 11, fade);
            }
        }
    }

    /** The dragon's body (forming, swimming) and the wake behind its tail. */
    private static void body(FxGeometry.Writer writer, LeviathanEntity dragon, float now, float tickDelta, long seed,
                             float fade) {
        Vec3d head = dragon.getLerpedPos(tickDelta);
        ExpansionDetail detail = TideDetail.at(head, REACH);
        if (detail == null) {
            return;
        }
        LeviathanPhase phase = dragon.phase();
        float phaseTicks = dragon.phaseTicks(tickDelta);
        double formation = phase == LeviathanPhase.FORM
                ? Math.min(1.0, phaseTicks / Math.max(1, LeviathanPhase.FORM.maxTicks())) : 1.0;
        // The body gives way to the huge bubbles as it breaks.
        float bodyFade = phase == LeviathanPhase.BREAK
                ? fade * (float) Math.max(0.0, 1.0 - phaseTicks * SECONDS_PER_TICK / LeviathanShapes.BREAK.speed()
                / LeviathanShapes.BREAK.childRate()) : fade;
        List<Vec3d> segments = dragon.bodySegments();
        int count = 0;
        SPINE[count * 3] = head.x;
        SPINE[count * 3 + 1] = head.y;
        SPINE[count * 3 + 2] = head.z;
        count++;
        for (Vec3d segment : segments) {
            if (count > LeviathanPath.SEGMENTS) {
                break;
            }
            SPINE[count * 3] = segment.x;
            SPINE[count * 3 + 1] = segment.y;
            SPINE[count * 3 + 2] = segment.z;
            count++;
        }
        FxGeometry.Writer capped = BUDGET.start(writer, detail.budget());
        LeviathanShapes.body(capped, SPINE, count, formation, now, detail, seed, bodyFade);
        if (phase == LeviathanPhase.SWIM || phase == LeviathanPhase.JAWS) {
            wake(capped, dragon, now, detail, seed, fade);
        }
    }

    /** The wake: the path the head has come beyond the body's tail, oldest first. */
    private static void wake(FxGeometry.Writer writer, LeviathanEntity dragon, float now, ExpansionDetail detail,
                             long seed, float fade) {
        double spacing = LeviathanPath.SPACING * dragon.size();
        List<SpecialGeometry.Point> along = dragon.path().segments(LeviathanPath.SEGMENTS + WAKE_POINTS, spacing);
        int from = LeviathanPath.SEGMENTS - 1;
        if (along.size() <= from + 1) {
            return;
        }
        int count = 0;
        for (int index = along.size() - 1; index >= from && count <= WAKE_POINTS; index--) {
            SpecialGeometry.Point point = along.get(index);
            WAKE[count * 3] = point.x();
            WAKE[count * 3 + 1] = point.y();
            WAKE[count * 3 + 2] = point.z();
            count++;
        }
        LeviathanShapes.wake(writer, WAKE, count, now, detail, seed + 3, fade);
    }
}
