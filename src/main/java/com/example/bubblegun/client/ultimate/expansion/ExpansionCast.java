package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.ultimate.logic.PhaseClock;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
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
 * One cast of an expansion ultimate being staged on this client: what the {@code CAST} stage said, the stages that
 * followed and when they came, and its look's phases ({@link PhaseClock}). Each ability's class keeps its own kind
 * of cast; this holds what they share.
 */
@Environment(EnvType.CLIENT)
abstract class ExpansionCast {

    /** Ticks per second. */
    static final double TICKS_PER_SECOND = 20.0;
    /** The most stages one cast remembers (a lost end message cannot grow it without bound). */
    private static final int MAX_EVENTS = 256;

    /** One stage as it reached this client. */
    record Event(UltimateStage stage, Vec3d at, Vec3d direction, int index, float value, float time) {
    }

    final int id;
    final UltimateKind kind;
    final int casterId;
    /** The cast's own steady randomness (its {@code CAST} index). */
    final long seed;
    /** The effects clock when the {@code CAST} stage came, seconds. */
    final float begun;
    final List<Event> events = new ArrayList<>();
    /** The effects clock when the {@code END} stage came, or below 0. */
    float endedAt = -1.0f;
    PhaseClock clock;

    ExpansionCast(UltimateStagePayload payload, float now, PhaseClock clock) {
        this.id = payload.cast();
        this.kind = payload.ultimateKind();
        this.casterId = payload.caster();
        this.seed = payload.index();
        this.begun = now;
        this.clock = clock;
    }

    /** Ticks since the cast at {@code now} (never below 0: the clock may step back a little). */
    final double ticks(float now) {
        return Math.max(0.0, (now - begun) * TICKS_PER_SECOND);
    }

    /** The first event of a stage, or null. */
    @Nullable
    final Event first(UltimateStage stage) {
        for (Event event : events) {
            if (event.stage() == stage) {
                return event;
            }
        }
        return null;
    }

    /** The cast tick an event came at. */
    final double tickOf(Event event) {
        return Math.max(0.0, (event.time() - begun) * TICKS_PER_SECOND);
    }

    /** Remembers a stage and lets the cast react to it. */
    final void accept(UltimateStagePayload payload, UltimateStage stage, float now) {
        Event event = new Event(stage, new Vec3d(payload.x(), payload.y(), payload.z()),
                new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ()), payload.index(), payload.value(), now);
        if (events.size() < MAX_EVENTS) {
            events.add(event);
        }
        if (stage == UltimateStage.END) {
            endedAt = now;
        }
        onStage(event, now);
    }

    /** Whether the look has faded: its clock's end passed, or it ended {@code linger} seconds ago. */
    final boolean finished(float now, float linger) {
        return (endedAt >= 0.0f && now - endedAt > linger) || ticks(now) > clock.end();
    }

    /** How much of the look is left: the clock's fade, and a short fade after the end stage. */
    final float presence(float now, float linger) {
        float clockLeft = (float) clock.presence(ticks(now));
        if (endedAt < 0.0f) {
            return clockLeft;
        }
        return Math.min(clockLeft, Math.max(0.0f, 1.0f - (now - endedAt) / linger));
    }

    /** A stage reached the client (already recorded). */
    abstract void onStage(Event event, float now);

    /** A plan batch reached the client (most abilities have none). */
    void onPlan(UltimatePlanPayload payload, float now) {
    }

    /** Where the cast is, for the distance to the camera. */
    abstract Vec3d centre();

    /** Spawns this tick's particles and sounds. */
    abstract void tick(MinecraftClient client, float now, ExpansionDetail detail);

    /** Draws its geometry into a pass. */
    abstract void emit(FxGeometry.Writer writer, float now, ExpansionDetail detail, float fade);

    /** How far its caster's arm is raised at a tick, 0..1. */
    abstract float pose(double ticks);

    /** A raise that comes up over 6 ticks from 0 and goes down over 6 ticks before {@code end}. */
    static float raised(double ticks, double end) {
        double rise = Math.min(1.0, ticks / 6.0);
        double lower = Math.min(1.0, Math.max(0.0, (end - ticks) / 6.0));
        return (float) Math.max(0.0, Math.min(rise, lower));
    }
}
