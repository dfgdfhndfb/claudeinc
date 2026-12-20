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
