package com.example.bubblegun.client.tide;

import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.tide.logic.TideBowShapes;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.entity.RangerProjectileEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * The Divine Tidebreaker's arrows and small moments, as every client draws them: the three arrows' flights (the
 * tide arrow's thin rainbow ribbon, the prismatic tide's rainbow shell, the abyssal pierce's narrow energy line) and
 * the full-draw spear's long layered trail, followed from the projectiles themselves; their hits (a splash, the
 * prismatic tide's local blast with its bubbles and foam film, the abyssal pierce's heavy hit) with their sounds;
 * the splash of the bow taken in hand and of an overheld charge spilling back. The spear's own burst and the Oceanic
 * Cataclysm are {@code TidebreakerBlast}'s; the draw's layers are {@code TidebreakerDrawFx}'s.
 *
 * <p>Bounded: at most {@link #MAX_FLIGHTS} flights and {@link #MAX_MOMENTS} moments, nothing beyond {@link #REACH}
 * blocks; flights are let go when their projectile is gone and their trail has faded, everything on a world change.
 */
@Environment(EnvType.CLIENT)
public final class TideBowVfx implements FxGeometry {

    /** The bow whose arrows these are. */
    public static final String WEAPON = "divine_tidebreaker";
    /** Flights followed at once at most; more are not drawn in code (their profiles still dress them). */
    public static final int MAX_FLIGHTS = 24;
    /** Moments (hits, splashes) drawn at once at most; the oldest give way. */
    public static final int MAX_MOMENTS = 48;
    /** Nothing farther than this from the camera is drawn, blocks. */
    public static final double REACH = 96.0;
    /** Projectiles seen loading whose weapon is not known yet, at most. */
    private static final int MAX_CANDIDATES = 64;
    /** A projectile whose weapon is still unknown after this many ticks is not one of ours. */
    private static final int CANDIDATE_TICKS = 3;
    /** A finished flight's trail fades for this long, seconds. */
    private static final float TRAIL_FADE = 0.5f;
    /** The spear's head glow has fully grown after this many blocks of flight. */
    private static final double SPEAR_GROWN_BLOCKS = 24.0;
    /** Positions kept per flight (one per tick); the trail is also cut to its look's length. */
    private static final int MAX_POINTS = 24;
    /** The equip splash and the spill sit this far ahead, right and below the eyes, blocks. */
    private static final double HAND_AHEAD = 0.5;
    private static final double HAND_RIGHT = 0.3;
    private static final double HAND_DOWN = 0.45;
    private static final double SPILL_SIZE = 1.4;

    private static final TideBowVfx INSTANCE = new TideBowVfx();

    /** What a flight looks like. */
    private enum Look {
        TIDE(TideBowShapes.Arrow.TIDE, 5.0),
        PRISMATIC(TideBowShapes.Arrow.PRISMATIC, 6.0),
        ABYSSAL(TideBowShapes.Arrow.ABYSSAL, 9.0),
        SPEAR(null, 18.0);

        @Nullable
        private final TideBowShapes.Arrow arrow;
        /** The trail's longest length, blocks. */
        private final double length;

        Look(@Nullable TideBowShapes.Arrow arrow, double length) {
            this.arrow = arrow;
            this.length = length;
        }

        @Nullable
        static Look of(ProjectileVisual visual) {
            return switch (visual) {
                case TIDE_ARROW -> TIDE;
                case PRISMATIC_TIDE -> PRISMATIC;
                case ABYSSAL_PIERCE -> ABYSSAL;
                case TIDEBREAKER_SPEAR -> SPEAR;
                default -> null;
            };
        }
    }

    /** A projectile seen loading, its weapon not yet known. */
    private record Candidate(RangerProjectileEntity projectile, long seenTick) {
    }

    /** One arrow's flight. */
    private static final class Flight {
        private final RangerProjectileEntity projectile;
        private final Look look;
        private final double[] points = new double[MAX_POINTS * 3];
        private final double[] drawn = new double[(MAX_POINTS + 1) * 3];
        private final Vec3d start;
        private int count;
        private float endedAt = -1.0f;

        Flight(RangerProjectileEntity projectile, Look look) {
            this.projectile = projectile;
            this.look = look;
            this.start = projectile.getPos();
        }

        /** Adds where the projectile is now, dropping the oldest points beyond the look's length. */
        void record(Vec3d at) {
            if (count == MAX_POINTS) {
                System.arraycopy(points, 3, points, 0, (MAX_POINTS - 1) * 3);
                count--;
            }
            points[count * 3] = at.x;
            points[count * 3 + 1] = at.y;
            points[count * 3 + 2] = at.z;
            count++;
            double length = 0.0;
            int keepFrom = 0;
            for (int index = count - 1; index > 0; index--) {
                length += distance(points, index, index - 1);
                if (length > look.length) {
                    keepFrom = index - 1;
                    break;
                }
            }
            if (keepFrom > 0) {
                System.arraycopy(points, keepFrom * 3, points, 0, (count - keepFrom) * 3);
                count -= keepFrom;
            }
        }
    }

    private enum MomentKind { EQUIP, SPILL, HIT_TIDE, HIT_ABYSSAL, PRISMATIC }

    /** One short moment: drawn at a point, or at a player's hand when {@code entityId} is set. */
    private record Moment(MomentKind kind, Vec3d at, Vec3d direction, int entityId, float time, long seed) {
    }

    private final List<Candidate> candidates = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private final List<Moment> moments = new ArrayList<>();
    /** The arrow names (tide, prismatic, abyssal, spear) seen flying since joining the world (for the CI run). */
    private final Set<String> flown = new TreeSet<>();
    private final BudgetWriter budget = new BudgetWriter();
    private long ticks;

    private TideBowVfx() {
    }

    /** The one instance. */
    public static TideBowVfx get() {
        return INSTANCE;
    }

    /** Hooks it into the effects renderer and the game. Call once from the client entrypoint. */
    static void register() {
        FxRenderer.addGeometry(INSTANCE);
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> INSTANCE.loaded(entity));
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
    }

    /** The bow was taken in hand: a splash of water round it. */
    public void equipped(Entity holder) {
        add(new Moment(MomentKind.EQUIP, holder.getPos(), Vec3d.ZERO, holder.getId(), VfxDirector.get().now(),
                holder.getId()));
    }

    /** An overheld charge spilled back to Abyssal Pressure: water bursts off the bow. */
    public void spilled(Entity holder) {
        add(new Moment(MomentKind.SPILL, holder.getPos(), Vec3d.ZERO, holder.getId(), VfxDirector.get().now(),
                holder.getId() * 7L + ticks));
    }

    /**
     * A Tidebreaker arrow landed (as the server reported): its hit drawn and heard by its look. The spear's burst
     * is {@code TidebreakerBlast}'s; other weapons' projectiles are ignored.
     *
     * @param exploded whether the server set off a blast there
     */
    public void onImpact(RangerProjectileEntity projectile, Vec3d at, Vec3d direction, boolean exploded) {
        if (!WEAPON.equals(projectile.weaponId())) {
            return;
        }
        Look look = Look.of(projectile.visual());
        if (look == null || look == Look.SPEAR) {
            return;
        }
        MomentKind kind = switch (look) {
            case PRISMATIC -> exploded ? MomentKind.PRISMATIC : MomentKind.HIT_TIDE;
            case ABYSSAL -> MomentKind.HIT_ABYSSAL;
            default -> MomentKind.HIT_TIDE;
        };
        add(new Moment(kind, at, direction, -1, VfxDirector.get().now(), projectile.getId() * 0x9E3779B97F4A7C15L));
        switch (kind) {
            case PRISMATIC -> TideAudio.play("bow.prismatic_burst", at, 0.9f, 1.0f);
            case HIT_ABYSSAL -> TideAudio.play("bow.abyssal_hit", at, 0.9f, 1.0f);
            default -> TideAudio.play("bow.impact", at, 0.7f, 1.0f);
        }
    }

    /** Flights and moments drawn now (for statistics and the CI run). */
    public int count() {
        return flights.size() + moments.size();
    }

    /** The arrows seen flying since joining the world, by name ({@code abyssal, prismatic, spear, tide}). */
    public Set<String> flown() {
        return Collections.unmodifiableSet(flown);
    }

    /** Forgets everything (a world change). */
    public void clear() {
        candidates.clear();
        flights.clear();
        moments.clear();
        flown.clear();
    }

    private void add(Moment moment) {
        if (moments.size() >= MAX_MOMENTS) {
            moments.remove(0);
        }
        moments.add(moment);
    }

    private void loaded(Entity entity) {
        if (entity instanceof RangerProjectileEntity projectile && candidates.size() < MAX_CANDIDATES) {
            candidates.add(new Candidate(projectile, ticks));
        }
    }

    /** Sorts the new projectiles, records every flight's place and lets finished ones go. */
    private void tick(MinecraftClient client) {
        ticks++;
        if (client.world == null) {
            clear();
            return;
        }
        Iterator<Candidate> waiting = candidates.iterator();
        while (waiting.hasNext()) {
            Candidate candidate = waiting.next();
            RangerProjectileEntity projectile = candidate.projectile();
            String weapon = projectile.weaponId();
            if (projectile.isRemoved() || (!weapon.isEmpty() && !WEAPON.equals(weapon))
                    || ticks - candidate.seenTick() > CANDIDATE_TICKS) {
                waiting.remove();
                continue;
            }
            if (weapon.isEmpty()) {
                continue;
            }
            waiting.remove();
            Look look = Look.of(projectile.visual());
            if (look != null) {
                flown.add(look.name().toLowerCase(Locale.ROOT));
                if (flights.size() < MAX_FLIGHTS) {
                    flights.add(new Flight(projectile, look));
                }
            }
        }
        float now = VfxDirector.get().now();
        Iterator<Flight> flying = flights.iterator();
        while (flying.hasNext()) {
            Flight flight = flying.next();
            if (flight.endedAt < 0.0f) {
                if (flight.projectile.isRemoved() || flight.projectile.stuck()) {
                    flight.endedAt = now;
                } else {
                    flight.record(flight.projectile.getPos());
                }
            } else if (now - flight.endedAt > TRAIL_FADE || now < flight.endedAt) {
                flying.remove();
            }
        }
        moments.removeIf(moment -> now - moment.time() > life(moment.kind()) || now < moment.time() - 1.0f);
    }

    @Override
    public boolean hasGeometry() {
        return !flights.isEmpty() || !moments.isEmpty();
    }

    @Override
    public void emit(FxGeometry.Writer writer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }
        float now = VfxDirector.get().now();
        float tickDelta = client.getRenderTickCounter().getTickDelta(true);
        for (Flight flight : flights) {
            flight(writer, flight, now, tickDelta);
        }
        for (Moment moment : moments) {
            moment(writer, world, moment, now, tickDelta);
        }
    }

    private void flight(FxGeometry.Writer writer, Flight flight, float now, float tickDelta) {
        int count = flight.count;
        System.arraycopy(flight.points, 0, flight.drawn, 0, count * 3);
        float fade = 1.0f;
        if (flight.endedAt < 0.0f) {
            Vec3d head = flight.projectile.getLerpedPos(tickDelta);
            flight.drawn[count * 3] = head.x;
            flight.drawn[count * 3 + 1] = head.y;
            flight.drawn[count * 3 + 2] = head.z;
            count++;
        } else {
            fade = Math.max(0.0f, 1.0f - (now - flight.endedAt) / TRAIL_FADE);
        }
        if (count < 2) {
            return;
        }
        int last = (count - 1) * 3;
        ExpansionDetail detail = TideDetail.at(new Vec3d(flight.drawn[last], flight.drawn[last + 1],
                flight.drawn[last + 2]), REACH);
        if (detail == null) {
            return;
        }
        FxGeometry.Writer capped = budget.start(writer, detail.budget());
        long seed = flight.projectile.getId();
        if (flight.look == Look.SPEAR) {
            double flown = flight.start.distanceTo(new Vec3d(flight.drawn[last], flight.drawn[last + 1],
                    flight.drawn[last + 2]));
            TideBowShapes.spearTrail(capped, flight.drawn, count, Math.min(1.0, flown / SPEAR_GROWN_BLOCKS), now,
                    detail, seed, fade);
        } else if (flight.look.arrow != null) {
            TideBowShapes.arrowTrail(capped, flight.drawn, count, flight.look.arrow, now, detail, seed, fade);
        }
    }

    private void moment(FxGeometry.Writer writer, ClientWorld world, Moment moment, float now, float tickDelta) {
        Vec3d at = moment.at();
        if (moment.entityId() >= 0) {
            Entity holder = world.getEntityById(moment.entityId());
            if (holder == null) {
                return;
            }
            at = hand(holder, tickDelta);
        }
        ExpansionDetail detail = TideDetail.at(at, REACH);
        if (detail == null) {
            return;
        }
        FxGeometry.Writer capped = budget.start(writer, detail.budget());
        float age = now - moment.time();
        Vec3d direction = moment.direction();
        switch (moment.kind()) {
            case EQUIP -> TideBowShapes.splash(capped, at.x, at.y, at.z, 1.0, age, now, detail, moment.seed(),
                    1.0f);
            case SPILL -> TideBowShapes.splash(capped, at.x, at.y, at.z, SPILL_SIZE, age, now, detail,
                    moment.seed(), 1.0f);
            case HIT_TIDE -> TideBowShapes.hit(capped, TideBowShapes.Arrow.TIDE, at.x, at.y, at.z, direction.x,
                    direction.y, direction.z, age, now, detail, moment.seed(), 1.0f);
            case HIT_ABYSSAL -> TideBowShapes.hit(capped, TideBowShapes.Arrow.ABYSSAL, at.x, at.y, at.z,
                    direction.x, direction.y, direction.z, age, now, detail, moment.seed(), 1.0f);
            case PRISMATIC -> TideBowShapes.prismaticBlast(capped, at.x, at.y, at.z, age, now, detail,
                    moment.seed(), 1.0f);
        }
    }

    /** Where a holder's bow hand is drawn now: ahead of, right of and below the eyes. */
    private static Vec3d hand(Entity holder, float tickDelta) {
        Vec3d look = holder.getRotationVec(tickDelta);
        Vec3d right = new Vec3d(-look.z, 0.0, look.x);
        right = right.lengthSquared() > 1.0e-6 ? right.normalize() : new Vec3d(1.0, 0.0, 0.0);
        return holder.getCameraPosVec(tickDelta).add(look.multiply(HAND_AHEAD)).add(right.multiply(HAND_RIGHT))
                .add(0.0, -HAND_DOWN, 0.0);
    }

    private static float life(MomentKind kind) {
        double seconds = switch (kind) {
            case EQUIP, SPILL -> TideBowShapes.SPLASH_SECONDS;
            case HIT_TIDE, HIT_ABYSSAL -> TideBowShapes.HIT_SECONDS;
            case PRISMATIC -> TideBowShapes.PRISMATIC_SECONDS;
        };
        return (float) seconds;
    }

    private static double distance(double[] points, int a, int b) {
        double dx = points[a * 3] - points[b * 3];
        double dy = points[a * 3 + 1] - points[b * 3 + 1];
        double dz = points[a * 3 + 2] - points[b * 3 + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
