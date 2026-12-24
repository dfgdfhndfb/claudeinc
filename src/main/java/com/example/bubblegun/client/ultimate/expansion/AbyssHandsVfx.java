package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.HandsShapes;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.HandAction;
import com.example.bubblegun.ultimate.core.HandsTimeline;
import com.example.bubblegun.ultimate.entity.AbyssHandEntity;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hands of the Abyss — the Grasp of the Deep, as this client draws it: the dark circles under the chosen foes
 * (from the cast's plan records: where, how wide, when each hand rises), the splash as each hand bursts out, the
 * liquid round every hand while it stands (foam at its base, bubbles rising inside it, drips off its fingers), a
 * splash where a hand slams, spray where it throws, the big bubbles it dissolves into when it breaks, and the final
 * clutch and crush timed with {@link HandsTimeline} (the server's own timing). The hands themselves are
 * {@link AbyssHandEntity}s drawn by their model; their tracked action ({@link HandAction}) times the liquid's
 * moments. The stages' particles and sounds come from {@code vfx/projectile/ultimate/abyss_hands.json}.
 */
@Environment(EnvType.CLIENT)
final class AbyssHandsVfx extends AbilityVfx<AbyssHandsVfx.Cast> {

    /** How far from the camera a cast is drawn, blocks. */
    private static final double REACH = 160.0;
    /** A circle opens over this many ticks; the splash of a rising hand lasts {@link #SPLASH_TICKS}. */
    private static final double OPEN_TICKS = 8.0;
    private static final double SPLASH_TICKS = 20.0;
    /** A circle keeps showing this long after its hand rose, ticks (its pool fades under the hand). */
    private static final double CIRCLE_AFTER_RISE = 10.0;
    /** The slam's palm meets the ground, the clash's hands meet and the throw lets go this far in, ticks. */
    private static final int SLAM_HIT = 5;
    private static final int CLASH_HIT = 5;
    private static final int THROW_RELEASE = 6;
    /** The most circles and moments one cast keeps. */
    private static final int MAX_MARKS = 64;
    private static final int MAX_MOMENTS = 48;
    /** A moment (splash, spray, dissolving hand) is drawn for this long, seconds. */
    private static final float MOMENT_SECONDS = 4.0f;
    /** Pool particles every this many ticks per circle; drips from each hand every this many. */
    private static final int POOL_EVERY = 6;
    private static final int DRIP_EVERY = 5;

    /** Hand entities seen on this client and not yet gone. */
    private final List<AbyssHandEntity> hands = new ArrayList<>();

    @Override
    Cast create(UltimateStagePayload payload, float now) {
        return new Cast(payload, now, hands);
    }

    @Override
    double reach() {
        return REACH;
    }

    /** An entity came into the client's world: hands are kept for their casts. */
    void onEntity(Entity entity) {
        if (entity instanceof AbyssHandEntity hand && !hands.contains(hand)) {
            hands.add(hand);
        }
    }

    /** Forgets hands that are gone. */
    void forgetGone() {
        hands.removeIf(Entity::isRemoved);
    }

    /** Forgets every hand (leaving the world). */
    void clearHands() {
        hands.clear();
    }

    /** A dark circle from the plan. */
    record Mark(Vec3d at, double radius, int role, int riseTick, double arrived) {
    }

    /** What kind of liquid moment a hand made. */
    enum MomentKind { SPLASH, SPRAY, DISSOLVE }

    /**
     * A moment of a hand's liquid: a splash where it slammed, spray where it threw, big bubbles where it broke.
     *
     * @param at        where (the ground for splashes and dissolving, the palm for spray)
     * @param direction which way the spray flies (zero for the others)
     * @param size      the splash's radius, or the dissolving hand's height
     * @param width     the dissolving hand's width
     */
    record Moment(MomentKind kind, Vec3d at, Vec3d direction, double size, double width, float time) {
    }

    /** What a hand was last seen doing, to notice when it starts something new. */
    private record Seen(HandAction action, int start, boolean played) {
    }

    /** One Hands of the Abyss cast. */
    static final class Cast extends ExpansionCast {
        final Vec3d centre;
        final HandsTimeline timeline;
        final List<Mark> marks = new ArrayList<>();
        final List<Moment> moments = new ArrayList<>();
        /** This cast's hands standing now. */
        final List<AbyssHandEntity> standing = new ArrayList<>();
        private final Map<Integer, Seen> seen = new HashMap<>();
        private final List<AbyssHandEntity> known;
        @Nullable
        Event clutched;
        @Nullable
        Event crushed;
        boolean shaken;

        Cast(UltimateStagePayload payload, float now, List<AbyssHandEntity> known) {
            super(payload, now, new PhaseClock(0, 1, 2, 3, 4));
            this.known = known;
            this.centre = new Vec3d(payload.x(), payload.y(), payload.z());
            this.timeline = new HandsTimeline(Math.round(payload.a()), Math.round(payload.b()),
                    Math.round(payload.c()), payload.d(), Math.round(payload.e()));
            int fade = timeline.sinkEndTick();
            this.clock = new PhaseClock(timeline.graspTick(), timeline.riseTick(0) + 12, timeline.crushTick(), fade,
                    fade + (int) Math.round(UltimateConfig.get().hands.residueSeconds * TICKS_PER_SECOND));
        }

        @Override
        void onStage(Event event, float now) {
            switch (event.stage()) {
                case HANDS_CLUTCH -> clutched = clutched == null ? event : clutched;
                case HANDS_CRUSH -> crushed = crushed == null ? event : crushed;
                case SETTLE -> clock = clock.withFade((int) Math.round(tickOf(event)));
                default -> {
                }
            }
        }

        @Override
        void onPlan(UltimatePlanPayload payload, float now) {
            if (payload.channel() != HandsTimeline.CHANNEL_MARKS) {
                return;
            }
            float[] values = payload.values();
            int fields = HandsTimeline.MARK_FIELDS;
            double arrived = ticks(now);
            for (int at = 0; at + fields <= values.length && marks.size() < MAX_MARKS; at += fields) {
                double radius = Float.isFinite(values[at + 3]) ? Math.max(0.5, values[at + 3]) : 1.8;
                marks.add(new Mark(new Vec3d(values[at], values[at + 1], values[at + 2]), radius,
                        Math.round(values[at + 4]), Math.round(values[at + 5]), arrived));
            }
        }

        /** The clutch's radius: the stage's, or the area's two thirds. */
        double crushRadius() {
            return crushed != null ? Math.max(1.0, crushed.value()) : clutched != null
                    ? Math.max(1.0, clutched.value()) : timeline.radius() * 0.67;
        }

        /** The angles of the hands round the centre: where this cast's hands stand, or the server's ring. */
        double[] angles() {
            if (standing.isEmpty()) {
                return HandsShapes.ringAngles(Math.max(1, timeline.hands()), seed);
            }
            double[] angles = new double[standing.size()];
            for (int index = 0; index < angles.length; index++) {
                Vec3d at = standing.get(index).getPos();
                angles[index] = Math.atan2(at.z - centre.z, at.x - centre.x);
            }
            return angles;
        }

        @Override
        Vec3d centre() {
            return centre;
        }

        @Override
        float pose(double ticks) {
            if (ticks < timeline.graspTick() + 6) {
                return raised(ticks, timeline.graspTick() + 6);
            }
            double clutch = timeline.clutchTick();
            return raised(ticks - clutch, timeline.crushTick() + 6 - clutch);
        }

        @Override
        void tick(MinecraftClient client, float now, ExpansionDetail detail) {
            double ticks = ticks(now);
            long tick = (long) ticks;
            moments.removeIf(moment -> now - moment.time() > MOMENT_SECONDS);
            standing.clear();
            for (AbyssHandEntity hand : known) {
                if (!hand.isRemoved() && hand.castId() == id) {
                    standing.add(hand);
                    watch(hand, now, detail);
                }
            }
            seen.keySet().removeIf(handId -> standing.stream().noneMatch(hand -> hand.getId() == handId));
            for (Mark mark : marks) {
                if (ticks < mark.riseTick() && (tick + mark.riseTick()) % POOL_EVERY == 0) {
                    ExpansionFx.spawn("hands/pool", mark.at().add(0.0, 0.1, 0.0), (float) (mark.radius() / 1.8),
                            detail);
                }
                if (tick == mark.riseTick()) {
                    ExpansionFx.spawn("hands/emerge", mark.at().add(0.0, 0.2, 0.0), (float) (mark.radius() / 1.8),
                            detail);
                    ExpansionFx.sound("abyss_hands.motion", mark.at(), 0.9f, 0.9f + 0.05f * (mark.role() % 4));
                }
            }
            if (tick % DRIP_EVERY == 0) {
                for (AbyssHandEntity hand : standing) {
                    if (hand.action() != HandAction.BREAK && hand.action() != HandAction.SINK) {
                        ExpansionFx.spawn("hands/drip", hand.palm(), Math.max(0.6f, hand.scale()), detail);
                    }
                }
            }
            if (!shaken && ticks >= timeline.crushTick()) {
                shaken = true;
                ExpansionFx.shake(centre, 0.7f, 40.0f, 1.0f);
            }
        }

        /** Plays a hand's liquid moment once its action reaches it: the slam's splash, the throw's spray, breaking. */
        private void watch(AbyssHandEntity hand, float now, ExpansionDetail detail) {
            HandAction action = hand.action();
            int start = hand.actionStart();
            Seen last = seen.get(hand.getId());
            if (last == null || last.action() != action || last.start() != start) {
                last = new Seen(action, start, false);
            }
            boolean played = last.played() || moments.size() >= MAX_MOMENTS || play(hand, action, now, detail);
            seen.put(hand.getId(), new Seen(action, start, played));
        }

        /** Plays the moment of a hand's action if it has come; returns whether it did (or there is none). */
        private boolean play(AbyssHandEntity hand, HandAction action, float now, ExpansionDetail detail) {
            float into = hand.actionTicks(0.0f);
            Vec3d base = hand.getPos();
            double reach = HandsShapes.SPLASH.radius() * Math.max(0.6, hand.scale()) * AbyssHandEntity.BASE_WIDTH;
            switch (action) {
                case SLAM -> {
                    if (into < SLAM_HIT) {
                        return false;
                    }
                    Vec3d palm = hand.palm();
                    Vec3d ground = new Vec3d(palm.x, base.y, palm.z);
                    moments.add(new Moment(MomentKind.SPLASH, ground, Vec3d.ZERO, reach * 1.3, 0.0, now));
                    ExpansionFx.spawn("hands/slam", ground.add(0.0, 0.2, 0.0), hand.scale(), detail);
                    ExpansionFx.sound("abyss_hands.impact", ground, 1.0f, 0.9f);
                    ExpansionFx.shake(ground, 0.3f, 18.0f, 0.4f);
                    return true;
                }
                case CLASH -> {
                    if (into < CLASH_HIT) {
                        return false;
                    }
                    moments.add(new Moment(MomentKind.SPLASH, hand.palm(), Vec3d.ZERO, reach * 0.8, 0.0, now));
                    ExpansionFx.spawn("hands/slam", hand.palm(), hand.scale() * 0.7f, detail);
                    return true;
                }
                case THROW -> {
                    if (into < THROW_RELEASE) {
                        return false;
                    }
                    double yaw = Math.toRadians(hand.getYaw());
                    Vec3d facing = new Vec3d(-Math.sin(yaw), 0.6, Math.cos(yaw));
                    moments.add(new Moment(MomentKind.SPRAY, hand.palm(), facing, 0.0, 0.0, now));
                    ExpansionFx.spawn("hands/throw", hand.palm(), hand.scale(), facing, detail);
                    ExpansionFx.sound("abyss_hands.motion", hand.palm(), 0.8f, 1.25f);
                    return true;
                }
                case BREAK -> {
                    moments.add(new Moment(MomentKind.DISSOLVE, base, Vec3d.ZERO, Math.max(1.0, hand.getHeight()),
                            Math.max(0.5, hand.getWidth()), now));
                    ExpansionFx.spawn("hands/break", base.add(0.0, hand.getHeight() * 0.5, 0.0), hand.scale(),
                            detail);
                    ExpansionFx.sound("abyss_hands.impact", base, 0.8f, 1.2f);
                    return true;
                }
                default -> {
                    return true;
                }
            }
        }

        @Override
        void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade) {
            double ticks = ticks(now);
            double seconds = ticks / TICKS_PER_SECOND;
            long markSeed = seed;
            // The circles and the splash of each rising hand.
            for (Mark mark : marks) {
                markSeed += 17L;
                Vec3d at = mark.at();
                double yaw = Math.atan2(centre.z - at.z, centre.x - at.x);
                if (ticks < mark.riseTick() + CIRCLE_AFTER_RISE) {
                    double open = (ticks - mark.arrived()) / OPEN_TICKS;
                    double lead = Math.max(1.0, mark.riseTick() - mark.arrived());
                    double rise = 1.0 - (mark.riseTick() - ticks) / lead;
                    float out = (float) Math.max(0.0, Math.min(1.0, (mark.riseTick() + CIRCLE_AFTER_RISE - ticks)
                            / CIRCLE_AFTER_RISE));
                    HandsShapes.circle(writer, at.x, at.y, at.z, mark.radius(), open, rise, yaw, seconds, detail,
                            markSeed, fade * out);
                }
                double sinceRise = ticks - mark.riseTick();
                if (sinceRise >= 0.0 && sinceRise < SPLASH_TICKS) {
                    HandsShapes.splash(writer, at.x, at.y, at.z, mark.radius(), sinceRise / TICKS_PER_SECOND, seconds,
                            detail, markSeed + 1, fade);
                }
            }
            // The liquid round every hand standing (not while it dissolves or sinks).
            for (AbyssHandEntity hand : standing) {
                HandAction action = hand.action();
                if (action == HandAction.BREAK || action == HandAction.SINK) {
                    continue;
                }
                Vec3d base = hand.getPos();
                double height = Math.max(1.0, hand.getHeight());
                HandsShapes.liquid(writer, base.x, base.y, base.z, base.x, base.y + height, base.z,
                        Math.max(0.5, hand.getWidth()), seconds, detail, seed + hand.getId(), fade);
            }
            long momentSeed = seed + 1000L;
            for (Moment moment : moments) {
                momentSeed += 29L;
                double age = now - moment.time();
                Vec3d at = moment.at();
                switch (moment.kind()) {
                    case SPLASH -> HandsShapes.splash(writer, at.x, at.y, at.z, moment.size(), age, seconds, detail,
                            momentSeed, fade);
                    case SPRAY -> HandsShapes.spray(writer, at.x, at.y, at.z, moment.direction().x,
                            moment.direction().y, moment.direction().z, age, detail, momentSeed, fade);
                    case DISSOLVE -> HandsShapes.dissolve(writer, at.x, at.y, at.z, moment.size(), moment.width(),
                            age, detail, momentSeed, fade);
                }
            }
            // The clutch and the crush.
            if (ticks >= timeline.clutchTick() && ticks < timeline.crushTick()) {
                int count = Math.max(1, standing.isEmpty() ? timeline.hands() : standing.size());
                HandsShapes.clutch(writer, centre.x, centre.y, centre.z, timeline.ringRadiusAt(ticks, count),
                        timeline.clutchLiftAt(ticks), angles(), seed, seconds, detail, fade);
            }
            if (ticks >= timeline.crushTick()) {
                double[] angles = angles();
                double linger = UltimateConfig.get().hands.residueSeconds;
                HandsShapes.crush(writer, centre.x, centre.y, centre.z, crushRadius(),
                        HandsTimeline.closedRadius(angles.length), HandsTimeline.CLUTCH_LIFT, angles, seed,
                        (ticks - timeline.crushTick()) / TICKS_PER_SECOND, linger, seconds, detail, fade);
            }
        }
    }
}
