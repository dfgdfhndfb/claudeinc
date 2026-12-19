package com.example.bubblegun.client.vfx;

import com.example.bubblegun.client.fx.FxCurve;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxQuality;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A projectile's whole look, from {@code assets/bubblegun/vfx/projectile/<id>.json} (docs/ranger/VFX.md section
 * 4): its palette, how its model moves, the shells drawn round it, its layered trail, and what plays in each phase
 * of its life. Immutable and shared by every projectile using it.
 *
 * @param id        the profile's id ({@code ember_bubble_bow}, {@code base/bubble})
 * @param archetype what kind of projectile it is ({@code bubble}, {@code piercing}, ...), for tools and fallbacks
 * @param palette   named colours, ARGB
 * @param model     how the model moves in flight
 * @param shells    shells drawn round the model, innermost last
 * @param trail     its trail
 * @param phases    what plays in each phase it dresses
 * @param stages    what plays in each named stage (special attacks' moments: {@code pillar}, {@code portal_open})
 */
public record VfxProfile(String id, String archetype, Map<String, Integer> palette, ModelMotion model,
                         List<Shell> shells, Trail trail, Map<VfxPhase, List<VfxCue>> phases,
                         Map<String, List<VfxCue>> stages) {

    /** A profile with nothing in it: the model as made, no trail, nothing played. */
    public static final VfxProfile EMPTY = new VfxProfile("empty", "none", Map.of(), ModelMotion.STILL, List.of(),
            Trail.NONE, Map.of(), Map.of());

    /** Copies everything so the profile cannot change. */
    public VfxProfile {
        palette = Map.copyOf(palette);
        shells = List.copyOf(shells);
        EnumMap<VfxPhase, List<VfxCue>> copy = new EnumMap<>(VfxPhase.class);
        phases.forEach((phase, cues) -> copy.put(phase, List.copyOf(cues)));
        phases = copy.isEmpty() ? Map.of() : Collections.unmodifiableMap(copy);
        Map<String, List<VfxCue>> named = new LinkedHashMap<>();
        stages.forEach((name, cues) -> named.put(name, List.copyOf(cues)));
        stages = Collections.unmodifiableMap(named);
    }

    /** What plays in a named stage, or nothing. */
    public List<VfxCue> stage(String name) {
        return stages.getOrDefault(name, List.of());
    }

    /**
     * What plays in a phase: its own cues, or those of the phase standing in for it ({@link VfxPhase#fallback}),
     * or none.
     */
    public List<VfxCue> cues(VfxPhase phase) {
        VfxPhase current = phase;
        while (current != null) {
            List<VfxCue> cues = phases.get(current);
            if (cues != null && !cues.isEmpty()) {
                return cues;
            }
            current = current.fallback();
        }
        return List.of();
    }

    /** Whether the profile dresses this phase itself (not through a stand-in). */
    public boolean dresses(VfxPhase phase) {
        List<VfxCue> cues = phases.get(phase);
        return cues != null && !cues.isEmpty();
    }

    /** A colour of this profile's palette. */
    public int color(VfxTint tint) {
        return tint.resolve(palette);
    }

    /** A colour of this profile's palette at a moment (the rainbow moves with time). */
    public int color(VfxTint tint, double time) {
        return tint.resolve(palette, time);
    }

    /**
     * How the projectile's model moves in flight, on top of its flight.
     *
     * @param scale       its size against the model as made
     * @param wobble      how far it squashes and stretches, share of its size
     * @param wobbleHertz how often it wobbles, per second
     * @param spin        how fast it turns round its flight, degrees per second
     */
    public record ModelMotion(float scale, float wobble, float wobbleHertz, float spin) {
        /** The model as made, still. */
        public static final ModelMotion STILL = new ModelMotion(1.0f, 0.0f, 0.0f, 0.0f);
    }

    /**
     * A shell drawn round the projectile: a sphere of its own material that wobbles, pulses and turns.
     *
     * @param radius   blocks
     * @param material how it is drawn
     * @param tint     its colour
     * @param alpha    how opaque it is, 0..1
     * @param wobble   how far it squashes and stretches, share of its radius
     * @param hertz    how often it wobbles or pulses, per second
     * @param pulse    how far it swells, share of its radius
     * @param spin     how fast its surface turns, degrees per second
     */
    public record Shell(float radius, FxEffect.Material material, VfxTint tint, float alpha, float wobble,
                        float hertz, float pulse, float spin) {
    }

    /**
     * A trail: the path the projectile flew, drawn in layers that fade at their own pace.
     *
     * @param length   how far back the trail reaches, seconds of flight
     * @param layers   its layers, drawn in order
     * @param emitters effects running along with the projectile for its whole flight
     */
    public record Trail(float length, List<TrailLayer> layers, List<VfxCue> emitters) {
        /** No trail. */
        public static final Trail NONE = new Trail(0.0f, List.of(), List.of());

        /** Copies the lists so the trail cannot change. */
        public Trail {
            layers = List.copyOf(layers);
            emitters = List.copyOf(emitters);
        }
    }

    /**
     * One layer of a trail.
     *
     * @param kind       what it is
     * @param width      its width along the trail, blocks, from its head (0) to its tail (1)
     * @param tint       its colour
     * @param alpha      how opaque it is at its head, 0..1
     * @param fade       how long a point of it lasts once left behind, seconds
     * @param material   how it is drawn
     * @param count      bands: how many twist round the path
     * @param radius     bands: how far from the path they run, blocks
     * @param twist      bands: how fast they turn round it, degrees per second of flight
     * @param every      afterimages: how often a copy of the projectile is left behind, seconds
     * @param minQuality the lowest quality setting it is drawn at
     */
    public record TrailLayer(LayerKind kind, FxCurve width, VfxTint tint, float alpha, float fade,
                             FxEffect.Material material, int count, float radius, float twist, float every,
                             FxQuality minQuality) {
    }

    /** What a trail layer is. */
    public enum LayerKind {
        /** A thin bright line along the path. */
        CORE,
        /** A wide soft ribbon round it. */
        SHEATH,
        /** Thin ribbons twisting round the path. */
        BANDS,
        /** Fading copies of the projectile left behind it. */
        AFTERIMAGE
    }
}
