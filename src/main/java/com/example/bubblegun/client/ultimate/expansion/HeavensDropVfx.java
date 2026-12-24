package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.HeavenShapes;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.UltimateConfig;
import com.example.bubblegun.ultimate.core.HeavenTimeline;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Heaven's Drop — the Fall of a Thousand Heavens, as this client draws it: the dome rising over the area, the
 * lights aligning into meteor cores, every meteor of every wave from its plan record (its warning on the ground
 * from the tick it appears, its fall, its landing, the hazard zone a large one leaves), then the divine meteor
 * forming in the dome's centre, falling on {@link HeavenTimeline#divineAt} (the server's own path) and crashing, and
 * the rain from the fading dome. The stages' particles and sounds come from
 * {@code vfx/projectile/ultimate/heavens_drop.json}; each meteor's fall and landing sounds are played here.
 */
@Environment(EnvType.CLIENT)
final class HeavensDropVfx extends AbilityVfx<HeavensDropVfx.Cast> {

    /** How far from the camera a cast is drawn, blocks: the dome hangs high and is seen from afar. */
    private static final double REACH = 220.0;
    /** The most meteors one cast keeps (every wave's). */
    private static final int MAX_METEORS = 256;
    /** A meteor's trail reaches back this share of its fall. */
    private static final double TRAIL_SHARE = 0.14;
    /** A landing is drawn for this long, ticks. */
    private static final int LANDING_TICKS = 60;
    /** The divine meteor's crash and the rain are drawn for this long past the residue, ticks. */
    private static final int AFTER_TICKS = 40;
    /** Trail particles from each falling meteor every this many ticks; warning particles every this many. */
    private static final int TRAIL_EVERY = 2;
    private static final int WARNING_EVERY = 8;
    /** Fall ticks assumed until the fall stage says. */
    private static final int DEFAULT_FALL_TICKS = 30;

    @Override
    Cast create(UltimateStagePayload payload, float now) {
        return new Cast(payload, now);
    }

    @Override
    double reach() {
        return REACH;
    }

    /** One meteor of a wave, from its plan record, with what has been played of it. */
    static final class Meteor {
        final Vec3d landing;
        final int size;
        final int spawnTick;
        final int impactTick;
        final double radius;
        final int variant;
        final long seed;
        final Vec3d start;
        boolean spawned;
        boolean landed;

        Meteor(float[] values, int at, double domeY, long seed) {
            this.landing = new Vec3d(values[at], values[at + 1], values[at + 2]);
            this.size = Math.max(HeavenShapes.SMALL, Math.min(HeavenShapes.SPECIAL, Math.round(values[at + 3])));
            this.spawnTick = Math.round(values[at + 4]);
            this.impactTick = Math.max(spawnTick + 1, Math.round(values[at + 5]));
            this.radius = Float.isFinite(values[at + 6]) ? Math.max(0.5, values[at + 6]) : 2.0;
            this.variant = Math.floorMod(Math.round(values[at + 7]), 4);
            this.seed = seed;
            double[] from = new double[3];
            HeavenShapes.meteorStart(domeY, landing.x, landing.z, variant, seed, from);
            this.start = new Vec3d(from[0], from[1], from[2]);
        }

        /** How far through its fall it is at a tick, 0..1. */
        double progress(double ticks) {
            return Math.max(0.0, Math.min(1.0, (ticks - spawnTick) / (impactTick - spawnTick)));
        }

        /** Where it is at a share of its fall. */
        Vec3d at(double share) {
            double[] out = new double[3];
            HeavenShapes.meteorAt(start.x, start.y, start.z, landing.x, landing.y, landing.z, variant, share, seed,
                    out);
            return new Vec3d(out[0], out[1], out[2]);
        }
    }

    /** One Heaven's Drop cast. */
    static final class Cast extends ExpansionCast {
        final Vec3d ground;
        HeavenTimeline timeline;
        double domeHeight;
        double domeRadius;
        double divineRadius;
        double blastRadius;
        final List<Meteor> meteors = new ArrayList<>();
        @Nullable
        Event impact;
        boolean divineLanded;

        Cast(UltimateStagePayload payload, float now) {
            super(payload, now, new PhaseClock(0, 1, 2, 3, 4));
            this.ground = new Vec3d(payload.x(), payload.y(), payload.z());
            UltimateConfig.Heaven config = UltimateConfig.get().heaven;
            this.timeline = new HeavenTimeline(Math.round(payload.a()), Math.round(payload.b()),
                    Math.round(payload.c()), Math.round(payload.d()), Math.round(payload.e()), DEFAULT_FALL_TICKS);
            this.domeHeight = config.domeHeight;
            this.domeRadius = config.domeRadius;
            this.blastRadius = config.divineRadius;
            this.divineRadius = HeavenTimeline.divineRadius(blastRadius);
            retime();
        }

        private void retime() {
            int residue = (int) Math.round(UltimateConfig.get().heaven.residueSeconds * TICKS_PER_SECOND);
            int fade = timeline.divineImpactTick() + residue / 2;
            int end = timeline.divineImpactTick() + residue + AFTER_TICKS;
            clock = new PhaseClock(timeline.alignTick(), timeline.waveTick(0), timeline.divineImpactTick(), fade, end);
        }

        @Override
        void onStage(Event event, float now) {
            switch (event.stage()) {
                case HEAVEN_DOME -> {
                    // The dome's height rides in the direction (0, height, 0); its radius in the value.
                    if (event.direction().y > 1.0) {
                        domeHeight = event.direction().y;
                    }
                    if (event.value() > 1.0f) {
                        domeRadius = event.value();
                    }
                }
                case HEAVEN_DIVINE_FORM -> {
                    if (event.value() > 0.1f) {
                        divineRadius = event.value();
                    }
                }
                case HEAVEN_DIVINE_FALL -> {
                    int fall = Math.max(1, Math.round(event.value() * (float) TICKS_PER_SECOND));
                    timeline = new HeavenTimeline(timeline.domeTicks(), timeline.alignTicks(), timeline.waves(),
                            timeline.waveTicks(), timeline.formTicks(), fall);
                    retime();
                }
                case HEAVEN_DIVINE_IMPACT -> {
                    impact = event;
                    if (event.value() > 0.5f) {
                        blastRadius = event.value();
                    }
                }
                case SETTLE -> clock = clock.withFade((int) Math.round(tickOf(event)));
                default -> {
                }
            }
        }

        @Override
        void onPlan(UltimatePlanPayload payload, float now) {
            if (payload.channel() != UltimatePlanPayload.CHANNEL_METEORS) {
                return;
            }
            float[] values = payload.values();
            int fields = UltimatePlanPayload.METEOR_FIELDS;
            for (int at = 0; at + fields <= values.length && meteors.size() < MAX_METEORS; at += fields) {
                meteors.add(new Meteor(values, at, domeCentre().y, seed * 31L + meteors.size()));
            }
        }

        Vec3d domeCentre() {
            return ground.add(0.0, domeHeight, 0.0);
        }

        /** Where the divine meteor is at a tick (the server's path). */
        Vec3d divineAt(double ticks) {
            Point at = timeline.divineAt(new Point(ground.x, ground.y, ground.z), domeHeight, divineRadius, ticks);
            return new Vec3d(at.x(), at.y(), at.z());
        }

        @Override
        Vec3d centre() {
            return ground.add(0.0, domeHeight * 0.5, 0.0);
        }

        @Override
        float pose(double ticks) {
            if (ticks < timeline.waveTick(0) + 6) {
                return raised(ticks, timeline.waveTick(0) + 6);
            }
            double form = timeline.divineFormTick();
            return raised(ticks - form, timeline.divineFallTick() + 6 - form);
        }

        @Override
        void tick(MinecraftClient client, float now, ExpansionDetail detail) {
            double ticks = ticks(now);
            long tick = (long) ticks;
            Vec3d dome = domeCentre();
            if (ticks >= timeline.alignTick() && ticks < timeline.waveTick(0) && tick % 3 == 0) {
                double angle = UltimateShapes.noise(seed + tick, 1) * Math.PI * 2.0;
                double reach = domeRadius * 0.6 * UltimateShapes.noise(seed + tick, 2);
                ExpansionFx.spawn("heaven/align_light", dome.add(Math.cos(angle) * reach, -1.0,
                        Math.sin(angle) * reach), 1.0f, detail);
            }
            for (Meteor meteor : meteors) {
                if (!meteor.spawned && ticks >= meteor.spawnTick) {
                    meteor.spawned = true;
                    if (meteor.size >= HeavenShapes.LARGE) {
                        ExpansionFx.sound("heavens_drop.motion", meteor.start, 1.2f,
                                meteor.size == HeavenShapes.SPECIAL ? 0.8f : 1.0f);
                    }
                }
                if (meteor.spawned && !meteor.landed && ticks < meteor.impactTick) {
                    double share = meteor.progress(ticks);
                    if (tick % TRAIL_EVERY == 0 && (meteor.size > HeavenShapes.SMALL || detail.has(FxQuality.HIGH))) {
                        ExpansionFx.spawn("heaven/meteor_trail", meteor.at(share),
                                (float) HeavenShapes.meteorRadius(meteor.size, meteor.radius), detail);
                    }
                    if ((tick + meteor.seed) % WARNING_EVERY == 0) {
                        ExpansionFx.spawn("heaven/warning", meteor.landing.add(0.0, 0.1, 0.0),
                                (float) (meteor.radius / 3.0), detail);
                    }
                }
                if (!meteor.landed && ticks >= meteor.impactTick) {
                    meteor.landed = true;
                    land(meteor, detail);
                }
            }
            if (ticks >= timeline.divineFallTick() && ticks < timeline.divineImpactTick()
                    && tick % TRAIL_EVERY == 0) {
                ExpansionFx.spawn("heaven/divine_trail", divineAt(ticks).add(0.0, divineRadius, 0.0),
                        (float) (divineRadius / 3.0), detail);
            }
            if (!divineLanded && (impact != null || ticks >= timeline.divineImpactTick())) {
                divineLanded = true;
                ExpansionFx.shake(ground, 0.9f, 64.0f, 1.6f);
            }
        }

        private void land(Meteor meteor, ExpansionDetail detail) {
            String effect = switch (meteor.size) {
                case HeavenShapes.SMALL -> "heaven/impact_small";
                case HeavenShapes.MEDIUM -> "heaven/impact_medium";
                case HeavenShapes.LARGE -> "heaven/impact_large";
                default -> "heaven/impact_special";
            };
            ExpansionFx.spawn(effect, meteor.landing.add(0.0, 0.2, 0.0), (float) Math.max(0.6, meteor.radius / 3.0),
                    detail);
            ExpansionFx.sound("heavens_drop.impact", meteor.landing, 0.6f + 0.25f * meteor.size,
                    1.25f - 0.12f * meteor.size);
            if (meteor.size >= HeavenShapes.LARGE) {
                ExpansionFx.shake(meteor.landing, 0.25f + 0.1f * meteor.size, 24.0f, 0.5f);
            }
        }

        @Override
        void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade) {
            double ticks = ticks(now);
            double seconds = ticks / TICKS_PER_SECOND;
            Vec3d dome = domeCentre();
            double residue = UltimateConfig.get().heaven.residueSeconds;
            // The dome: up, gathered into the divine meteor, fading as the rain falls.
            double presence = 1.0;
            if (ticks >= timeline.divineFormTick()) {
                presence = 1.0 - 0.75 * timeline.formShare(ticks);
            }
            double afterImpact = (ticks - timeline.divineImpactTick()) / TICKS_PER_SECOND;
            if (afterImpact > 0.0) {
                presence = 0.25 * Math.max(0.0, 1.0 - afterImpact / Math.max(1.0, residue));
            }
            HeavenShapes.dome(writer, dome.x, dome.y, dome.z, domeRadius, timeline.domeShare(ticks),
                    presence * fade, seconds, detail, seed);
            if (ticks >= timeline.alignTick() && ticks < timeline.waveTick(0) + 20) {
                float out = (float) Math.max(0.0, Math.min(1.0, (timeline.waveTick(0) + 20 - ticks) / 20.0));
                HeavenShapes.align(writer, dome.x, dome.y, dome.z, domeRadius, timeline.alignShare(ticks), seconds,
                        detail, seed + 1, fade * out);
            }
            // The meteors: warning, fall, landing, hazard.
            UltimateConfig.Heaven config = UltimateConfig.get().heaven;
            double hazardTicks = config.hazardSeconds * TICKS_PER_SECOND;
            for (Meteor meteor : meteors) {
                if (ticks < meteor.spawnTick) {
                    continue;
                }
                if (ticks < meteor.impactTick) {
                    double share = meteor.progress(ticks);
                    HeavenShapes.warning(writer, meteor.landing.x, meteor.landing.y, meteor.landing.z,
                            meteor.radius, meteor.size, share, seconds, detail, fade);
                    Vec3d at = meteor.at(share);
                    Vec3d back = meteor.at(Math.max(0.0, share - TRAIL_SHARE));
                    HeavenShapes.meteor(writer, at.x, at.y, at.z, back.x, back.y, back.z,
                            HeavenShapes.meteorRadius(meteor.size, meteor.radius), meteor.size, meteor.variant,
                            seconds, detail, meteor.seed, fade);
                    continue;
                }
                double since = ticks - meteor.impactTick;
                if (since < LANDING_TICKS) {
                    HeavenShapes.landing(writer, meteor.landing.x, meteor.landing.y, meteor.landing.z,
                            meteor.radius, meteor.size, since / TICKS_PER_SECOND, seconds, detail, meteor.seed,
                            fade);
                }
                if (meteor.size >= HeavenShapes.LARGE && hazardTicks > 0.0 && since < hazardTicks) {
                    HeavenShapes.hazard(writer, meteor.landing.x, meteor.landing.y, meteor.landing.z,
                            config.hazardRadius, since / hazardTicks, seconds, detail, meteor.seed, fade);
                }
            }
            // The divine meteor: forming, falling, crashing.
            if (ticks >= timeline.divineFormTick() && ticks < timeline.divineFallTick()) {
                HeavenShapes.divine(writer, dome.x, dome.y, dome.z, divineRadius, timeline.formShare(ticks),
                        domeRadius, seconds, detail, seed + 2, fade);
            } else if (ticks >= timeline.divineFallTick() && ticks < timeline.divineImpactTick()) {
                Vec3d at = divineAt(ticks);
                HeavenShapes.divineTrail(writer, dome.x, dome.y, dome.z, at.x, at.y, at.z, divineRadius, seconds,
                        detail, seed + 3, fade);
                HeavenShapes.divine(writer, at.x, at.y, at.z, divineRadius, 1.0, domeRadius, seconds, detail,
                        seed + 2, fade);
                HeavenShapes.warning(writer, ground.x, ground.y, ground.z, blastRadius, HeavenShapes.SPECIAL,
                        timeline.fallShare(ticks), seconds, detail, fade);
            }
            if (afterImpact >= 0.0) {
                Vec3d at = impact != null ? impact.at() : ground;
                HeavenShapes.divineCrash(writer, at.x, ground.y, at.z, blastRadius, afterImpact, residue, seconds,
                        detail, seed + 4, fade);
                HeavenShapes.rain(writer, ground.x, ground.y, ground.z, domeRadius * 0.9, dome.y - 2.0,
                        afterImpact / Math.max(1.0, residue), seconds, detail, seed + 5, fade);
            }
        }
    }
}
