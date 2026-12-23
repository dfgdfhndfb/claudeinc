package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.OceanShapes;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.OceanTimeline;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Ocean God — Wrath of the Endless Tide, as this client draws it: the awakening at the caster's feet, the Ocean
 * Gate over the wave's start, the wave rolling from its start S to its end E (moved with {@link OceanTimeline}, the
 * same timing the server runs, and frozen where the server says it broke), its collapse and crash, the secondary
 * jets and the settling sheen; crest spray and wake particles along the way. The stages' particles and sounds come
 * from {@code vfx/projectile/ultimate/ocean_god.json}.
 */
@Environment(EnvType.CLIENT)
final class OceanGodVfx extends AbilityVfx<OceanGodVfx.Cast> {

    /** How far from the camera a cast is drawn, blocks. */
    private static final double REACH = 160.0;
    /** The wave rises out of the gate over this many ticks. */
    private static final double RISE_TICKS = 8.0;
    /** The gate dissolves over this many ticks once the wave breaks out. */
    private static final double RELEASE_TICKS = 16.0;
    /** The awakening fades over this many ticks after the surge. */
    private static final double AWAKEN_FADE_TICKS = 12.0;
    /** The wake lingers this long after the wave is gone, ticks. */
    private static final double WAKE_LINGER_TICKS = 60.0;
    /** The crushed crest keeps falling this many ticks past the collapse. */
    private static final int FALL_TAIL = 6;
    /** Collapse ticks assumed until the break stage says (the server's default: one second). */
    private static final int DEFAULT_COLLAPSE = 20;
    /** Secondary jets assumed for the settle timing until they come. */
    private static final int DEFAULT_JETS = 5;
    /** The circle follows its caster this far from where the awakening began, blocks. */
    private static final double FOLLOW_REACH = 4.0;
    /** Crest spray every this many ticks; wake foam every this many. */
    private static final int SPRAY_EVERY = 2;
    private static final int WAKE_EVERY = 4;

    @Override
    Cast create(UltimateStagePayload payload, float now) {
        return new Cast(payload, now);
    }

    @Override
    double reach() {
        return REACH;
    }

    /** One Ocean God cast. */
    static final class Cast extends ExpansionCast {
        final OceanTimeline timeline;
        final Point start;
        final Point travel;
        final OceanShapes.WaveFrame frame;
        /** Where the circle is drawn: at the caster's feet, following small steps (not a teleport or a dash). */
        Vec3d feet;
        /** Where the server said the caster stood when the awakening began. */
        Vec3d awakenedAt;
        @Nullable
        Event broke;
        @Nullable
        Event settled;
        boolean crashed;

        Cast(UltimateStagePayload payload, float now) {
            super(payload, now, new PhaseClock(0, 1, 2, 3, 4));
            this.timeline = new OceanTimeline(Math.round(payload.a()), Math.round(payload.b()),
                    Math.round(payload.c()), payload.d(), payload.e());
            this.start = new Point(payload.x(), payload.y(), payload.z());
            this.travel = new Point(payload.dirX(), payload.dirY(), payload.dirZ());
            Point heading = OceanTimeline.heading(travel.x(), travel.z());
            this.frame = new OceanShapes.WaveFrame(start.x(), start.y(), start.z(), heading.x(), heading.z(),
                    timeline.width(), timeline.height());
            this.feet = new Vec3d(payload.x(), payload.y(), payload.z());
            this.awakenedAt = feet;
            int settle = timeline.plannedBreakTick() + OceanTimeline.settleDelay(DEFAULT_JETS, DEFAULT_COLLAPSE);
            this.clock = new PhaseClock(timeline.gateTick(), timeline.surgeTick(), timeline.plannedBreakTick(),
                    settle, settle + residueTicks());
        }

        private static int residueTicks() {
            return (int) Math.round(UltimateConfig.get().ocean.residueSeconds * TICKS_PER_SECOND) + 40;
        }

        @Override
        void onStage(Event event, float now) {
            switch (event.stage()) {
                case OCEAN_AWAKEN -> {
                    feet = event.at();
                    awakenedAt = event.at();
                }
                case OCEAN_BREAK -> {
                    if (broke == null) {
                        broke = event;
                        int tick = (int) Math.round(tickOf(event));
                        clock = clock.withImpact(tick).withFade(tick + OceanTimeline.settleDelay(DEFAULT_JETS,
                                collapseTicks()));
                    }
                }
                case SETTLE -> {
                    if (settled == null) {
                        settled = event;
                        clock = clock.withFade((int) Math.round(tickOf(event)));
                    }
                }
                default -> {
                }
            }
        }

        int collapseTicks() {
            return broke == null ? DEFAULT_COLLAPSE : Math.max(1, broke.index());
        }

        /** Where the wave's front is at a tick: rolling with the timeline, or where it broke. */
        Vec3d front(double ticks) {
            if (broke != null && ticks >= tickOf(broke)) {
                return broke.at();
            }
            Point at = timeline.front(start, travel, ticks);
            return new Vec3d(at.x(), at.y(), at.z());
        }

        /** Ticks since the wave broke, or below 0. */
        double sinceBreak(double ticks) {
            return broke == null ? -1.0 : ticks - tickOf(broke);
        }

        /** Where the crest comes down when it crashes: a little ahead of where the front stopped. */
        Vec3d crashPoint() {
            Vec3d at = broke == null ? front(timeline.plannedBreakTick()) : broke.at();
            return at.add(frame.hx() * timeline.height() * 1.1, 0.0, frame.hz() * timeline.height() * 1.1);
        }

        @Override
        Vec3d centre() {
            return new Vec3d(start.x() + travel.x() * 0.5, start.y(), start.z() + travel.z() * 0.5);
        }

        @Override
        float pose(double ticks) {
            return raised(ticks, timeline.surgeTick() + 6);
        }

        @Override
        void tick(MinecraftClient client, float now, ExpansionDetail detail) {
            double ticks = ticks(now);
            long tick = (long) ticks;
            Entity caster = client.world == null ? null : client.world.getEntityById(casterId);
            if (caster != null && ticks < timeline.surgeTick()
                    && caster.getPos().squaredDistanceTo(awakenedAt) <= FOLLOW_REACH * FOLLOW_REACH) {
                feet = caster.getPos();
            }
            double since = sinceBreak(ticks);
            boolean rolling = ticks >= timeline.surgeTick() && (broke == null || since < collapseTicks());
            if (rolling && tick % SPRAY_EVERY == 0) {
                Vec3d front = front(ticks);
                int sprays = detail.count(4, 1);
                for (int spray = 0; spray < sprays; spray++) {
                    double across = (UltimateShapes.noise(seed + tick, spray) - 0.5) * frame.width() * 0.85;
                    double height = timeline.height() * OceanShapes.edge(across, frame.width());
                    Vec3d at = front.add(-frame.hz() * across, height * 0.95, frame.hx() * across);
                    ExpansionFx.spawn("ocean/crest_spray", at, 1.0f, new Vec3d(frame.hx(), 0.6, frame.hz()), detail);
                }
            }
            if (rolling && tick % WAKE_EVERY == 0 && detail.has(FxQuality.MEDIUM)) {
                Vec3d front = front(ticks);
                double back = timeline.height() * OceanShapes.BACK_HEIGHTS * 0.6;
                double across = (UltimateShapes.noise(seed + tick, 9) - 0.5) * frame.width() * 0.8;
                ExpansionFx.spawn("ocean/wake", front.add(-frame.hx() * back - frame.hz() * across, 0.2,
                        -frame.hz() * back + frame.hx() * across), 1.0f, detail);
            }
            if (broke != null && !crashed && since >= OceanTimeline.crashDelay(collapseTicks())) {
                crashed = true;
                ExpansionFx.shake(crashPoint(), 0.8f, 48.0f, 1.2f);
            }
        }

        @Override
        void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade) {
            double ticks = ticks(now);
            double seconds = ticks / TICKS_PER_SECOND;
            // The awakening at the caster's feet.
            if (ticks < timeline.surgeTick() + AWAKEN_FADE_TICKS) {
                double share = Math.min(1.0, ticks / timeline.awakenTicks());
                float out = (float) Math.max(0.0, Math.min(1.0, (timeline.surgeTick() + AWAKEN_FADE_TICKS - ticks)
                        / AWAKEN_FADE_TICKS));
                OceanShapes.awakening(writer, feet.x, feet.y, feet.z, share, seconds, detail, seed, fade * out);
            }
            // The Ocean Gate, dissolving as the wave breaks out of it.
            if (ticks >= timeline.gateTick()) {
                double form = (ticks - timeline.gateTick()) / timeline.gateTicks();
                double release = (ticks - timeline.surgeTick()) / RELEASE_TICKS;
                if (release < 1.0) {
                    OceanShapes.gate(writer, frame, form, Math.max(0.0, release), seconds, detail, seed, fade);
                }
            }
            if (ticks < timeline.surgeTick()) {
                return;
            }
            // The wave: rolling, then rearing, curling over and crashing down.
            Vec3d front = front(ticks);
            OceanShapes.WaveFrame here = frame.at(front.x, front.y, front.z);
            double standing = Math.min(1.0, (ticks - timeline.surgeTick()) / RISE_TICKS);
            double since = sinceBreak(ticks);
            int collapse = collapseTicks();
            int crash = OceanTimeline.crashDelay(collapse);
            double curl = 0.5;
            double rear = 0.0;
            double drop = 0.0;
            if (since >= 0.0) {
                rear = Math.min(1.0, since / crash);
                curl = 0.5 + 0.7 * rear;
                if (since > crash) {
                    drop = Math.min(1.0, (since - crash) / (collapse - crash + FALL_TAIL));
                    curl = 1.2 + 0.8 * drop;
                }
            }
            if (drop < 1.0) {
                OceanShapes.wave(writer, here, standing, curl, rear, drop, seconds, detail, seed, fade);
            }
            double travelled = front.distanceTo(new Vec3d(start.x(), start.y(), start.z()));
            float wakeLeft = since < 0.0 ? 1.0f : (float) Math.max(0.0, 1.0 - since / WAKE_LINGER_TICKS);
            OceanShapes.wake(writer, here, travelled, seconds, detail, seed, fade * wakeLeft);
            // The crash, the jets and the settling sheen.
            if (since >= crash) {
                Vec3d at = crashPoint();
                double radius = broke == null ? frame.width() * 0.6 : Math.max(2.0, broke.value());
                OceanShapes.crash(writer, at.x, at.y, at.z, radius, timeline.height(),
                        (since - crash) / TICKS_PER_SECOND, seconds, detail, seed, fade);
            }
            for (Event event : events) {
                if (event.stage() == UltimateStage.OCEAN_JET) {
                    OceanShapes.jet(writer, event.at().x, event.at().y, event.at().z, Math.max(0.8, event.value()),
                            now - event.time(), seconds, detail, seed + event.index() * 31L, fade);
                }
            }
            if (settled != null) {
                double share = (now - settled.time()) / Math.max(1.0, UltimateConfig.get().ocean.residueSeconds);
                Vec3d at = crashPoint();
                OceanShapes.settle(writer, at.x, at.y, at.z, Math.max(3.0, broke == null ? frame.width() * 0.6
                        : broke.value()), share, seconds, detail, seed, fade);
            }
        }
    }
}
