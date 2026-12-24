package com.example.bubblegun.client.ultimate;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.ultimate.expansion.ExpansionVfx;
import com.example.bubblegun.client.ultimate.logic.UltimateShapes;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.SpecialShapes;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxTint;
import com.example.bubblegun.client.vfx.game.ProjectileTrailRenderer;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxSubject;
import com.example.bubblegun.ranger.core.SpecialGeometry.Point;
import com.example.bubblegun.ultimate.core.ApocalypseTimeline;
import com.example.bubblegun.ultimate.core.SingularityTimeline;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.entity.CascadeBubbleEntity;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import com.example.bubblegun.ultimate.net.UltimateSwarmPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How the ultimates look and sound on the client. Every stage from the server plays its cues from the ability's
 * effects profile ({@code vfx/projectile/ultimate/<id>.json}: particles and sounds), and this class draws what is
 * built in code on top: the meteor's layered shell, core, orbiting bubbles, cracks and light bands, its trail,
 * pressure waves and shadow; the target mark and the caster's soap glyphs; the main blast's flash, shock rings,
 * sphere of force and flying shell fragments; the cascade bubbles' shells and cores; the final swarm's flights; and
 * the singularity's dark heart, accretion rings, spiralling streams, discharges, ground lines, collapse and
 * eruption. Between stages it works everything out from the cast's timings, the same ones the server runs. The
 * expansion's four ultimates are forwarded to {@link ExpansionVfx}, which stages them with their own classes.
 *
 * <p>Detail follows the effects quality (Low keeps every stage readable with fewer pieces; Ultra draws every layer).
 */
@Environment(EnvType.CLIENT)
public final class UltimateVfx implements FxGeometry {

    private static final UltimateVfx INSTANCE = new UltimateVfx();
    private static final float TICK = 1.0f / 20.0f;
    /** After the end, everything fades for this long, seconds. */
    private static final float LINGER = 2.5f;
    /** The longest any cast is kept, seconds (a lost end message cannot leak it). */
    private static final float LONGEST = 60.0f;
    /**
     * The effects clock follows the world's time, which the server corrects now and then, sometimes a few ticks
     * back: only a clock this far behind a cast's start (a new world, a rejoin) lets it go.
     */
    private static final float CLOCK_SLACK = 2.0f;
    /** The most casts staged at once. */
    private static final int MAX_CASTS = 12;
    private static final int MAX_SWARMS = 96;
    /** The meteor's own particles are seen from this many times the usual effects range. */
    private static final float FAR = 2.0f;

    private static final Identifier METEOR_SHED = BubbleFX.id("ultimate/apocalypse/meteor_shed");
    private static final Identifier METEOR_WAKE = BubbleFX.id("ultimate/apocalypse/meteor_wake");
    /** The three looks of the large cascade bubbles: rainbow, gold-pink prism and turquoise tide. */
    private static final String[] LARGE_LOOKS = {"", "_prism", "_tide"};
    private static final Identifier[] LARGE_FLIGHT = {BubbleFX.id("ultimate/cascade/large_flight"),
            BubbleFX.id("ultimate/cascade/large_flight_prism"), BubbleFX.id("ultimate/cascade/large_flight_tide")};
    private static final Identifier SMALL_FLIGHT = BubbleFX.id("ultimate/cascade/small_flight");
    private static final Identifier BLOOM_FLIGHT = BubbleFX.id("ultimate/cascade/bloom_flight");
    private static final Identifier INFLOW = BubbleFX.id("ultimate/singularity/inflow");
    private static final Identifier GROUND_LINE = BubbleFX.id("ultimate/singularity/ground_line");

    private final Map<Integer, Cast> casts = new LinkedHashMap<>();
    private final List<CascadeBubbleEntity> bubbles = new ArrayList<>();
    private final List<Swarm> swarms = new ArrayList<>();
    private int ticks;

    /** One moment of a cast. */
    private record Event(UltimateStage stage, Vec3d at, Vec3d direction, int index, float value, float time) {
    }

    /** A burst of the final swarm: tiny bubbles flying to their landing spots. */
    private static final class Swarm {
        final UltimateKind kind;
        final Vec3d from;
        final float[] landing;
        final float begun;
        final float flight;
        final long seed;
        boolean landed;

        Swarm(UltimateKind kind, Vec3d from, float[] landing, float begun, float flight, long seed) {
            this.kind = kind;
            this.from = from;
            this.landing = landing;
            this.begun = begun;
            this.flight = flight;
            this.seed = seed;
        }
    }

    /** One cast being staged. */
    private static final class Cast {
        final int id;
        final UltimateKind kind;
        final int casterId;
        final Vec3d target;
        final Vec3d away;
        final float begun;
        final long seed;
        @Nullable
        final ApocalypseTimeline apocalypse;
        @Nullable
        final SingularityTimeline singularity;
        final Vec3d start;
        final List<Event> events = new ArrayList<>();
        float endedAt = -1.0f;
        float settledAt = -1.0f;
        float impactAt = -1.0f;

        Cast(UltimateStagePayload payload, float now) {
            this.id = payload.cast();
            this.kind = payload.ultimateKind();
            this.casterId = payload.caster();
            this.target = new Vec3d(payload.x(), payload.y(), payload.z());
            this.away = new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ());
            this.begun = now;
            this.seed = payload.cast() * 0x5DEECE66DL + 11L;
            if (kind == UltimateKind.BUBBLE_APOCALYPSE) {
                this.apocalypse = new ApocalypseTimeline(Math.round(payload.a()), Math.round(payload.b()),
                        Math.round(payload.c()), payload.d(), payload.e());
                this.singularity = null;
                Point from = apocalypse.start(point(target), away.x, away.z);
                this.start = new Vec3d(from.x(), from.y(), from.z());
            } else {
                this.apocalypse = null;
                this.singularity = new SingularityTimeline(Math.round(payload.a()), Math.round(payload.b()),
                        Math.round(payload.c()), Math.round(payload.d()), payload.e());
                this.start = target;
            }
        }

        /** Ticks since the cast at {@code now} (never less than 0: the clock may step back a little). */
        double ticks(float now) {
            return Math.max(0.0, (now - begun) * 20.0);
        }

        @Nullable
        Event first(UltimateStage stage) {
            for (Event event : events) {
                if (event.stage == stage) {
                    return event;
                }
            }
            return null;
        }
    }

    private UltimateVfx() {
    }

    /** The one instance. */
    public static UltimateVfx get() {
        return INSTANCE;
    }

    /** Hooks it into the effects engine and the game. Call once from the client entrypoint. */
    public static void register() {
        FxRenderer.addGeometry(INSTANCE);
        WorldRenderEvents.START.register(context -> INSTANCE.frame());
        ClientTickEvents.END_CLIENT_TICK.register(client -> INSTANCE.tick(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof CascadeBubbleEntity bubble) {
                INSTANCE.track(bubble);
            }
        });
        VfxDirector.get().setVolumeScale(profile -> INSTANCE.isOwn(profile)
                ? UltimateClientConfig.get().loudness() : 1.0);
        ExpansionVfx.register();
    }

    // --------------------------------------------------------------------------------------------- Messages.

    /** A stage from the server. */
    public void onStage(MinecraftClient client, UltimateStagePayload payload) {
        UltimateKind kind = payload.ultimateKind();
        UltimateStage stage = payload.ultimateStage();
        if (kind == null || stage == null || client.world == null) {
            return;
        }
        if (ExpansionVfx.handles(kind)) {
            // The expansion's four have timelines and looks of their own.
            ExpansionVfx.get().onStage(client, payload);
            return;
        }
        float now = VfxDirector.get().now();
        Cast cast = casts.get(payload.cast());
        if (stage == UltimateStage.CAST) {
            if (casts.size() >= MAX_CASTS) {
                Iterator<Integer> oldest = casts.keySet().iterator();
                oldest.next();
                oldest.remove();
            }
            cast = new Cast(payload, now);
            casts.put(cast.id, cast);
            UltimateCutscene.get().onCast(client, cast.id, cast.kind, cast.casterId, cast.target, cast.apocalypse);
        }
        if (cast == null) {
            // It began before this client could see it: its stages are left out.
            return;
        }
        Vec3d at = new Vec3d(payload.x(), payload.y(), payload.z());
        Vec3d direction = new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ());
        cast.events.add(new Event(stage, at, direction, payload.index(), payload.value(), now));
        switch (stage) {
            case IMPACT -> {
                cast.impactAt = now;
                shake(at, 0.9f, 60.0f, 1.6f);
            }
            case APPROACH -> shake(at, 0.25f, 50.0f, 0.9f);
            case FALL -> shake(at, 0.12f, 80.0f, cast.apocalypse == null ? 1.0f
                    : cast.apocalypse.fallTicks() * TICK);
            case SHATTER_HIT -> shake(at, 0.3f, 18.0f, 0.4f);
            case COLLAPSE -> shake(at, 0.35f, 28.0f, 0.6f);
            case ERUPTION -> shake(at, 0.75f, 40.0f, 1.0f);
            case SETTLE, RESIDUE -> cast.settledAt = now;
            case END -> cast.endedAt = now;
            default -> {
            }
        }
        Entity caster = client.world.getEntityById(cast.casterId);
        if (stage == UltimateStage.END) {
            UltimateCutscene.get().onEnd(cast.id);
        }
        play(cast.kind, stage, at, direction, payload.value(), caster);
    }

    /** A burst of the final swarm from the server. */
    public void onSwarm(MinecraftClient client, UltimateSwarmPayload payload) {
        UltimateKind kind = UltimateKind.byIndex(payload.kind());
        if (kind == null || client.world == null || payload.count() == 0) {
            return;
        }
        if (swarms.size() >= MAX_SWARMS) {
            swarms.remove(0);
        }
        swarms.add(new Swarm(kind, new Vec3d(payload.x(), payload.y(), payload.z()), payload.landing(),
                VfxDirector.get().now(), Math.max(1, payload.ticks()) * TICK, payload.seed()));
    }

    /** Plays a stage's particles and sounds from its profile. */
    private void play(UltimateKind kind, UltimateStage stage, Vec3d at, Vec3d direction, float value,
                      @Nullable Entity caster) {
        VfxProfile profile = profile(kind);
        String key = stage.key();
        if (profile.stage(key).isEmpty()) {
            return;
        }
        float power = stage == UltimateStage.IMPACT || stage == UltimateStage.ERUPTION ? 2.0f : 1.0f;
        VfxSubject subject = new VfxSubject(null, at, null, null, direction, Math.max(1.0f, value), power,
                PerformanceManager.Priority.SPECIAL, caster, null);
        VfxDirector.get().startStage(profile, key, subject);
    }

    private void track(CascadeBubbleEntity bubble) {
        bubbles.add(bubble);
        VfxProfile profile = VfxDirector.get().profile(bubble.tier() == 1
                ? "ultimate/cascade_large" + LARGE_LOOKS[bubble.variant() % LARGE_LOOKS.length]
                : "ultimate/cascade_small");
        if (profile.trail() != null && !profile.trail().layers().isEmpty()) {
            ProjectileTrailRenderer.get().start(bubble, profile, Math.max(0.6f, bubble.size() * 0.6f),
                    PerformanceManager.Priority.SPECIAL);
        }
    }

    private static void shake(Vec3d at, float strength, float radius, float seconds) {
        float camera = UltimateClientConfig.get().camera();
        if (camera > 0.0f) {
            BubbleFX.shake(at, strength * camera, radius, seconds);
        }
    }

    // ------------------------------------------------------------------------------------------------ Ticks.

    /** Lets go of what has faded. Called at the start of every frame. */
    private void frame() {
        float now = VfxDirector.get().now();
        Iterator<Cast> iterator = casts.values().iterator();
        while (iterator.hasNext()) {
            Cast cast = iterator.next();
            if ((cast.endedAt >= 0.0f && now - cast.endedAt > LINGER) || now - cast.begun > LONGEST
                    || now < cast.begun - CLOCK_SLACK) {
                iterator.remove();
            }
        }
        bubbles.removeIf(Entity::isRemoved);
        swarms.removeIf(swarm -> now - swarm.begun > swarm.flight + 0.6f || now < swarm.begun - CLOCK_SLACK);
    }

    /** Particles that follow moving things, a few times a second. */
    private void tick(MinecraftClient client) {
        if (client.world == null || client.isPaused()) {
            return;
        }
        ticks++;
        float now = VfxDirector.get().now();
        FxQuality quality = FxEngine.get().settings().quality();
        UltimateHandEffects.tick(client, now, quality);
        for (Cast cast : casts.values()) {
            if (cast.endedAt >= 0.0f) {
                continue;
            }
            double age = cast.ticks(now);
            if (cast.apocalypse != null) {
                meteorParticles(cast, cast.apocalypse, age, quality);
            } else if (cast.singularity != null) {
                singularityParticles(cast, cast.singularity, age, quality);
            }
        }
        if (ticks % 3 == 0) {
            for (CascadeBubbleEntity bubble : bubbles) {
                if (!bubble.isRemoved()) {
                    BubbleFX.spawn(bubble.tier() == 1 ? LARGE_FLIGHT[bubble.variant() % LARGE_FLIGHT.length]
                                    : SMALL_FLIGHT, bubble.getPos(),
                            FxParams.DEFAULT.withScale(bubble.size() * 0.6f).withTint(variantColor(bubble.kind(),
                                    bubble.variant())));
                }
            }
        }
        for (Swarm swarm : swarms) {
            if (!swarm.landed && now - swarm.begun >= swarm.flight) {
                swarm.landed = true;
                VfxProfile profile = profile(swarm.kind);
                for (int index = 0; index + 2 < swarm.landing.length; index += 3) {
                    Vec3d at = new Vec3d(swarm.landing[index], swarm.landing[index + 1] + 0.2,
                            swarm.landing[index + 2]);
                    if (!profile.stage(UltimateStage.BLOOM_HIT.key()).isEmpty()) {
                        VfxDirector.get().startStage(profile, UltimateStage.BLOOM_HIT.key(),
                                VfxSubject.at(at, new Vec3d(0.0, 1.0, 0.0), 1.0f,
                                        PerformanceManager.Priority.NEARBY));
                    }
                }
            } else if (!swarm.landed && quality.ordinal() >= FxQuality.HIGH.ordinal() && ticks % 2 == 0) {
                float share = (now - swarm.begun) / swarm.flight;
                for (int index = 0; index + 2 < swarm.landing.length; index += 6) {
                    Vec3d at = swarmPoint(swarm, index, share);
                    BubbleFX.spawn(BLOOM_FLIGHT, at, FxParams.DEFAULT.withScale(0.5f));
                }
            }
        }
    }

    private void meteorParticles(Cast cast, ApocalypseTimeline timeline, double age, FxQuality quality) {
        if (age < timeline.formTick() || age > timeline.impactTick()) {
            return;
        }
        Vec3d centre = meteorAt(cast, timeline, age);
        double radius = timeline.radius() * meteorGrowth(timeline, age);
        int every = quality == FxQuality.LOW ? 4 : 2;
        if (ticks % every == 0) {
            for (int index = 0; index < (quality.ordinal() >= FxQuality.HIGH.ordinal() ? 3 : 1); index++) {
                double theta = UltimateShapes.noise(cast.seed + ticks, index) * Math.PI * 2.0;
                double phi = Math.acos(UltimateShapes.noise(cast.seed + ticks, index + 5) * 2.0 - 1.0);
                Vec3d on = centre.add(Math.sin(phi) * Math.cos(theta) * radius, Math.cos(phi) * radius,
                        Math.sin(phi) * Math.sin(theta) * radius);
                FxEngine.get().spawn(METEOR_SHED, on, FxParams.DEFAULT.withScale((float) Math.max(1.0, radius / 4.0)),
                        FAR);
            }
        }
        if (age >= timeline.fallTick() && ticks % (every * 2) == 0) {
            Vec3d fall = point(timeline.landing(point(cast.target))).subtract(cast.start).normalize();
            FxEngine.get().spawn(METEOR_WAKE, centre.subtract(fall.multiply(radius * 1.1)),
                    FxParams.DEFAULT.withScale((float) (radius / 3.0)).withDirection((float) -fall.x,
                            (float) -fall.y, (float) -fall.z), FAR);
        }
    }

    private void singularityParticles(Cast cast, SingularityTimeline timeline, double age, FxQuality quality) {
        if (age < timeline.growTick() || age >= timeline.eruptionTick()) {
            return;
        }
        double pullRadius = Math.max(6.0, timeline.radius() * 3.2);
        Event pull = cast.first(UltimateStage.PULL);
        if (pull != null) {
            pullRadius = Math.max(pullRadius, pull.value);
        }
        int count = switch (quality) {
            case LOW -> 1;
            case MEDIUM -> 2;
            case HIGH -> 3;
            case ULTRA -> 5;
        };
        double strength = timeline.pullAt(age);
        for (int index = 0; index < Math.max(1, (int) Math.round(count * (0.5 + strength))); index++) {
            double theta = UltimateShapes.noise(cast.seed + ticks, index * 2) * Math.PI * 2.0;
            double phi = Math.acos(UltimateShapes.noise(cast.seed + ticks, index * 2 + 1) * 1.6 - 0.8);
            double reach = pullRadius * (0.55 + 0.45 * UltimateShapes.noise(cast.seed + ticks, index + 40));
            Vec3d at = cast.target.add(Math.sin(phi) * Math.cos(theta) * reach, Math.cos(phi) * reach * 0.6,
                    Math.sin(phi) * Math.sin(theta) * reach);
            Vec3d in = cast.target.subtract(at).normalize();
            BubbleFX.spawn(INFLOW, at, FxParams.DEFAULT.withDirection((float) in.x, (float) in.y, (float) in.z)
                    .withStrength((float) (0.6 + strength)));
        }
        if (ticks % 4 == 0 && age >= timeline.pullTick()) {
            for (int line = 0; line < count + 1; line++) {
                double theta = UltimateShapes.noise(cast.seed + ticks * 7L, line) * Math.PI * 2.0;
                double hover = cast.target.y - groundY(cast);
                Vec3d at = new Vec3d(cast.target.x + Math.cos(theta) * pullRadius * 0.8, cast.target.y - hover + 0.1,
                        cast.target.z + Math.sin(theta) * pullRadius * 0.8);
                BubbleFX.spawn(GROUND_LINE, at, FxParams.DEFAULT.withDirection((float) -Math.cos(theta), 0.0f,
                        (float) -Math.sin(theta)));
            }
        }
    }

    /**
     * How far an entity has its arm raised to cast, 0 to 1: up while it gathers power (and, for the singularity,
     * while it holds it), lowered again once the meteor falls or the singularity erupts.
     */
    public float castingPose(int entityId, float now) {
        float best = ExpansionVfx.get().castingPose(entityId, now);
        for (Cast cast : casts.values()) {
            if (cast.casterId != entityId || cast.endedAt >= 0.0f) {
                continue;
            }
            double age = cast.ticks(now);
            double end = cast.apocalypse != null ? cast.apocalypse.fallTick() + 6
                    : cast.singularity != null ? cast.singularity.eruptionTick() + 4 : 0;
            double rise = Math.min(1.0, age / 6.0);
            double lower = Math.min(1.0, Math.max(0.0, (end - age) / 6.0));
            best = Math.max(best, (float) Math.min(rise, lower));
        }
        return best;
    }

    /** Clears everything (leaving the world). */
    public void clear() {
        UltimateHandEffects.clear();
        casts.clear();
        bubbles.clear();
        swarms.clear();
    }

    /** Casts staged now (for statistics). */
    public int count() {
        return casts.size();
    }

    // -------------------------------------------------------------------------------------------- Drawing.

    @Override
    public boolean hasGeometry() {
        return !casts.isEmpty() || !bubbles.isEmpty() || !swarms.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        float now = VfxDirector.get().now();
        FxQuality quality = FxEngine.get().settings().quality();
        for (Cast cast : casts.values()) {
            float fade = cast.endedAt < 0.0f ? 1.0f : Math.max(0.0f, 1.0f - (now - cast.endedAt) / LINGER);
            if (cast.apocalypse != null) {
                apocalypse(writer, cast, cast.apocalypse, now, fade, quality);
            } else if (cast.singularity != null) {
                singularity(writer, cast, cast.singularity, now, fade, quality);
            }
            cascadeEvents(writer, cast, now, fade, quality);
        }
        for (CascadeBubbleEntity bubble : bubbles) {
            if (!bubble.isRemoved()) {
                cascadeBubble(writer, bubble, now, quality);
            }
        }
        for (Swarm swarm : swarms) {
            swarm(writer, swarm, now);
        }
        aimMarker(writer, now);
    }

    /** The aiming marker while the cast key is held: where it will land and how far it reaches. */
    private void aimMarker(FxGeometry.Writer writer, float now) {
        Vec3d aim = UltimateInput.aimPoint();
        UltimateKind kind = UltimateClientState.kind();
        if (aim == null || kind == null) {
            return;
        }
        boolean reachable = UltimateInput.aimReachable();
        int color = reachable ? UltimateSelectScreen.colorOf(kind) : 0xFFFF5A5A;
        double radius = Math.max(2.0, UltimateClientState.radius());
        UltimateShapes.groundMark(writer, aim.x, aim.y, aim.z, radius, 1.0f, now * 0.6, color,
                reachable ? 0xFFFFE6A0 : 0xFFFF9A9A, 0.7f);
        SpecialShapes.beam(writer, aim.x, aim.y, aim.z, aim.x, aim.y + 6.0, aim.z, 0.12f,
                SpecialShapes.fade(color, 0.7f));
    }

    private void apocalypse(FxGeometry.Writer writer, Cast cast, ApocalypseTimeline timeline, float now, float fade,
                            FxQuality quality) {
        VfxProfile profile = profile(cast.kind);
        int shell = color(profile, "shell", 0xFF6FE6FF);
        int rim = color(profile, "rim", 0xFFC79BFF);
        int glow = color(profile, "glow", 0xFFFFE6A0);
        int accent = color(profile, "accent", 0xFFFF86D8);
        int core = color(profile, "core", 0xFFFFFFFF);
        double age = cast.ticks(now);
        double seconds = age * TICK;
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        // The caster gathering power: glyphs at their feet, rings and orbiting bubbles round them.
        MinecraftClient client = MinecraftClient.getInstance();
        Entity caster = client.world == null ? null : client.world.getEntityById(cast.casterId);
        if (caster != null && age < timeline.fallTick() + 20) {
            float gather = (float) Math.min(1.0, age / Math.max(1.0, timeline.prepareTicks()));
            float out = (float) Math.max(0.0, Math.min(1.0, (timeline.fallTick() + 20 - age) / 20.0)) * fade;
            Vec3d feet = caster.getPos();
            UltimateShapes.groundMark(writer, feet.x, feet.y, feet.z, 3.2, gather, seconds * 0.8, shell, glow, out);
            for (int ring = 0; ring < 3; ring++) {
                SpecialShapes.ring(writer, feet.x, feet.y + 0.4 + ring * 0.6, feet.z, 0.0, 1.0, 0.0,
                        1.1 + ring * 0.25, 0.04f, SpecialShapes.fade(ring == 1 ? accent : shell, 0.8f * out),
                        seconds * (ring % 2 == 0 ? 2.0 : -2.6), gather);
            }
            UltimateShapes.orbiters(writer, feet.x, feet.y + 1.1, feet.z, 1.7, quality == FxQuality.LOW ? 5 : 10,
                    seconds * 1.4, 0.35, cast.seed, out * gather);
            if (age < timeline.prepareTicks()) {
                UltimateShapes.spiral(writer, feet.x, feet.y + 1.0, feet.z, 6.0, quality == FxQuality.LOW ? 2 : 4,
                        6, seconds * 0.6, 0.3, cast.seed + 3, out);
            }
        }
        // The mark over the target.
        Event mark = cast.first(UltimateStage.MARK);
        if (mark != null && (cast.impactAt < 0.0f || now - cast.impactAt < 0.4f)) {
            float grow = Math.min(1.0f, (now - mark.time) / 0.8f);
            float flicker = 0.75f + 0.25f * (float) Math.sin(seconds * 9.0);
            UltimateShapes.groundMark(writer, cast.target.x, cast.target.y, cast.target.z, mark.value, grow,
                    seconds * 0.5, shell, accent, fade * flicker);
        }
        if (age < timeline.formTick()) {
            return;
        }
        boolean landed = age >= timeline.impactTick();
        // The meteor.
        if (!landed || age < timeline.impactTick() + 3) {
            Vec3d centre = meteorAt(cast, timeline, age);
            double radius = timeline.radius() * meteorGrowth(timeline, age);
            double spin = seconds * 0.9;
            float instability = (float) Math.min(1.0, 0.15 + Math.max(0.0, age - timeline.fallTick())
                    / Math.max(1.0, timeline.fallTicks()) * 0.85);
            float squash = 1.0f;
            double toImpact = timeline.impactTick() - age;
            if (toImpact < 4.0) {
                squash = (float) (0.62 + 0.38 * Math.max(0.0, toImpact) / 4.0);
            }
            UltimateShapes.shell(writer, centre.x, centre.y, centre.z, radius, spin, seconds, instability, squash,
                    new int[]{shell, rim, glow, accent}, cast.seed, fade);
            UltimateShapes.core(writer, centre.x, centre.y, centre.z, radius * 0.3, seconds, core, accent,
                    cast.seed, fade);
            UltimateShapes.orbiters(writer, centre.x, centre.y, centre.z, radius * 1.45,
                    quality.ordinal() >= FxQuality.HIGH.ordinal() ? 18 : 9, seconds * 0.8, radius * 0.16,
                    cast.seed + 5, fade);
            if (age >= timeline.fallTick()) {
                fallLook(writer, cast, timeline, centre, radius, age, seconds, shell, accent, glow, fade, quality);
            } else {
                // Forming: streams of energy converging on it.
                float form = (float) timeline.formShare(age - timeline.formTick());
                SpecialShapes.converging(writer, centre.x, centre.y, centre.z, radius * 2.4, 1.0 - form * 0.6,
                        quality == FxQuality.LOW ? 10 : 22, cast.seed + (long) (seconds * 4), 0.12f,
                        SpecialShapes.fade(glow, 0.7f * fade));
            }
        }
        if (cast.impactAt >= 0.0f) {
            blast(writer, cast, timeline, now - cast.impactAt, shell, rim, glow, accent, fade, quality);
        }
        Event settle = cast.first(UltimateStage.SETTLE);
        if (settle != null) {
            float since = now - settle.time;
            float residue = Math.max(0.0f, 1.0f - since / 8.0f) * fade;
            SpecialShapes.orb(writer, cast.target.x, cast.target.y + 0.6, cast.target.z, 1.8f,
                    SpecialShapes.fade(shell, 0.35f * residue));
            UltimateShapes.orbiters(writer, cast.target.x, cast.target.y + 1.0 + since * 0.4, cast.target.z, 3.0,
                    8, since * 0.5, 0.5, cast.seed + 9, residue);
        }
        Event spill = cast.first(UltimateStage.SPILL);
        if (spill != null) {
            float since = now - spill.time;
            if (since < 2.0f) {
                UltimateShapes.shockRing(writer, cast.target.x, cast.target.y + 0.08, cast.target.z,
                        spill.value * Math.min(1.0f, since / 1.6f), since / 2.0f, 0.35f,
                        SpecialShapes.fade(shell, 0.6f * fade), seconds);
            }
        }
    }

    /** The falling meteor's trail, pressure waves, shadow and the ground's reaction. */
    private void fallLook(FxGeometry.Writer writer, Cast cast, ApocalypseTimeline timeline, Vec3d centre,
                          double radius, double age, double seconds, int shell, int accent, int glow, float fade,
                          FxQuality quality) {
        Vec3d landing = point(timeline.landing(point(cast.target)));
        Vec3d fall = landing.subtract(cast.start).normalize();
        double share = timeline.fallShare(age - timeline.fallTick());
        if (writer.accepts(FxEffect.Material.ADDITIVE)) {
            // A long glowing tail streaming back along its path.
            Vec3d tail = centre.subtract(fall.multiply(radius * (3.0 + 4.0 * share)));
            writer.segment(centre.x, centre.y, centre.z, (float) (radius * 1.7), SpecialShapes.fade(shell,
                    0.4f * fade), tail.x, tail.y, tail.z, (float) (radius * 0.2), SpecialShapes.fade(accent, 0.0f),
                    FxEffect.Material.ADDITIVE, 1.0f);
        }
        if (writer.accepts(FxEffect.Material.EMISSIVE)) {
            Vec3d tail = centre.subtract(fall.multiply(radius * (2.2 + 3.0 * share)));
            writer.segment(centre.x, centre.y, centre.z, (float) (radius * 0.6), SpecialShapes.fade(glow,
                    0.7f * fade), tail.x, tail.y, tail.z, 0.1f, SpecialShapes.fade(glow, 0.0f),
                    FxEffect.Material.EMISSIVE, UltimateShapes.GLOW);
            // Pressure waves pushed ahead of it: rings square to its path, swelling and falling behind.
            int waves = quality == FxQuality.LOW ? 2 : 4;
            for (int wave = 0; wave < waves; wave++) {
                double phase = (seconds * 2.2 + wave / (double) waves) % 1.0;
                Vec3d at = centre.add(fall.multiply(radius * (0.9 - phase * 1.8)));
                SpecialShapes.ring(writer, at.x, at.y, at.z, fall.x, fall.y, fall.z, radius * (1.05 + phase * 0.7),
                        (float) (radius * 0.04), SpecialShapes.fade(accent, (float) (1.0 - phase) * 0.6f * fade),
                        seconds, 1.0);
            }
        }
        // Its shadow on the ground, darker and wider as it comes.
        if (writer.accepts(FxEffect.Material.TRANSLUCENT)) {
            writer.glow(cast.target.x, cast.target.y + 0.05, cast.target.z, (float) (radius * (1.2 + 1.6 * share)),
                    SpecialShapes.fade(0xFF100A20, (float) (0.15 + 0.55 * share) * fade),
                    FxEffect.Material.TRANSLUCENT, 0.0f);
        }
        if (age >= timeline.approachTick()) {
            double since = age - timeline.approachTick();
            float lit = (float) Math.min(1.0, since / ApocalypseTimeline.APPROACH_LEAD);
            if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                writer.glow(cast.target.x, cast.target.y + 0.1, cast.target.z, (float) (radius * 2.2 * lit),
                        SpecialShapes.fade(glow, 0.45f * lit * fade), FxEffect.Material.EMISSIVE, 1.2f);
            }
            for (int wave = 0; wave < 3; wave++) {
                double phase = ((since * TICK) * 2.5 + wave / 3.0) % 1.0;
                UltimateShapes.shockRing(writer, cast.target.x, cast.target.y + 0.1, cast.target.z,
                        2.0 + phase * radius * 1.6, (float) phase, 0.25f, SpecialShapes.fade(accent, fade), seconds);
            }
        }
    }

    /** The main blast, layer by layer, {@code since} seconds after it. */
    private void blast(FxGeometry.Writer writer, Cast cast, ApocalypseTimeline timeline, float since, int shell,
                       int rim, int glow, int accent, float fade, FxQuality quality) {
        Vec3d at = cast.target;
        double radius = timeline.radius();
        double reach = Math.max(radius * 1.6, 14.0);
        Event impact = cast.first(UltimateStage.IMPACT);
        if (impact != null) {
            reach = Math.max(reach, impact.value * 1.4);
        }
        // The flash: blinding for a moment.
        if (since < 0.45f) {
            float flash = 1.0f - since / 0.45f;
            SpecialShapes.orb(writer, at.x, at.y + radius * 0.4, at.z, (float) (radius * 2.6 * (0.6 + flash)),
                    SpecialShapes.fade(0xFFFFFFFF, flash * fade));
        }
        // The shell bursting: its film stretched and torn, then gone.
        if (since < 0.25f) {
            float tear = since / 0.25f;
            UltimateShapes.shell(writer, at.x, at.y + radius * 0.3, at.z, radius * (1.0 + tear * 0.5), 0.0, since,
                    1.0f, 0.6f - tear * 0.2f, new int[]{shell, rim, glow, accent}, cast.seed, (1.0f - tear) * fade);
        }
        // Shock rings over the ground, one after another.
        for (int ring = 0; ring < 4; ring++) {
            float delay = ring * 0.18f;
            float life = 1.4f + ring * 0.2f;
            float share = (since - delay) / life;
            if (share >= 0.0f && share < 1.0f) {
                double grow = 1.0 - (1.0 - share) * (1.0 - share);
                UltimateShapes.shockRing(writer, at.x, at.y + 0.15, at.z, reach * grow, share,
                        (float) (0.8 - ring * 0.12), SpecialShapes.fade(ring % 2 == 0 ? shell : accent, fade),
                        since * 2.0);
            }
        }
        // The foam wave: a soft white band rolling out.
        float foam = since / 2.2f;
        if (foam < 1.0f && writer.accepts(FxEffect.Material.ADDITIVE)) {
            UltimateShapes.softRing(writer, at.x, at.y + 0.6, at.z, reach * 0.8 * Math.sqrt(foam),
                    (float) (2.6 * (1.0 - foam) + 0.6), SpecialShapes.fade(0xFFF4FBFF, 0.35f * (1.0f - foam) * fade));
        }
        // The sphere of energy.
        float sphere = since / 0.9f;
        if (sphere < 1.0f) {
            UltimateShapes.sphereWave(writer, at.x, at.y, at.z, reach * 0.75 * Math.sqrt(sphere), sphere, rim,
                    since * 3.0);
        }
        // Rainbow fragments of the shell.
        if (since < 3.0f) {
            int count = switch (quality) {
                case LOW -> 14;
                case MEDIUM -> 24;
                case HIGH -> 36;
                case ULTRA -> 52;
            };
            UltimateShapes.fragments(writer, at.x, at.y + 1.5, at.z, count, since, 20.0, radius * 0.35,
                    cast.seed + 21, Math.max(0.0f, 1.0f - since / 3.0f) * fade);
        }
        // The core's last glow, fading as the foam settles.
        float ember = Math.max(0.0f, 1.0f - since / 4.0f);
        if (ember > 0.0f) {
            SpecialShapes.orb(writer, at.x, at.y + 0.8, at.z, (float) (radius * 0.4 * ember),
                    SpecialShapes.fade(glow, 0.8f * ember * fade));
        }
    }

    private void singularity(FxGeometry.Writer writer, Cast cast, SingularityTimeline timeline, float now,
                             float fade, FxQuality quality) {
        VfxProfile profile = profile(cast.kind);
        int dark = color(profile, "dark", 0xFF140326);
        int rim = color(profile, "rim", 0xFFB46BFF);
        int accent = color(profile, "accent", 0xFF46F0E0);
        int glow = color(profile, "glow", 0xFFFF7AD0);
        int shell = color(profile, "shell", 0xFF7A3DFF);
        double age = cast.ticks(now);
        double seconds = age * TICK;
        Vec3d c = cast.target;
        double radius = timeline.radiusAt(age);
        double pull = timeline.pullAt(age);
        boolean collapsing = age >= timeline.collapseTick() && age < timeline.eruptionTick();
        double speed = collapsing ? 1.0 + 6.0 * (age - timeline.collapseTick()) / timeline.collapseTicks() : 1.0;
        if (radius > 0.0) {
            UltimateShapes.abyss(writer, c.x, c.y, c.z, radius, seconds * speed, dark, rim, accent, cast.seed, fade);
            // The unstable outer film, shimmering dark violet, cyan and pink.
            if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                writer.bubble(c.x, c.y, c.z, (float) (radius * 2.35), SpecialShapes.fade(shell, 0.75f * fade),
                        (float) (cast.seed % 991));
            }
            UltimateShapes.cracks(writer, c.x, c.y, c.z, radius * 1.17, radius * 1.17, seconds * 0.6 * speed,
                    (float) Math.min(1.0, 0.3 + pull * 0.7), SpecialShapes.rainbow(seconds * 0.4), cast.seed, fade);
            // Discharges running over it.
            int bolts = quality == FxQuality.LOW ? 1 : quality == FxQuality.MEDIUM ? 2 : 4;
            for (int bolt = 0; bolt < bolts; bolt++) {
                long boltSeed = cast.seed + bolt * 131L + (long) (seconds * 8.0);
                double a = UltimateShapes.noise(boltSeed, 0) * Math.PI * 2.0;
                double b = a + 0.6 + UltimateShapes.noise(boltSeed, 1) * 1.2;
                double h = (UltimateShapes.noise(boltSeed, 2) - 0.5) * radius;
                UltimateShapes.discharge(writer, c.x + Math.cos(a) * radius * 1.12, c.y + h,
                        c.z + Math.sin(a) * radius * 1.12, c.x + Math.cos(b) * radius * 1.12, c.y - h * 0.5,
                        c.z + Math.sin(b) * radius * 1.12, seconds, 12.0, 0.07f,
                        SpecialShapes.fade(bolt % 2 == 0 ? accent : glow, fade), boltSeed);
            }
            // Bending space: wide faint rings round it.
            for (int lens = 0; lens < 2; lens++) {
                SpecialShapes.ring(writer, c.x, c.y, c.z, 0.2 * (lens == 0 ? 1 : -1), 1.0, 0.1,
                        radius * (1.8 + lens * 0.7), 0.05f, SpecialShapes.fade(accent, 0.3f * fade),
                        seconds * speed * (lens == 0 ? 0.7 : -0.5), 1.0);
            }
            // Bubbles spiralling in.
            double inward = seconds * (0.35 + pull * 0.9) * speed;
            UltimateShapes.spiral(writer, c.x, c.y, c.z, radius * 3.2, quality == FxQuality.LOW ? 3 : 5,
                    quality.ordinal() >= FxQuality.HIGH.ordinal() ? 10 : 6, inward, Math.max(0.25, radius * 0.1),
                    cast.seed + 2, fade * (float) Math.min(1.0, 0.3 + pull));
            if (collapsing) {
                float squeeze = (float) ((age - timeline.collapseTick()) / timeline.collapseTicks());
                SpecialShapes.converging(writer, c.x, c.y, c.z, timeline.radius() * 3.5, squeeze, 24,
                        cast.seed + (long) (seconds * 10), 0.1f, SpecialShapes.fade(glow, squeeze * fade));
            }
            // Energy lines over the ground below it.
            if (age >= timeline.pullTick()) {
                double ground = groundY(cast) + 0.08;
                int lines = quality == FxQuality.LOW ? 6 : 12;
                for (int line = 0; line < lines; line++) {
                    double angle = line * Math.PI * 2.0 / lines + seconds * 0.2;
                    double phase = (seconds * 1.6 * speed + line * 0.37) % 1.0;
                    double outer = timeline.radius() * 3.0 * (1.0 - phase);
                    double inner = Math.max(0.3, outer - 2.2);
                    writer.segment(c.x + Math.cos(angle) * outer, ground, c.z + Math.sin(angle) * outer, 0.12f,
                            SpecialShapes.fade(accent, 0.1f * fade), c.x + Math.cos(angle) * inner, ground,
                            c.z + Math.sin(angle) * inner, 0.18f, SpecialShapes.fade(rim, 0.8f * fade),
                            FxEffect.Material.EMISSIVE, UltimateShapes.GLOW);
                }
            }
        }
        Event eruption = cast.first(UltimateStage.ERUPTION);
        if (eruption != null) {
            eruption(writer, cast, now - eruption.time, eruption.value, rim, accent, glow, fade, quality);
        }
        Event residue = cast.first(UltimateStage.RESIDUE);
        if (residue != null) {
            float since = now - residue.time;
            float left = Math.max(0.0f, 1.0f - since / 7.0f) * fade;
            double ground = groundY(cast);
            SpecialShapes.orb(writer, c.x, ground + 0.5, c.z, 1.4f, SpecialShapes.fade(rim, 0.4f * left));
            UltimateShapes.orbiters(writer, c.x, ground + 1.2, c.z, 2.2, 6, since * 0.6, 0.45, cast.seed + 4, left);
            SpecialShapes.ring(writer, c.x, ground + 0.1, c.z, 0.0, 1.0, 0.0, 3.0 + since * 0.3, 0.06f,
                    SpecialShapes.fade(accent, 0.5f * left), since, 1.0);
        }
    }

    /** The eruption, {@code since} seconds after it. */
    private void eruption(FxGeometry.Writer writer, Cast cast, float since, float reach, int rim, int accent,
                          int glow, float fade, FxQuality quality) {
        Vec3d c = cast.target;
        if (since < 0.35f) {
            float flash = 1.0f - since / 0.35f;
            SpecialShapes.orb(writer, c.x, c.y, c.z, 5.0f * (0.5f + flash), SpecialShapes.fade(0xFFFFFFFF,
                    flash * fade));
        }
        for (int wave = 0; wave < 3; wave++) {
            float share = (since - wave * 0.14f) / 1.0f;
            if (share >= 0.0f && share < 1.0f) {
                UltimateShapes.sphereWave(writer, c.x, c.y, c.z, reach * Math.sqrt(share), share,
                        wave == 1 ? accent : rim, since * 2.0 + wave);
            }
        }
        double ground = groundY(cast) + 0.12;
        for (int ring = 0; ring < 3; ring++) {
            float share = (since - ring * 0.2f) / 1.3f;
            if (share >= 0.0f && share < 1.0f) {
                UltimateShapes.shockRing(writer, c.x, ground, c.z, reach * 1.2 * (1.0 - (1.0 - share) * (1.0 - share)),
                        share, 0.6f, SpecialShapes.fade(ring == 1 ? glow : accent, fade), since);
            }
        }
        // Rainbow fractures tearing outwards.
        if (since < 0.6f) {
            float life = 1.0f - since / 0.6f;
            int bolts = quality == FxQuality.LOW ? 6 : 12;
            for (int bolt = 0; bolt < bolts; bolt++) {
                double angle = bolt * Math.PI * 2.0 / bolts + UltimateShapes.noise(cast.seed, bolt) * 0.4;
                double tilt = (UltimateShapes.noise(cast.seed, bolt + 50) - 0.5) * 1.2;
                double length = reach * (0.4 + 0.5 * since / 0.6);
                UltimateShapes.discharge(writer, c.x, c.y, c.z, c.x + Math.cos(angle) * length,
                        c.y + Math.sin(tilt) * length * 0.5, c.z + Math.sin(angle) * length, since, 20.0,
                        0.1f * life + 0.02f, SpecialShapes.fade(SpecialShapes.rainbow(bolt / (double) bolts),
                                life * fade), cast.seed + bolt);
            }
        }
        if (since < 2.5f) {
            int count = quality == FxQuality.LOW ? 12 : quality == FxQuality.ULTRA ? 40 : 26;
            UltimateShapes.fragments(writer, c.x, c.y, c.z, count, since, 16.0, 1.4, cast.seed + 77,
                    Math.max(0.0f, 1.0f - since / 2.5f) * fade);
        }
        float foam = since / 1.8f;
        if (foam < 1.0f && writer.accepts(FxEffect.Material.ADDITIVE)) {
            UltimateShapes.softRing(writer, c.x, ground + 0.4, c.z, reach * Math.sqrt(foam),
                    (float) (2.0 * (1.0 - foam) + 0.5), SpecialShapes.fade(0xFFF4FBFF, 0.3f * (1.0f - foam) * fade));
        }
    }

    /** The cascade bursts: their own shock rings and spheres (particles and sounds come from the profile). */
    private void cascadeEvents(FxGeometry.Writer writer, Cast cast, float now, float fade, FxQuality quality) {
        for (Event event : cast.events) {
            float since = now - event.time;
            if (event.stage == UltimateStage.SHATTER_HIT && since < 0.9f) {
                int color = variantColor(cast.kind, event.index);
                float share = since / 0.9f;
                UltimateShapes.shockRing(writer, event.at.x, event.at.y + 0.1, event.at.z,
                        5.0 * (1.0 - (1.0 - share) * (1.0 - share)), share, 0.4f, SpecialShapes.fade(color, fade),
                        since);
                if (since < 0.45f) {
                    UltimateShapes.sphereWave(writer, event.at.x, event.at.y, event.at.z, 3.2 * Math.sqrt(since / 0.45),
                            since / 0.45f, color, since);
                }
                if (since < 0.15f) {
                    SpecialShapes.orb(writer, event.at.x, event.at.y + 0.5, event.at.z, event.value * 1.4f,
                            SpecialShapes.fade(0xFFFFFFFF, (1.0f - since / 0.15f) * fade));
                }
                if (quality.ordinal() >= FxQuality.MEDIUM.ordinal()) {
                    UltimateShapes.fragments(writer, event.at.x, event.at.y + 0.5, event.at.z, 8, since, 9.0, 0.7,
                            cast.seed + event.index * 13L + (long) (event.time * 100), 1.0f - share);
                }
            } else if (event.stage == UltimateStage.MULTIPLY_HIT && since < 0.5f) {
                int color = variantColor(cast.kind, event.index + 1);
                float share = since / 0.5f;
                UltimateShapes.shockRing(writer, event.at.x, event.at.y + 0.1, event.at.z, 2.6 * Math.sqrt(share),
                        share, 0.22f, SpecialShapes.fade(color, fade), since);
                if (since < 0.1f) {
                    SpecialShapes.orb(writer, event.at.x, event.at.y + 0.3, event.at.z, 0.9f,
                            SpecialShapes.fade(0xFFFFFFFF, (1.0f - since / 0.1f) * fade));
                }
            }
        }
    }

    /** A flying cascade bubble: its film, core and (for the large ones) a turning ring. */
    private void cascadeBubble(FxGeometry.Writer writer, CascadeBubbleEntity bubble, float now, FxQuality quality) {
        float delta = MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
        Vec3d at = bubble.getLerpedPos(delta).add(0.0, bubble.getHeight() * 0.5, 0.0);
        float size = bubble.size();
        int color = variantColor(bubble.kind(), bubble.variant());
        if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
            writer.bubble(at.x, at.y, at.z, size, SpecialShapes.fade(color, 0.9f), bubble.getId());
        }
        SpecialShapes.orb(writer, at.x, at.y, at.z, size * 0.22f, color);
        if (bubble.tier() == 1 && quality != FxQuality.LOW) {
            SpecialShapes.ring(writer, at.x, at.y, at.z, 0.3, 1.0, 0.2, size * 0.62, 0.03f,
                    SpecialShapes.fade(color, 0.8f), now * 3.0 + bubble.getId(), 1.0);
            UltimateShapes.orbiters(writer, at.x, at.y, at.z, size * 0.7, 3, now * 2.0, size * 0.18,
                    bubble.getId(), 1.0f);
        }
    }

    private void swarm(FxGeometry.Writer writer, Swarm swarm, float now) {
        float since = now - swarm.begun;
        float share = since / swarm.flight;
        int color = variantColor(swarm.kind, (int) (swarm.seed & 3));
        for (int index = 0; index + 2 < swarm.landing.length; index += 3) {
            if (share < 1.0f) {
                Vec3d at = swarmPoint(swarm, index, share);
                if (writer.accepts(FxEffect.Material.IRIDESCENT)) {
                    writer.bubble(at.x, at.y, at.z, 0.32f, SpecialShapes.fade(0xFFFFFFFF, 0.9f), index);
                }
                if (writer.accepts(FxEffect.Material.EMISSIVE)) {
                    writer.glow(at.x, at.y, at.z, 0.22f, SpecialShapes.fade(SpecialShapes.rainbow(index * 0.13
                            + since), 0.8f), FxEffect.Material.EMISSIVE, 1.2f);
                }
            } else {
                // The pop: a tiny rainbow flash and a ring of foam.
                float pop = (since - swarm.flight) / 0.5f;
                if (pop < 1.0f) {
                    double x = swarm.landing[index];
                    double y = swarm.landing[index + 1] + 0.08;
                    double z = swarm.landing[index + 2];
                    UltimateShapes.shockRing(writer, x, y, z, 0.3 + pop * 0.9, pop, 0.08f, color, pop);
                    if (pop < 0.3f) {
                        SpecialShapes.orb(writer, x, y + 0.25, z, 0.35f, SpecialShapes.fade(
                                SpecialShapes.rainbow(index * 0.17), 1.0f - pop / 0.3f));
                    }
                }
            }
        }
    }

    /** Where a swarm bubble is, {@code share} of the way along its hop. */
    private static Vec3d swarmPoint(Swarm swarm, int index, float share) {
        float t = Math.max(0.0f, Math.min(1.0f, share));
        double x = swarm.from.x + (swarm.landing[index] - swarm.from.x) * t;
        double z = swarm.from.z + (swarm.landing[index + 2] - swarm.from.z) * t;
        double y = swarm.from.y + (swarm.landing[index + 1] - swarm.from.y) * t + 2.2 * 4.0 * t * (1.0 - t);
        return new Vec3d(x, y, z);
    }

    // ------------------------------------------------------------------------------------------------ Helpers.

    /** Where the meteor is at {@code age} ticks since the cast. */
    private static Vec3d meteorAt(Cast cast, ApocalypseTimeline timeline, double age) {
        if (age < timeline.fallTick()) {
            return cast.start;
        }
        Point at = timeline.meteorAt(point(cast.start), point(cast.target), age - timeline.fallTick());
        return new Vec3d(at.x(), at.y(), at.z());
    }

    /** How far the meteor has grown at {@code age}: from a seed of light to full size while it forms. */
    private static double meteorGrowth(ApocalypseTimeline timeline, double age) {
        return 0.12 + 0.88 * timeline.formShare(age - timeline.formTick());
    }

    /** The ground's height under a singularity (it hovers above its target). */
    private static double groundY(Cast cast) {
        Event residue = cast.first(UltimateStage.RESIDUE);
        if (residue != null) {
            return residue.at.y;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null) {
            for (int down = 0; down < 24; down++) {
                BlockPos cell = BlockPos.ofFloored(cast.target.x, cast.target.y - down, cast.target.z);
                if (!client.world.getBlockState(cell).getCollisionShape(client.world, cell).isEmpty()) {
                    return cell.getY() + 1.0;
                }
            }
        }
        return cast.target.y - 4.0;
    }

    /** A cascade bubble's colour: one of four per ultimate. */
    private static int variantColor(UltimateKind kind, int variant) {
        int[] colors = switch (kind) {
            case BUBBLE_APOCALYPSE -> new int[] {0xFF6FE6FF, 0xFFFFB0C8, 0xFF3FE0C8, 0xFFB98CFF};
            case OCEAN_GOD -> new int[] {0xFF40E8D8, 0xFF5ADCEB, 0xFFF2F6FF, 0xFF2A6AD0};
            case THOUSAND_GATE -> new int[] {0xFFEAF6FF, 0xFF5ADCEB, 0xFFFF9FE0, 0xFFB49CFF};
            case HEAVENS_DROP -> new int[] {0xFF9AF4FF, 0xFFC4CEDE, 0xFFF2F6FF, 0xFF5ADCEB};
            default -> new int[] {0xFFB46BFF, 0xFF46F0E0, 0xFFFF7AD0, 0xFF7A8CFF};
        };
        return colors[Math.floorMod(variant, colors.length)];
    }

    private static int color(VfxProfile profile, String key, int fallback) {
        return profile.color(new VfxTint(key, fallback));
    }

    private static VfxProfile profile(UltimateKind kind) {
        return VfxDirector.get().profile("ultimate/" + kind.id());
    }

    /** Whether a profile is one of the ultimates' (their sounds follow the ultimates' volume setting). */
    private boolean isOwn(VfxProfile profile) {
        VfxDirector director = VfxDirector.get();
        return ExpansionVfx.get().isOwn(profile)
                || profile == director.profile("ultimate/bubble_apocalypse")
                || profile == director.profile("ultimate/abyssal_singularity")
                || profile == director.profile("ultimate/cascade_large")
                || profile == director.profile("ultimate/cascade_large_prism")
                || profile == director.profile("ultimate/cascade_large_tide")
                || profile == director.profile("ultimate/cascade_small");
    }

    private static Point point(Vec3d vector) {
        return new Point(vector.x, vector.y, vector.z);
    }

    private static Vec3d point(Point point) {
        return new Vec3d(point.x(), point.y(), point.z());
    }
}
