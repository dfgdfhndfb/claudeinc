package com.example.bubblegun.ultimate.core;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The moments of an ultimate that the server tells clients about. Clients stage each one from the ability's effects
 * profile, where the stage's name (lower case) is the key of its cues; between stages they work out everything else
 * (where the meteor is, how big the singularity has grown) from the timings the cast came with.
 */
public enum UltimateStage {

    /** The caster starts it. At the caster's eyes, along their view. */
    CAST,
    /** Bubble Apocalypse: the caster gathers power. At their feet; value: how long, seconds. */
    PREPARE,
    /** Bubble Apocalypse: the target is marked. On the ground; value: the blast radius. */
    MARK,
    /** Bubble Apocalypse: the meteor forms in the sky. At its centre; value: its radius. */
    FORM,
    /** Bubble Apocalypse: the meteor starts to fall. At its start, along its fall; value: how long, seconds. */
    FALL,
    /** Bubble Apocalypse: the meteor is about to land. Where it lands; value: the blast radius. */
    APPROACH,
    /** Bubble Apocalypse: the main blast. Where it landed; value: the blast radius. */
    IMPACT,
    /** The first cascade flies out. At its centre; index: how many. */
    SHATTER_LAUNCH,
    /** A large cascade bubble bursts. Where; along the surface normal; value: its size. */
    SHATTER_HIT,
    /** Small cascade bubbles fly out of a burst. Where; index: how many. */
    MULTIPLY_LAUNCH,
    /** A small cascade bubble bursts. Where; along the surface normal; value: its size. */
    MULTIPLY_HIT,
    /** A tiny bubble of the final swarm pops (clients time these themselves from the swarm's flights). */
    BLOOM_HIT,
    /** Soap spills out over the ground. Where; value: how far it will spread. */
    SPILL,
    /** Foam settles and the ability fades. At its centre; value: the area's radius. */
    SETTLE,
    /** Abyssal Singularity: the seed appears. At its centre. */
    SEED,
    /** Abyssal Singularity: it swells. At its centre; value: its radius. */
    GROW,
    /** Abyssal Singularity: it pulls. At its centre; value: the pull radius. */
    PULL,
    /** Abyssal Singularity: it collapses. At its centre; value: its radius before. */
    COLLAPSE,
    /** Abyssal Singularity: it erupts. At its centre; value: the blast radius. */
    ERUPTION,
    /** Abyssal Singularity: what is left glows and fades. At its centre; value: the area's radius. */
    RESIDUE,
    /**
     * Ocean God: the caster calls the ocean: a ring of water glyphs under them, drops and ribbons circling, small
     * jets out of the ground. At their feet, along the wave's heading; value: how long, seconds.
     */
    OCEAN_AWAKEN,
    /**
     * Ocean God: the Ocean Gate forms, an arched mass of held water over where the wave starts. At its centre,
     * along the wave's heading; value: the wave's width.
     */
    OCEAN_GATE,
    /**
     * Ocean God: the wave breaks out of the gate and rolls forward. At its start, along its heading; value: how far
     * it will roll if nothing stops it. Clients move its front with the cast's timings until {@link #OCEAN_BREAK}.
     */
    OCEAN_SURGE,
    /**
     * Ocean God: the wave rears, arches and crashes down (it reached its end or hit an obstacle). Where its front
     * stopped, along its heading; value: the crash's radius.
     */
    OCEAN_BREAK,
    /** Ocean God: a secondary jet of water bursts out of the ground. Where; index: which; value: its radius. */
    OCEAN_JET,
    /**
     * Gate of a Thousand Bubbles: an attack pattern begins (the portals' layout and opening times come from the
     * plan, {@code ThousandGatePlan}). At the target; index: the pattern ({@code GateMode} ordinal); value: how long,
     * seconds.
     */
    GATE_PATTERN,
    /** Gate of a Thousand Bubbles: every portal charges for the final volley. At the target; value: how long, s. */
    GATE_CHARGE,
    /** Gate of a Thousand Bubbles: the synchronized final volley. At the target; index: how many shots. */
    GATE_JUDGMENT,
    /** Heaven's Drop: the dome appears over the area. At its centre; value: its radius. */
    HEAVEN_DOME,
    /** Heaven's Drop: lights inside the dome turn into meteor cores. At the dome's centre; value: how long, s. */
    HEAVEN_ALIGN,
    /**
     * Heaven's Drop: a wave of meteors is under way; its meteors (where, when, how big) come in a plan payload.
     * At the area's centre; index: the wave (from 0).
     */
    HEAVEN_WAVE,
    /** Heaven's Drop: the final meteor gathers in the dome's centre. There; value: its radius; index: ticks. */
    HEAVEN_DIVINE_FORM,
    /** Heaven's Drop: the final meteor falls. From the dome's centre, along its fall; value: how long, seconds. */
    HEAVEN_DIVINE_FALL,
    /** Heaven's Drop: the final meteor lands. Where; value: the blast's radius. */
    HEAVEN_DIVINE_IMPACT,
    /**
     * Hands of the Abyss: dark circles open under the chosen foes (the hands themselves are entities, drawn from
     * their own state). At the area's centre; index: how many hands; value: the area's radius.
     */
    HANDS_MARK,
    /** Hands of the Abyss: every hand gathers on the centre for the final clutch. There; value: the radius. */
    HANDS_CLUTCH,
    /** Hands of the Abyss: the hands close together: a shock wave of water. At the centre; value: its radius. */
    HANDS_CRUSH,
    /** It is over (or was stopped): clients let its effects fade. */
    END;

    private static final UltimateStage[] VALUES = values();

    /** The stage with this index, or null. */
    @Nullable
    public static UltimateStage byIndex(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : null;
    }

    /** The key of the stage's cues in an effects profile. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
