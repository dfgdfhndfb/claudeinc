package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.fx.render.FxGeometry;
import com.example.bubblegun.client.ultimate.UltimateClientConfig;
import com.example.bubblegun.client.ultimate.logic.BudgetWriter;
import com.example.bubblegun.client.ultimate.logic.ExpansionDetail;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The drawn-in-code look of one expansion ultimate: its casts on this client, each drawn into the effects engine's
 * passes ({@link FxGeometry}) at the detail its distance, the effects quality and the player's intensity allow, and
 * never more pieces than {@link ExpansionDetail#budget()} per cast and pass. Casts are let go once they have faded,
 * a while after their end, after {@link #LONGEST} seconds whatever happens, and when the player leaves the world.
 *
 * @param <C> the ability's own kind of cast
 */
@Environment(EnvType.CLIENT)
abstract class AbilityVfx<C extends ExpansionCast> implements FxGeometry {

    /** After the end stage, what is left fades for this long, seconds. */
    static final float LINGER = 2.5f;
    /** The longest any cast is kept, seconds (a lost end message cannot leak it). */
    static final float LONGEST = 90.0f;
    /** A clock this far behind a cast's start (a new world, a rejoin) lets it go, seconds. */
    private static final float CLOCK_SLACK = 2.0f;
    /** The most casts of one ability staged at once. */
    private static final int MAX_CASTS = 6;

    private final Map<Integer, C> casts = new LinkedHashMap<>();
    private final BudgetWriter budget = new BudgetWriter();

    /** A cast from its {@code CAST} stage. */
    abstract C create(UltimateStagePayload payload, float now);

    /** How far from the camera a cast is still drawn, blocks. */
    abstract double reach();

    /** A stage of one of this ability's casts. */
    final void onStage(UltimateStagePayload payload, UltimateStage stage, float now) {
        C cast = casts.get(payload.cast());
        if (stage == UltimateStage.CAST) {
            if (casts.size() >= MAX_CASTS) {
                Iterator<Integer> oldest = casts.keySet().iterator();
                oldest.next();
                oldest.remove();
            }
            cast = create(payload, now);
            casts.put(cast.id, cast);
        }
        if (cast != null) {
            cast.accept(payload, stage, now);
        }
    }

    /** A plan batch of one of this ability's casts (ignored if the cast is not staged here). */
    final void onPlan(UltimatePlanPayload payload, float now) {
        C cast = casts.get(payload.castId());
        if (cast != null) {
            cast.onPlan(payload, now);
        }
    }

    /** Spawns the casts' particles and sounds for this tick. */
    final void tick(MinecraftClient client, float now) {
        for (C cast : casts.values()) {
            if (cast.endedAt >= 0.0f) {
                continue;
            }
            ExpansionDetail detail = detail(cast);
            if (detail != null) {
                cast.tick(client, now, detail);
            }
        }
    }

    /** Lets go of what has faded. */
    final void frame(float now) {
        casts.values().removeIf(cast -> cast.finished(now, LINGER) || now - cast.begun > LONGEST
                || now < cast.begun - CLOCK_SLACK);
    }

    /** The cast with this id, or null. */
    @Nullable
    final C cast(int id) {
        return casts.get(id);
    }

    /** How far a caster's arm is raised by their casts of this ability, 0..1. */
    final float castingPose(int entityId, float now) {
        float best = 0.0f;
        for (C cast : casts.values()) {
            if (cast.casterId == entityId && cast.endedAt < 0.0f) {
                best = Math.max(best, cast.pose(cast.ticks(now)));
            }
        }
        return best;
    }

    /** Forgets every cast. */
    final void clear() {
        casts.clear();
    }

    /** Casts staged now. */
    final int count() {
        return casts.size();
    }

    @Override
    public final boolean hasGeometry() {
        return !casts.isEmpty();
    }

    @Override
    public final void emit(FxGeometry.Writer writer) {
        float now = VfxDirector.get().now();
        for (C cast : casts.values()) {
            ExpansionDetail detail = detail(cast);
            float fade = cast.presence(now, LINGER);
            if (detail == null || !(fade > 0.0f)) {
                continue;
            }
            cast.emit(budget.start(writer, detail.budget()), now, detail, fade);
        }
    }

    /** The detail a cast is drawn with, or null if it is too far from the camera to draw. */
    @Nullable
    private ExpansionDetail detail(C cast) {
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d camera = client.gameRenderer.getCamera().getPos();
        double distance = camera.distanceTo(cast.centre());
        if (!ExpansionDetail.visible(distance, reach())) {
            return null;
        }
        return ExpansionDetail.of(FxEngine.get().settings().quality(), UltimateClientConfig.get().intensity(),
                distance, reach());
    }
}
