package com.example.bubblegun.client.anim.motion;

import com.example.bubblegun.client.anim.Ease;
import com.example.bubblegun.client.anim.Track;

/**
 * Timing of the soap film bubbles (the blower's bubbles and the Soap Strike bubble): how they tear off the ring,
 * settle, shiver before popping and burst into a cluster. The surface itself is drawn by {@code BubbleShell};
 * this class says how strongly it wobbles, trembles, pulls and shrinks at each moment.
 */
public final class BubbleMotion {

    /**
     * A bubble floating after release.
     *
     * @param detach      how far it has torn off the ring, 0..1
     * @param wobble      slow surface waves, as a share of the radius
     * @param pull        how far the film is still pulled towards the ring, as a share of the radius
     * @param neckWidth   width of the film neck relative to its full width
     * @param neckPinch   how thin the neck is in its middle, 0..1 (it snaps at the end)
     */
    public record Floating(float detach, float wobble, float pull, float neckWidth, float neckPinch) {
    }

    /**
     * The shiver of a bubble about to pop.
     *
     * @param shrink  share of the radius lost
     * @param wobble  slow surface waves
     * @param tremble fast surface shiver
     * @param shimmer extra rainbow swirl
     * @param alpha   film opacity factor
     * @param flash   white flash of the film
     */
    public record Omen(float shrink, float wobble, float tremble, float shimmer, float alpha, float flash) {
    }

    /**
     * One little bubble of a burst.
     *
     * @param spread how far out it has flown, as a share of its full flight
     * @param rise   how far it has drifted up, as a share of its full rise
     * @param scale  its size relative to its starting size
     * @param tremble surface shiver (it shivers just before popping)
     */
    public record Droplet(float spread, float rise, float scale, float tremble) {
    }

    /**
     * The bubble still on the blower.
     *
     * @param wobble  slow surface waves
     * @param tremble fast surface shiver
     */
    public record Held(float wobble, float tremble) {
    }

    /** Settling after release: big waves at first, calming down (over the settle time, 0..1). */
    private static final Track SETTLE = Track.builder().key(0, 1.0f).key(0.35f, 0.42f).key(1.0f, 0.0f).build();
    private static final float SETTLE_WOBBLE = 0.08f;
    private static final float SETTLE_TICKS = 20.0f;
    /** A blown bubble's own calm waves: more for bigger ones. */
    private static final float BASE_WOBBLE = 0.025f;
    private static final float SIZE_WOBBLE = 0.015f;
    private static final float MAX_PULL = 0.35f;
    /** A bubble just starting on the blower shivers this much, calming over these ticks. */
    private static final float HELD_START_TREMBLE = 0.06f;
    private static final float HELD_SETTLE_TICKS = 10.0f;

    private BubbleMotion() {
    }

    /**
     * A blown bubble after release.
     *
     * @param age         ticks since release, with the frame's fraction
     * @param detachTicks ticks the tear-off takes
     * @param size        bubble size 0..1 of the biggest possible
     */
    public static Floating floating(float age, float detachTicks, float size) {
        float detach = Ease.SINE_IN_OUT.apply(age / Math.max(1.0e-3f, detachTicks));
        float settle = SETTLE.sample(age / SETTLE_TICKS);
        float wobble = BASE_WOBBLE + SIZE_WOBBLE * size + SETTLE_WOBBLE * settle;
        float clinging = 1.0f - detach;
        return new Floating(detach, wobble, MAX_PULL * clinging * clinging, 1.0f - 0.6f * detach,
                Math.min(0.95f, detach * 1.1f));
    }

    /**
     * A bubble about to pop: it shrinks, shivers harder and harder and flashes.
     *
     * @param progress 0 when the omen starts, 1 at the pop
     * @param ticks    ticks into the omen, with the frame's fraction (drives the flashing)
     */
    public static Omen omen(float progress, float ticks) {
        float p = Math.max(0.0f, Math.min(1.0f, progress));
        float building = Ease.QUAD_IN.apply(p);
        return new Omen(0.12f * building, 0.03f, 0.03f + 0.08f * Ease.SINE_IN.apply(p), 1.5f * p,
                1.0f + 0.3f * p, 0.6f * building * (float) Math.sin(ticks * 7.0f));
    }

    /**
     * The bubble still on the blower: it shivers as it forms, then wobbles more the bigger it grows.
     *
     * @param ticks  ticks of blowing, with the frame's fraction
     * @param growth how far it has grown, 0..1
     */
    public static Held held(float ticks, float growth) {
        float forming = 1.0f - Ease.QUAD_OUT.apply(ticks / HELD_SETTLE_TICKS);
        float wobble = 0.015f + 0.02f * growth + 0.03f * growth * growth;
        float tremble = HELD_START_TREMBLE * forming + 0.012f * growth;
        return new Held(wobble, tremble);
    }

    /**
     * One little bubble of a burst over its life: it shoots out fast and slows down, drifts up more and more,
     * shrinks a little and shivers just before it pops.
     *
     * @param life 0 at the burst, 1 when this little bubble pops
     */
    public static Droplet droplet(float life) {
        float l = Math.max(0.0f, Math.min(1.0f, life));
        return new Droplet(Ease.QUAD_OUT.apply(l), Ease.QUAD_IN.apply(l), 1.0f - 0.3f * l,
                l > 0.85f ? 0.12f * Ease.SINE_OUT.apply((l - 0.85f) / 0.15f) : 0.0f);
    }
}
