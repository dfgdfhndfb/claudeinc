package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.client.fx.BubbleFX;
import com.example.bubblegun.client.fx.FxParams;
import com.example.bubblegun.client.fx.FxQuality;
import com.example.bubblegun.client.fx.game.FxEngine;
import com.example.bubblegun.client.vfx.EffectPool;
import com.example.bubblegun.client.vfx.PerformanceManager;
import com.example.bubblegun.client.vfx.SoundCueSystem;
import com.example.bubblegun.client.vfx.VfxCue;
import com.example.bubblegun.client.vfx.VfxPhase;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxTimeline;
import com.example.bubblegun.visual.VisualConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Plays profile phases in the world: starts a pooled {@link VfxTimeline} per phase, advances them every frame, and
 * turns their cues into BubbleFX effects and sounds at the right place, sized and tinted as the profile says, within
 * the quality setting's budget ({@link PerformanceManager}) and the sound mix ({@link SoundCueSystem}).
 */
@Environment(EnvType.CLIENT)
public final class VfxDirector {

    /** A struck creature never makes an impact bigger than this (so a boss is not hidden by its own hit). */
    public static final float IMPACT_MAX_SCALE = 2.5f;
    /** Each repeat of a rainbow cue moves this far round the rainbow, seconds of its turning. */
    private static final float RAINBOW_STEP = 0.28f;
    /** Timelines kept for reuse. */
    private static final int POOL_CAPACITY = 256;
    /** How long an effect that follows a projectile or a creature rides on it, seconds. */
    public static final float FOLLOW_SECONDS = 1.5f;
    /** The most effects riding on things at once. */
    private static final int MAX_FOLLOWERS = 256;

    /** An effect riding on an entity until a moment. */
    private record Follower(Entity entity, Identifier effect, float until) {
    }

    private static final VfxDirector INSTANCE = new VfxDirector();

    private final EffectPool<VfxTimeline<VfxSubject>> pool = new EffectPool<>("timelines", VfxTimeline::new,
            VfxTimeline::clear, POOL_CAPACITY);
    private final List<VfxTimeline<VfxSubject>> active = new ArrayList<>();
    private final PerformanceManager performance = new PerformanceManager(FxQuality.HIGH);
    private final SoundCueSystem sounds = new SoundCueSystem();
    private final Map<Identifier, SoundEvent> soundEvents = new HashMap<>();
    private final VfxTimeline.Sink<VfxSubject> sink = this::play;
    private Map<String, VfxProfile> profiles = Map.of();
    /** Special attacks' and ultimates' effects are seen from this many times the usual range. */
    private static final float SPECIAL_REACH = 2.0f;
    /** Effects riding on a projectile or a struck creature, let go of after {@link #FOLLOW_SECONDS}. */
    private final List<Follower> followers = new ArrayList<>();
    private long started;
    private float now;

    private ToDoubleFunction<VfxProfile> volumeScale = profile -> 1.0;
    private ToDoubleFunction<VfxProfile> densityScale = profile -> 1.0;

    private VfxDirector() {
    }

    /** The director. */
    public static VfxDirector get() {
        return INSTANCE;
    }

    /** Replaces the loaded profiles (resource reload). Playing phases keep the profile they started with. */
    public void setProfiles(Map<String, VfxProfile> loaded) {
        profiles = Map.copyOf(loaded);
    }

    /** A profile by id, or {@link VfxProfile#EMPTY}. */
    public VfxProfile profile(String id) {
        return profiles.getOrDefault(id, VfxProfile.EMPTY);
    }

    /** Whether a profile with this id is loaded. */
    public boolean has(String id) {
        return profiles.containsKey(id);
    }

    /** How many profiles are loaded. */
    public int profileCount() {
        return profiles.size();
    }

    /**
     * Starts a phase of a profile for a subject (or nothing, if the profile does not dress it or the budget is
     * full of more important effects).
     */
    public void start(VfxProfile profile, VfxPhase phase, VfxSubject subject) {
        if (profile.cues(phase).isEmpty()) {
            return;
        }
        VfxTimeline<VfxSubject> timeline = admit(subject);
        if (timeline != null) {
            timeline.start(profile, phase, subject, now, subject.power(), FxEngine.get().settings().quality());
            run(timeline);
        }
    }

    /** Starts a named stage of a profile ({@link VfxProfile#stage}) for a subject, like {@link #start}. */
    public void startStage(VfxProfile profile, String stage, VfxSubject subject) {
        if (profile.stage(stage).isEmpty()) {
            return;
        }
        VfxTimeline<VfxSubject> timeline = admit(subject);
        if (timeline != null) {
            timeline.startStage(profile, stage, subject, now, subject.power(), FxEngine.get().settings().quality());
            run(timeline);
        }
    }

    /** A pooled timeline for a new phase within the budget (making room if it may), or null if refused. */
    @Nullable
    private VfxTimeline<VfxSubject> admit(VfxSubject subject) {
        performance.setQuality(FxEngine.get().settings().quality());
        PerformanceManager.Admission admission = performance.admit(subject.priority(), active.size(),
                performance.budget().timelines(), lowestPriority());
        if (admission == PerformanceManager.Admission.REFUSE) {
            return null;
        }
        if (admission == PerformanceManager.Admission.EVICT_LOWEST) {
            evictLowest();
        }
        return pool.acquire();
    }

    /** Plays what is due at once and keeps the timeline running if anything is left. */
    private void run(VfxTimeline<VfxSubject> timeline) {
        active.add(timeline);
        if (timeline.advance(now, sink)) {
            active.remove(active.size() - 1);
            pool.release(timeline);
        }
    }

    /** Advances every phase playing; call once a frame. */
    public void frame(MinecraftClient client, float tickDelta) {
        long begin = System.nanoTime();
        ClientWorld world = client.world;
        if (world == null) {
            clear();
            return;
        }
        if (started == 0L) {
            started = world.getTime();
        }
        now = (world.getTime() - started + tickDelta) / 20.0f;
        for (int index = active.size() - 1; index >= 0; index--) {
            VfxTimeline<VfxSubject> timeline = active.get(index);
            if (timeline.advance(now, sink)) {
                active.remove(index);
                pool.release(timeline);
            }
        }
        for (int index = followers.size() - 1; index >= 0; index--) {
            Follower follower = followers.get(index);
            if (now >= follower.until() || follower.entity().isRemoved()) {
                FxEngine.get().detach(follower.entity(), follower.effect());
                followers.remove(index);
            }
        }
        ProjectileTrailRenderer.get().frame(now, tickDelta);
        performance.recordFrame(System.nanoTime() - begin);
    }

    /** Stops the phases a source started (a cancelled charge, a shooter who left), all of them or one phase. */
    public void stop(Entity source, @Nullable VfxPhase phase) {
        for (int index = active.size() - 1; index >= 0; index--) {
            VfxTimeline<VfxSubject> timeline = active.get(index);
            VfxSubject subject = timeline.subject();
            if (subject != null && subject.source() == source && (phase == null || timeline.phase() == phase)) {
                active.remove(index);
                pool.release(timeline);
            }
        }
    }

    /** Stops everything (a world change or disconnect); every timeline goes back to the pool. */
    public void clear() {
        for (VfxTimeline<VfxSubject> timeline : active) {
            pool.release(timeline);
        }
        active.clear();
        followers.clear();
        ProjectileTrailRenderer.get().clear();
        sounds.clear();
        started = 0L;
        now = 0.0f;
    }

    /** The budget and frame measurements. */
    public PerformanceManager performance() {
        return performance;
    }

    /** The pooled timelines. */
    public EffectPool<VfxTimeline<VfxSubject>> pool() {
        return pool;
    }

    /** The clock phases and trails run on, seconds since the world was joined (pauses with the game). */
    public float now() {
        return now;
    }

    /** Phases playing now. */
    public int activeCount() {
        return active.size();
    }

    /** The sound mix. */
    public SoundCueSystem sounds() {
        return sounds;
    }

    /** One line for the stats command and the profiling log. */
    public String describe() {
        return String.format(Locale.ROOT,
                "profiles %d, phases %d (pool: %d lent, %d free, %d made, %d reused), trails %d (paths: %d lent, "
                        + "%d free), refused %d, evicted %d, sounds %d played %d merged %d dropped, "
                        + "%.3f ms avg %.3f ms worst",
                profiles.size(), active.size(), pool.inUse(), pool.free(), pool.created(), pool.reused(),
                ProjectileTrailRenderer.get().count(), ProjectileTrailRenderer.get().paths().inUse(),
                ProjectileTrailRenderer.get().paths().free(),
                performance.refused(), performance.evicted(), sounds.played(), sounds.merged(), sounds.dropped(),
                performance.averageMillis(), performance.worstMillis());
    }

    private void play(VfxTimeline<VfxSubject> timeline, VfxCue cue, int occurrence) {
        VfxSubject subject = timeline.subject();
        if (subject == null) {
            return;
        }
        Vec3d at = subject.position(cue.follow());
        PerformanceManager.Detail detail = performance.detail(distanceToCamera(at), subject.priority());
        if (detail == PerformanceManager.Detail.MINIMAL && cue.minQuality() != FxQuality.LOW) {
            return;
        }
        VfxProfile profile = timeline.profile();
        if (cue.fx() != null) {
            Identifier id = Identifier.tryParse(cue.fx());
            if (id != null) {
                FxParams params = FxParams.DEFAULT.withScale(cue.scale() * sizeFactor(cue, subject, timeline))
                        .withTint(profile.color(cue.tint(), now + occurrence * RAINBOW_STEP))
                        .withStrength(cue.strength())
                        .withDensity(density(profile));
                Vec3d facing = subject.direction();
                if (facing.lengthSquared() > 1.0e-6) {
                    params = params.withDirection((float) facing.x, (float) facing.y, (float) facing.z);
                }
                Entity carrier = carrier(cue.follow(), subject);
                if (carrier != null && followers.size() < MAX_FOLLOWERS
                        && FxEngine.get().attach(carrier, id, params) != null) {
                    followers.add(new Follower(carrier, id, now + FOLLOW_SECONDS));
                } else if (subject.priority() == PerformanceManager.Priority.SPECIAL) {
                    // Set pieces (special attacks, ultimates) are seen from twice as far.
                    FxEngine.get().spawn(id, at, params, SPECIAL_REACH);
                } else {
                    BubbleFX.spawn(id, at, params);
                }
            }
        }
        if (cue.sound() != null) {
            playSound(cue, at, subject, profile);
        }
    }

    /**
     * Sets how loud each profile's sounds are on top of their cues' own volumes (1 for most; a feature with its
     * own volume setting, like the ultimates, answers for its profiles).
     */
    public void setVolumeScale(ToDoubleFunction<VfxProfile> scale) {
        volumeScale = scale == null ? profile -> 1.0 : scale;
    }

    /**
     * Sets how many of each profile's particles are emitted on top of the effects quality (1 for most; a feature
     * with its own intensity setting, like the expansion's ultimates, answers for its profiles).
     */
    public void setDensityScale(ToDoubleFunction<VfxProfile> scale) {
        densityScale = scale == null ? profile -> 1.0 : scale;
    }

    /** A profile's particle density, 0 to 1 (anything else from the scale is clamped). */
    private float density(VfxProfile profile) {
        double scale = densityScale.applyAsDouble(profile);
        return Double.isFinite(scale) ? (float) Math.max(0.0, Math.min(1.0, scale)) : 1.0f;
    }

    private void playSound(VfxCue cue, Vec3d at, VfxSubject subject, VfxProfile profile) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        Identifier id = Identifier.tryParse(cue.sound());
        if (world == null || id == null || VisualConfig.get().effectsVolume() <= 0.0f) {
            return;
        }
        SoundCueSystem.Decision decision = sounds.ask(cue.sound(), at.x, at.y, at.z, subject.priority(),
                System.nanoTime() / 1_000_000L);
        if (!decision.play()) {
            return;
        }
        world.playSound(at.x, at.y, at.z, soundEvents.computeIfAbsent(id, SoundEvent::of), SoundCategory.PLAYERS,
                (float) (cue.volume() * decision.volume() * volumeScale.applyAsDouble(profile)), cue.pitch(), false);
    }

    /** The entity an effect rides on: the live projectile or struck creature it follows, or null to stay put. */
    @Nullable
    private static Entity carrier(VfxCue.Follow follow, VfxSubject subject) {
        Entity entity = switch (follow) {
            case PROJECTILE -> subject.projectile();
            case TARGET -> subject.target();
            case MUZZLE, NONE -> null;
        };
        return entity != null && !entity.isRemoved() ? entity : null;
    }

    private static float sizeFactor(VfxCue cue, VfxSubject subject, VfxTimeline<VfxSubject> timeline) {
        return switch (cue.scaleBy()) {
            case NONE -> 1.0f;
            case CHARGE, POWER -> 0.45f + 0.55f * Math.min(2.0f, subject.strength());
            case TARGET_SIZE -> Math.max(0.6f, Math.min(IMPACT_MAX_SCALE, subject.targetSize()));
        };
    }

    private static float distanceToCamera(Vec3d at) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera() == null) {
            return 0.0f;
        }
        return (float) client.gameRenderer.getCamera().getPos().distanceTo(at);
    }

    private PerformanceManager.Priority lowestPriority() {
        PerformanceManager.Priority lowest = PerformanceManager.Priority.SPECIAL;
        for (VfxTimeline<VfxSubject> timeline : active) {
            VfxSubject subject = timeline.subject();
            if (subject != null && subject.priority().ordinal() < lowest.ordinal()) {
                lowest = subject.priority();
            }
        }
        return lowest;
    }

    /** Stops the oldest of the lowest-priority phases playing. */
    private void evictLowest() {
        PerformanceManager.Priority lowest = lowestPriority();
        for (int index = 0; index < active.size(); index++) {
            VfxSubject subject = active.get(index).subject();
            if (subject == null || subject.priority() == lowest) {
                VfxTimeline<VfxSubject> timeline = active.remove(index);
                pool.release(timeline);
                return;
            }
        }
    }
}
