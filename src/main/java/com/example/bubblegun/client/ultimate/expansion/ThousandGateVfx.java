package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.GateShapes;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ThousandGatePlan;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Gate of a Thousand Bubbles — the Celestial Barrage, as this client draws it: every portal of the cast's
 * {@link ThousandGatePlan} (worked out here from the {@code CAST} numbers, the same plan the server fires from)
 * opening in its own style at its own tick, large ones first; the sigil under the target changing with each
 * pattern; the charge (every portal glowing, the final volley's formations gathering before the large portals);
 * the synchronized release; the judgment's many-coloured bursts; and the portals closing, small ones first. The
 * shots are real projectiles with their own looks; the stages' particles and sounds come from
 * {@code vfx/projectile/ultimate/thousand_gate.json}.
 */
@Environment(EnvType.CLIENT)
final class ThousandGateVfx extends AbilityVfx<ThousandGateVfx.Cast> {

    /** How far from the camera a cast is drawn, blocks. */
    private static final double REACH = 160.0;
    /** Portals close over this many ticks, a tick apart, small ones first. */
    private static final int CLOSE_TICKS = 12;
    /** The judgment's bursts: the first this many ticks after the release, then one every {@link #BLOOM_GAP}. */
    private static final int FIRST_BLOOM = 12;
    private static final int BLOOM_GAP = 3;
    private static final int BLOOMS = 9;
    /** Rings of slots drawn round each formation. */
    private static final int FORMATION_RINGS = 2;
    /** Charge particles from each portal every this many ticks. */
    private static final int CHARGE_EVERY = 4;
    /** Small portals sound as they open one in this many (large ones always do). */
    private static final int SMALL_SOUND_EVERY = 3;

    @Override
    Cast create(UltimateStagePayload payload, float now) {
        return new Cast(payload, now);
    }

    @Override
    double reach() {
        return REACH;
    }

    /** One Gate of a Thousand Bubbles cast. */
    static final class Cast extends ExpansionCast {
        final ThousandGatePlan plan;
        final double areaRadius;
        final Vec3d target;
        /** The last tick whose portal openings were played. */
        int openedUpTo = -1;
        boolean released;
        @Nullable
        Event ended;

        Cast(UltimateStagePayload payload, float now) {
            super(payload, now, new PhaseClock(0, 1, 2, 3, 4));
            Point eye = new Point(payload.x(), payload.y(), payload.z());
            Point aim = eye.add(new Point(payload.dirX(), payload.dirY(), payload.dirZ()));
            this.plan = ThousandGatePlan.plan(payload.index(), eye, ThousandGatePlan.yawToward(eye, aim), aim,
                    Math.round(payload.a()), Math.round(payload.b()), Math.round(payload.c()),
                    Math.round(payload.d()));
            this.areaRadius = Math.max(2.0, payload.e());
            this.target = new Vec3d(aim.x(), aim.y(), aim.z());
            int opened = ThousandGatePlan.FIRST_OPEN_TICK + ThousandGatePlan.OPENING_TICKS;
            int fade = plan.endTick() + plan.portals().size() + CLOSE_TICKS;
            this.clock = new PhaseClock(opened, plan.firstPatternTick(), plan.judgmentTick(), fade, fade + 60);
        }

        @Override
        void onStage(Event event, float now) {
            if (event.stage() == UltimateStage.END && ended == null) {
                ended = event;
            }
        }

        /** The tick the portals start closing: the judgment's end, or the end stage if it came first. */
        double closeTick() {
            double planned = plan.endTick();
            return ended == null ? planned : Math.min(planned, tickOf(ended));
        }

        /** How far open a portal is at a tick: opening on its own tick, closing in reverse order at the end. */
        double openShare(ThousandGatePlan.Portal portal, double ticks) {
            double open = portal.openShare(ticks);
            int order = plan.portals().size() - 1 - portal.index();
            double closing = (ticks - closeTick() - order) / CLOSE_TICKS;
            return closing > 0.0 ? Math.min(open, Math.max(0.0, 1.0 - closing)) : open;
        }

        /** How strongly the portals glow for the final volley at a tick. */
        double charge(double ticks) {
            ThousandGatePlan.Phase charge = plan.phase(ThousandGatePlan.Part.CHARGE);
            if (ticks < charge.startTick()) {
                return 0.0;
            }
            if (ticks < charge.endTick()) {
                return (ticks - charge.startTick()) / Math.max(1, charge.ticks());
            }
            return Math.max(0.0, 1.0 - (ticks - charge.endTick()) / 10.0);
        }

        @Override
        Vec3d centre() {
            Point eye = plan.eye();
            return new Vec3d((eye.x() + target.x) * 0.5, (eye.y() + target.y) * 0.5, (eye.z() + target.z) * 0.5);
        }

        @Override
        float pose(double ticks) {
            if (ticks < plan.firstPatternTick() + 6) {
                return raised(ticks, plan.firstPatternTick() + 6);
            }
            double charge = plan.chargeTick();
            return raised(ticks - charge, plan.judgmentTick() + 6 - charge);
        }

        @Override
        void tick(MinecraftClient client, float now, ExpansionDetail detail) {
            double ticks = ticks(now);
            int tick = (int) Math.floor(ticks);
            for (ThousandGatePlan.Portal portal : plan.portals()) {
                int open = portal.openTick();
                if (open > openedUpTo && open <= tick) {
                    Vec3d at = vec(portal.centre());
                    ExpansionFx.spawn("gate/portal_open", at, (float) (portal.radius() / 2.0),
                            vec(portal.facing()), detail);
                    if (portal.large() || portal.index() % SMALL_SOUND_EVERY == 0) {
                        ExpansionFx.sound("thousand_gate.formation", at, portal.large() ? 1.0f : 0.6f,
                                portal.large() ? 0.9f : 1.2f);
                    }
                }
            }
            openedUpTo = Math.max(openedUpTo, tick);
            double charge = charge(ticks);
            if (charge > 0.0 && ticks < plan.judgmentTick() && tick % CHARGE_EVERY == 0) {
                for (ThousandGatePlan.Portal portal : plan.portals()) {
                    if (portal.large() || detail.has(FxQuality.HIGH)) {
                        ExpansionFx.spawn("gate/portal_charge", vec(portal.centre()), (float) (portal.radius() / 2.0),
                                vec(portal.facing()), detail);
                    }
                }
            }
            if (!released && ticks >= plan.judgmentTick()) {
                released = true;
                ExpansionFx.shake(target, 0.45f, 40.0f, 0.8f);
            }
        }

        @Override
        void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade) {
            double ticks = ticks(now);
            double seconds = ticks / TICKS_PER_SECOND;
            double charge = charge(ticks);
            List<ThousandGatePlan.Portal> portals = plan.portals();
            for (ThousandGatePlan.Portal portal : portals) {
                double open = openShare(portal, ticks);
                if (open > 0.0) {
                    GateShapes.portal(writer, portal, open, charge, seconds, detail, fade);
                }
            }
            // The sigil under the target: opening with the portals, then each part's own.
            ThousandGatePlan.Phase phase = plan.phaseAt((int) Math.floor(ticks));
            if (ticks < plan.firstPatternTick()) {
                GateShapes.sigil(writer, target.x, target.y, target.z, areaRadius, ThousandGatePlan.Part.SINGLE,
                        ticks / plan.firstPatternTick(), seconds, detail, fade);
            } else if (phase != null) {
                GateShapes.sigil(writer, target.x, target.y, target.z, areaRadius, phase.part(), 1.0, seconds,
                        detail, fade);
            } else if (ticks < closeTick() + CLOSE_TICKS) {
                GateShapes.sigil(writer, target.x, target.y, target.z, areaRadius, ThousandGatePlan.Part.JUDGMENT,
                        1.0 - (ticks - plan.endTick()) / CLOSE_TICKS, seconds, detail, fade);
            }
            // The final volley's formations, gathering before the large portals.
            if (charge > 0.0 && ticks < plan.judgmentTick()) {
                for (int formation = 0; formation < plan.formations(); formation++) {
                    GateShapes.formation(writer, plan.largePortals().get(formation), plan.formationCentre(formation),
                            FORMATION_RINGS, charge, seconds, detail, fade);
                }
            }
            // The release and the judgment's bursts.
            double sinceRelease = (ticks - plan.judgmentTick()) / TICKS_PER_SECOND;
            if (sinceRelease >= 0.0) {
                for (ThousandGatePlan.Portal portal : portals) {
                    GateShapes.release(writer, portal, sinceRelease, detail, fade);
                }
                int blooms = detail.count(BLOOMS, 3);
                for (int bloom = 0; bloom < blooms; bloom++) {
                    double age = (ticks - plan.judgmentTick() - FIRST_BLOOM - bloom * BLOOM_GAP) / TICKS_PER_SECOND;
                    if (age < 0.0) {
                        continue;
                    }
                    double angle = UltimateShapes.noise(seed, bloom * 2) * Math.PI * 2.0;
                    double reach = areaRadius * 0.8 * Math.sqrt(UltimateShapes.noise(seed, bloom * 2 + 1));
                    GateShapes.bloom(writer, target.x + Math.cos(angle) * reach, target.y + 1.2
                                    + UltimateShapes.noise(seed, bloom + 40) * 2.0, target.z + Math.sin(angle) * reach,
                            age, target.y, detail, seed + bloom, fade);
                }
            }
        }
    }

    private static Vec3d vec(Point point) {
        return new Vec3d(point.x(), point.y(), point.z());
    }
}
