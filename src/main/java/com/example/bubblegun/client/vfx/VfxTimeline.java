package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxQuality;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One phase of a profile playing out: hands each cue to a {@link Sink} when it is due, repeats included, and ends
 * once every cue has played or {@link #MAX_PHASE_SECONDS} have passed, whichever is first. Nothing plays forever.
 *
 * <p>Timelines are reused ({@link EffectPool}): {@link #start} readies one for a phase, {@link #clear} lets go of
 * everything it held. A timeline carries what it plays for (a projectile, a point, a special attack) as its
 * {@code subject}, so the sink knows where to play a cue.
 *
 * @param <S> what the timeline plays for
 */
public final class VfxTimeline<S> {

    /** No phase lasts longer than this, seconds; its cues later than this never play. */
    public static final float MAX_PHASE_SECONDS = 15.0f;
    /** No cue plays more often than this. */
    public static final int MAX_REPEATS = 200;
    /** The shortest gap between a cue's repeats, seconds. */
    public static final float MIN_REPEAT = 0.02f;

    /** Receives cues as they fall due. */
    @FunctionalInterface
    public interface Sink<S> {
        /**
         * A cue is due.
         *
         * @param timeline   the timeline playing it (its subject, profile, phase and power)
         * @param cue        the cue
         * @param occurrence which play of it this is, from 0
         */
        void play(VfxTimeline<S> timeline, VfxCue cue, int occurrence);
    }

    private VfxProfile profile = VfxProfile.EMPTY;
    @Nullable
    private VfxPhase phase;
    @Nullable
    private String stage;
    private List<VfxCue> cues = List.of();
    @Nullable
    private S subject;
    private float startTime;
    private float power;
    private float end;
    private int[] played = new int[8];
    private boolean finished = true;

    /**
     * Readies the timeline for a phase of a profile.
     *
     * @param profile the profile
     * @param phase   the phase to play (or the one standing in for it)
     * @param subject what it plays for
     * @param now     the time it starts, seconds on any steady clock
     * @param power   the shot's power, 0..1 or more (sizes cues scaled by power or charge)
     * @param quality the quality setting: cues above it are skipped
     */
    public void start(VfxProfile profile, VfxPhase phase, S subject, float now, float power, FxQuality quality) {
        start(profile, phase, null, profile.cues(phase), subject, now, power, quality);
    }

    /** Readies the timeline for a named stage of a profile ({@link VfxProfile#stage}); its phase is null. */
    public void startStage(VfxProfile profile, String stage, S subject, float now, float power, FxQuality quality) {
        start(profile, null, stage, profile.stage(stage), subject, now, power, quality);
    }

    private void start(VfxProfile profile, @Nullable VfxPhase phase, @Nullable String stage, List<VfxCue> playing,
                       S subject, float now, float power, FxQuality quality) {
        this.profile = profile;
        this.phase = phase;
        this.stage = stage;
        this.cues = playing;
        this.subject = subject;
        this.startTime = Float.isFinite(now) ? now : 0.0f;
        this.power = Float.isFinite(power) ? Math.max(0.0f, power) : 0.0f;
        if (played.length < cues.size()) {
            played = new int[Math.max(cues.size(), played.length * 2)];
        }
        float last = 0.0f;
        for (int index = 0; index < cues.size(); index++) {
            VfxCue cue = cues.get(index);
            boolean plays = cue.playsAt(quality);
            played[index] = plays ? 0 : cue.repeatTimes();
            if (plays) {
                last = Math.max(last, Math.min(MAX_PHASE_SECONDS, cue.end()));
            }
        }
        this.end = last;
        this.finished = false;
    }

    /**
     * Plays every cue that has fallen due by {@code now}, in the order they fell due within each cue.
     *
     * @return whether the timeline has finished (nothing more will play)
     */
    public boolean advance(float now, Sink<S> sink) {
        if (finished) {
            return true;
        }
        float elapsed = Float.isFinite(now) ? now - startTime : MAX_PHASE_SECONDS;
        boolean pending = false;
        for (int index = 0; index < cues.size(); index++) {
            VfxCue cue = cues.get(index);
            while (played[index] < cue.repeatTimes() && cue.timeOf(played[index]) <= elapsed
                    && cue.timeOf(played[index]) <= MAX_PHASE_SECONDS) {
                int occurrence = played[index]++;
                sink.play(this, cue, occurrence);
            }
            if (played[index] < cue.repeatTimes() && cue.timeOf(played[index]) <= MAX_PHASE_SECONDS) {
                pending = true;
            }
        }
        finished = !pending || elapsed >= MAX_PHASE_SECONDS;
        return finished;
    }

    /** Stops it: nothing more plays. */
    public void cancel() {
        finished = true;
    }

    /** Lets go of everything it held, for reuse. */
    public void clear() {
        profile = VfxProfile.EMPTY;
        phase = null;
        stage = null;
        cues = List.of();
        subject = null;
        finished = true;
        power = 0.0f;
        end = 0.0f;
    }

    /** Whether nothing more will play. */
    public boolean finished() {
        return finished;
    }

    /** The profile it plays. */
    public VfxProfile profile() {
        return profile;
    }

    /** The phase it plays, or null for a named stage. */
    @Nullable
    public VfxPhase phase() {
        return phase;
    }

    /** The named stage it plays, or null for a phase. */
    @Nullable
    public String stage() {
        return stage;
    }

    /** What it plays for, or null once cleared. */
    @Nullable
    public S subject() {
        return subject;
    }

    /** The shot's power it was started with. */
    public float power() {
        return power;
    }

    /** How long it runs, seconds from its start (its last cue). */
    public float length() {
        return end;
    }

    /** When it started. */
    public float startTime() {
        return startTime;
    }
}
