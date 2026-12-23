package com.example.bubblegun.client.ultimate.expansion;

import com.example.bubblegun.client.fx.render.FxRenderer;
import com.example.bubblegun.client.ultimate.UltimateClientConfig;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.game.VfxDirector;
import com.example.bubblegun.client.vfx.game.VfxSubject;
import com.example.bubblegun.ultimate.core.UltimateKind;
import com.example.bubblegun.ultimate.core.UltimateStage;
import com.example.bubblegun.ultimate.net.UltimatePlanPayload;
import com.example.bubblegun.ultimate.net.UltimateStagePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * The client side of the expansion's four ultimates (Ocean God, Gate of a Thousand Bubbles, Heaven's Drop, Hands of
 * the Abyss). {@code UltimateVfx} forwards their stages here; each stage plays its cues from the ability's profile
 * ({@code vfx/projectile/ultimate/<id>.json}, its particles thinned by the player's effect intensity) and goes on to
 * the ability's own class, which draws what is built in code ({@link OceanGodVfx}, {@link ThousandGateVfx},
 * {@link HeavensDropVfx}, {@link AbyssHandsVfx}). Plan batches ({@link UltimatePlanPayload}: Heaven's Drop's meteors,
 * the abyss's circles) go to their cast. Everything is let go when it has faded and when the player leaves.
 */
@Environment(EnvType.CLIENT)
public final class ExpansionVfx {

    private static final ExpansionVfx INSTANCE = new ExpansionVfx();

    private final AbyssHandsVfx hands = new AbyssHandsVfx();
    private final Map<UltimateKind, AbilityVfx<?>> abilities = new EnumMap<>(UltimateKind.class);
    /** How many casts of each ability this client has seen start (for the CI run). */
    private final Map<UltimateKind, Integer> started = new EnumMap<>(UltimateKind.class);

    private ExpansionVfx() {
        abilities.put(UltimateKind.OCEAN_GOD, new OceanGodVfx());
        abilities.put(UltimateKind.THOUSAND_GATE, new ThousandGateVfx());
        abilities.put(UltimateKind.HEAVENS_DROP, new HeavensDropVfx());
        abilities.put(UltimateKind.ABYSS_HANDS, hands);
    }

    /** The one instance. */
    public static ExpansionVfx get() {
        return INSTANCE;
    }

    /** Hooks the four abilities into the effects engine and the game. Call once, from {@code UltimateVfx}. */
    public static void register() {
        for (AbilityVfx<?> ability : INSTANCE.abilities.values()) {
            FxRenderer.addGeometry(ability);
        }
        WorldRenderEvents.START.register(context -> INSTANCE.frame());
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(INSTANCE::clear));
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> INSTANCE.hands.onEntity(entity));
        VfxDirector.get().setDensityScale(profile -> INSTANCE.isOwn(profile)
                ? UltimateClientConfig.get().intensity() : 1.0);
    }

    /** Whether a kind is one of the expansion's (its stages belong here). */
    public static boolean handles(@Nullable UltimateKind kind) {
        return kind != null && kind.expansion();
    }

    /** A stage of one of the expansion's ultimates. */
    public void onStage(MinecraftClient client, UltimateStagePayload payload) {
        UltimateKind kind = payload.ultimateKind();
        UltimateStage stage = payload.ultimateStage();
        AbilityVfx<?> ability = kind == null ? null : abilities.get(kind);
        if (ability == null || stage == null || client.world == null) {
            return;
        }
        float now = VfxDirector.get().now();
        if (stage == UltimateStage.CAST) {
            started.merge(kind, 1, Integer::sum);
        } else if (ability.cast(payload.cast()) == null) {
            // It began before this client could see it: its stages are left out.
            return;
        }
        ability.onStage(payload, stage, now);
        play(kind, stage, payload, client.world.getEntityById(payload.caster()));
    }

    /** A plan batch of one of the expansion's ultimates. */
    public void onPlan(MinecraftClient client, UltimatePlanPayload payload) {
        UltimateKind kind = UltimateKind.byIndex(payload.kind());
        AbilityVfx<?> ability = kind == null ? null : abilities.get(kind);
        if (ability != null && client.world != null) {
            ability.onPlan(payload, VfxDirector.get().now());
        }
    }

    /** Plays a stage's particles and sounds from the ability's profile. */
    private static void play(UltimateKind kind, UltimateStage stage, UltimateStagePayload payload,
                             @Nullable Entity caster) {
        VfxProfile profile = profile(kind);
        String key = stage.key();
        if (profile.stage(key).isEmpty()) {
            return;
        }
        Vec3d at = new Vec3d(payload.x(), payload.y(), payload.z());
        Vec3d direction = new Vec3d(payload.dirX(), payload.dirY(), payload.dirZ());
        float power = stage == UltimateStage.OCEAN_BREAK || stage == UltimateStage.GATE_JUDGMENT
                || stage == UltimateStage.HEAVEN_DIVINE_IMPACT || stage == UltimateStage.HANDS_CRUSH ? 2.0f : 1.0f;
        VfxSubject subject = new VfxSubject(null, at, null, null, direction, Math.max(1.0f, payload.value()), power,
                PerformanceManager.Priority.SPECIAL, caster, null);
        VfxDirector.get().startStage(profile, key, subject);
    }

    private void tick(MinecraftClient client) {
        if (client.world == null || client.isPaused()) {
            return;
        }
        ExpansionFx.newTick();
        float now = VfxDirector.get().now();
        for (AbilityVfx<?> ability : abilities.values()) {
            ability.tick(client, now);
        }
        hands.forgetGone();
    }

    private void frame() {
        float now = VfxDirector.get().now();
        for (AbilityVfx<?> ability : abilities.values()) {
            ability.frame(now);
        }
    }

    /** How far an entity has its arm raised for one of the expansion's casts, 0..1. */
    public float castingPose(int entityId, float now) {
        float best = 0.0f;
        for (AbilityVfx<?> ability : abilities.values()) {
            best = Math.max(best, ability.castingPose(entityId, now));
        }
        return best;
    }

    /** Whether a profile is one of the expansion's (its sounds follow the ultimates' volume setting). */
    public boolean isOwn(VfxProfile profile) {
        for (UltimateKind kind : abilities.keySet()) {
            if (profile == profile(kind)) {
                return true;
            }
        }
        return false;
    }

    /** Casts staged now, all four abilities together. */
    public int count() {
        int total = 0;
        for (AbilityVfx<?> ability : abilities.values()) {
            total += ability.count();
        }
        return total;
    }

    /** How many casts of an ability this client has seen start since it joined the world. */
    public int started(UltimateKind kind) {
        return started.getOrDefault(kind, 0);
    }

    /** Forgets everything (leaving the world). */
    public void clear() {
        for (AbilityVfx<?> ability : abilities.values()) {
            ability.clear();
        }
        hands.clearHands();
        started.clear();
    }

    private static VfxProfile profile(UltimateKind kind) {
        return VfxDirector.get().profile("ultimate/" + kind.id());
    }
}
