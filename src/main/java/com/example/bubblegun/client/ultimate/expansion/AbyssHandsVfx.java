package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.HandsShapes;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.HandsTimeline;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Hands of the Abyss — the Grasp of the Deep, as this client draws it: the dark circles under the chosen foes
 * (from the cast's plan records: where, how wide, when each hand rises), the splash as each hand bursts out, the
 * liquid round every hand while it stands (foam at its base, bubbles rising inside it, drips off its fingers; the
 * hands themselves are entities drawn by their own model), the big bubbles a hand dissolves into when it breaks,
 * and the final clutch and crush timed with {@link HandsTimeline} (the server's own timing). The stages' particles
 * and sounds come from {@code vfx/projectile/ultimate/abyss_hands.json}.
 *
 * <p>Hand entities ({@code bubblegun:abyss_hand}) are recognised by their type and belong to the cast whose area
 * they stand in; until they have loaded on this client, the liquid is drawn round where their circle said they
 * would rise.
 */
@Environment(EnvType.CLIENT)
final class AbyssHandsVfx extends AbilityVfx<AbyssHandsVfx.Cast> {

    /** The hand entity's type. */
    static final Identifier HAND_TYPE = Identifier.of(BubbleGunMod.MOD_ID, "abyss_hand");
    /** How far from the camera a cast is drawn, blocks. */
    private static final double REACH = 160.0;
    /** A hand stands about this tall at scale 1 (the contract: 5 blocks), for circles whose hand is not loaded. */
    private static final double HAND_HEIGHT = 5.0;
    private static final double HAND_WIDTH = 1.8;
    /** A hand entity belongs to a cast if it stands within its area plus this, blocks. */
    private static final double AREA_SLACK = 6.0;
    /** A hand entity belongs to a circle if it stands within this of its centre, blocks. */
    private static final double MARK_SLACK = 2.5;
    /** A circle opens over this many ticks; the splash of a rising hand lasts {@link #SPLASH_TICKS}. */
    private static final double OPEN_TICKS = 8.0;
    private static final double SPLASH_TICKS = 20.0;
    /** A circle keeps showing this long after its hand rose, ticks (its pool fades under the hand). */
    private static final double CIRCLE_AFTER_RISE = 10.0;
    /** The most circles and dissolving hands one cast keeps. */
    private static final int MAX_MARKS = 64;
    private static final int MAX_DISSOLVES = 32;
    /** A dissolving hand is drawn for this long, seconds. */
    private static final float DISSOLVE_SECONDS = 4.0f;
    /** Pool particles every this many ticks per circle; drips from each hand every this many. */
    private static final int POOL_EVERY = 6;
    private static final int DRIP_EVERY = 5;

    /** Hand entities seen on this client and not yet gone. */
    private final List<Entity> hands = new ArrayList<>();

    @Override
    Cast create(UltimateStagePayload payload, float now) {
        return new Cast(payload, now, hands);
    }

    @Override
    double reach() {
        return REACH;
    }

    /** A hand entity came into the client's world. */
    void onEntity(Entity entity) {
        if (HAND_TYPE.equals(Registries.ENTITY_TYPE.getId(entity.getType())) && !hands.contains(entity)) {
            hands.add(entity);
        }
    }

    /** Forgets hands that are gone (each cast has seen them go in its own tick first). */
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

    /** A hand that broke, dissolving where it stood. */
    record Dissolve(Vec3d base, double height, double width, float time) {
    }

    /** One Hands of the Abyss cast. */
    static final class Cast extends ExpansionCast {
        final Vec3d centre;
        final HandsTimeline timeline;
        final List<Mark> marks = new ArrayList<>();
        final List<Dissolve> dissolves = new ArrayList<>();
        /** The hands this cast saw standing last tick, with where they stood. */
        final List<Entity> standing = new ArrayList<>();
        final List<Vec3d> standingAt = new ArrayList<>();
        private final List<Entity> known;
        @Nullable
        Event clutched;
        @Nullable
        Event crushed;
        boolean shaken;

        Cast(UltimateStagePayload payload, float now, List<Entity> known) {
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

        /** Whether a hand entity stands in this cast's area. */
        boolean owns(Entity hand) {
            double reach = timeline.radius() + AREA_SLACK;
            return hand.getPos().squaredDistanceTo(centre) <= reach * reach;
        }

        /** Whether a loaded hand stands on a circle. */
        boolean handOn(Mark mark) {
            for (Entity hand : standing) {
                if (hand.getPos().squaredDistanceTo(mark.at()) <= MARK_SLACK * MARK_SLACK) {
                    return true;
                }
            }
            return false;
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
            // Hands that went since last tick: broken ones dissolve (the clutch's hands sink instead).
            for (int index = 0; index < standing.size(); index++) {
                Entity hand = standing.get(index);
                if (hand.isRemoved() && ticks < timeline.clutchTick() && dissolves.size() < MAX_DISSOLVES) {
                    Vec3d base = standingAt.get(index);
                    dissolves.add(new Dissolve(base, Math.max(1.0, hand.getHeight()), Math.max(0.5, hand.getWidth()),
                            now));
                    ExpansionFx.spawn("hands/break", base.add(0.0, hand.getHeight() * 0.5, 0.0),
                            (float) Math.max(0.6, hand.getHeight() / HAND_HEIGHT), detail);
                    ExpansionFx.sound("abyss_hands.impact", base, 0.8f, 1.2f);
                }
            }
            dissolves.removeIf(dissolve -> now - dissolve.time() > DISSOLVE_SECONDS);
            standing.clear();
            standingAt.clear();
            for (Entity hand : known) {
                if (!hand.isRemoved() && owns(hand)) {
                    standing.add(hand);
                    standingAt.add(hand.getPos());
                }
            }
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
                for (Entity hand : standing) {
                    ExpansionFx.spawn("hands/drip", hand.getPos().add(0.0, hand.getHeight() * 0.9, 0.0),
                            (float) Math.max(0.6, hand.getHeight() / HAND_HEIGHT), detail);
                }
            }
            if (!shaken && ticks >= timeline.crushTick()) {
                shaken = true;
                ExpansionFx.shake(centre, 0.7f, 40.0f, 1.0f);
            }
        }

        @Override
        void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade) {
            double ticks = ticks(now);
            double seconds = ticks / TICKS_PER_SECOND;
            long markSeed = seed;
            // The circles, the splash of each rising hand, and the liquid of hands not loaded here.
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
                if (sinceRise >= 0.0 && ticks < timeline.clutchTick() && !handOn(mark)) {
                    HandsShapes.liquid(writer, at.x, at.y, at.z, at.x, at.y + HAND_HEIGHT, at.z, HAND_WIDTH, seconds,
                            detail, markSeed + 2, fade);
                }
            }
            // The liquid round every hand standing here.
            for (Entity hand : standing) {
                Vec3d base = hand.getPos();
                double height = Math.max(1.0, hand.getHeight());
                HandsShapes.liquid(writer, base.x, base.y, base.z, base.x, base.y + height, base.z,
                        Math.max(0.5, hand.getWidth()), seconds, detail, seed + hand.getId(), fade);
            }
            for (Dissolve dissolve : dissolves) {
                Vec3d base = dissolve.base();
                HandsShapes.dissolve(writer, base.x, base.y, base.z, dissolve.height(), dissolve.width(),
                        now - dissolve.time(), detail, seed + (long) (dissolve.time() * 100.0f), fade);
            }
            // The clutch and the crush.
            int count = Math.max(1, timeline.hands());
            if (ticks >= timeline.clutchTick() && ticks < timeline.crushTick()) {
                HandsShapes.clutch(writer, centre.x, centre.y, centre.z, timeline.ringRadiusAt(ticks, count),
                        timeline.clutchLiftAt(ticks), count, seed, seconds, detail, fade);
            }
            if (ticks >= timeline.crushTick()) {
                double linger = UltimateConfig.get().hands.residueSeconds;
                HandsShapes.crush(writer, centre.x, centre.y, centre.z, crushRadius(),
                        HandsTimeline.closedRadius(count), HandsTimeline.CLUTCH_LIFT, count, seed,
                        (ticks - timeline.crushTick()) / TICKS_PER_SECOND, linger, seconds, detail, fade);
            }
        }
    }
}
