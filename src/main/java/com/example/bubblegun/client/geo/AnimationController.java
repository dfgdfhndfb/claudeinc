package com.example.bubblegun.client.geo;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The animations playing on one creature or item drawn with one model: a base animation that cross-fades into the
 * next one played, and named additive layers on top (a recoil over the idle sway, say), each with a weight and a
 * speed that can follow an {@link AnimationParameters} value.
 *
 * <p>Time only moves in {@link #tick}, called once per game tick with the tick's length (never while the game is
 * paused, so nothing moves in menus); {@link #pose} adds the fraction of the tick being drawn, so motion is smooth
 * at any frame rate. Bones an animation names that the model lacks are skipped.
 */
public final class AnimationController {

    /** A once-only animation that ends fades out over this long, seconds, rather than snapping back. */
    private static final float END_FADE = 0.15f;
    /** Longest step taken in one tick, seconds: a lag spike does not fling an animation forward. */
    private static final float MAX_STEP = 1.0f;
    /** Bindings kept before old ones (from before a resource reload) are dropped. */
    private static final int MAX_BINDINGS = 64;

    private final GeoModel model;
    private final Map<GeoAnimation, int[]> bindings = new IdentityHashMap<>();
    private final Map<String, Layer> layers = new LinkedHashMap<>();
    private final GeoPose from;
    private final GeoPose to;
    private final float[] sample = new float[3];
    @Nullable
    private Playing current;
    @Nullable
    private Playing previous;
    private float fadeElapsed;
    private float fadeLength;
    private float speed = 1.0f;

    /** An animation playing, with how long it has played (seconds of animation time). */
    private static final class Playing {
        private final GeoAnimation animation;
        private float elapsed;

        private Playing(GeoAnimation animation) {
            this.animation = animation;
        }
    }

    /**
     * An additive layer: its animation is added on top of the base, scaled by the layer's weight. A layer with no
     * animation, or weight 0, adds nothing.
     */
    public static final class Layer {
        @Nullable
        private GeoAnimation animation;
        private float elapsed;
        private float weight = 1.0f;
        private float speed = 1.0f;
        @Nullable
        private GeoParameter weightParameter;
        private float weightScale;
        private float weightOffset;
        @Nullable
        private GeoParameter speedParameter;
        private float speedScale;
        private float speedOffset;

        private Layer() {
        }

        /** Plays an animation on the layer from its start (or keeps playing it if it already is). */
        public Layer play(GeoAnimation next) {
            if (animation != next) {
                animation = next;
                elapsed = 0.0f;
            }
            return this;
        }

        /** Starts the layer's animation over from its start (a fresh recoil, say). */
        public Layer restart() {
            elapsed = 0.0f;
            return this;
        }

        /** Stops the layer: it adds nothing until it plays again. */
        public Layer stop() {
            animation = null;
            elapsed = 0.0f;
            return this;
        }

        /** A fixed weight (0..1; out of range is clamped, not a number is 0). */
        public Layer weight(float value) {
            weight = GeoPose.clamp01(value);
            weightParameter = null;
            return this;
        }

        /** The weight follows a parameter: {@code offset + scale * value}, clamped to 0..1. */
        public Layer weightFrom(GeoParameter parameter, float scale, float offset) {
            weightParameter = parameter;
            weightScale = scale;
            weightOffset = offset;
            return this;
        }

        /** A fixed speed (1 = as authored; negative is taken as 0). */
        public Layer speed(float value) {
            speed = Float.isFinite(value) ? Math.max(0.0f, value) : 1.0f;
            speedParameter = null;
            return this;
        }

        /** The speed follows a parameter: {@code offset + scale * value}, never below 0. */
        public Layer speedFrom(GeoParameter parameter, float scale, float offset) {
            speedParameter = parameter;
            speedScale = scale;
            speedOffset = offset;
            return this;
        }

        /** The animation playing on the layer, or null. */
        @Nullable
        public GeoAnimation animation() {
            return animation;
        }

        float weight(AnimationParameters parameters) {
            return weightParameter == null ? weight
                    : GeoPose.clamp01(weightOffset + weightScale * parameters.get(weightParameter));
        }

        float speed(AnimationParameters parameters) {
            if (speedParameter == null) {
                return speed;
            }
            float value = speedOffset + speedScale * parameters.get(speedParameter);
            return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
        }
    }

    /** A controller for creatures or items drawn with {@code model}. */
    public AnimationController(GeoModel model) {
        this.model = model;
        this.from = new GeoPose(model.boneCount());
        this.to = new GeoPose(model.boneCount());
    }

    /** The model this controller poses. */
    public GeoModel model() {
        return model;
    }

    /**
     * Plays an animation as the base, fading from what was playing over {@code fadeSeconds} (0 or less: at once).
     * Playing the animation already playing changes nothing.
     */
    public void play(GeoAnimation animation, float fadeSeconds) {
        if (current != null && current.animation == animation) {
            return;
        }
        startFade(fadeSeconds);
        current = new Playing(animation);
    }

    /** Fades the base animation out to the rest pose over {@code fadeSeconds}. */
    public void stop(float fadeSeconds) {
        if (current == null) {
            return;
        }
        startFade(fadeSeconds);
        current = null;
    }

    /** The base animation playing (or fading in), or null. */
    @Nullable
    public GeoAnimation current() {
        return current == null ? null : current.animation;
    }

    /** The additive layer of that name, made the first time it is asked for. Layers apply in the order made. */
    public Layer layer(String name) {
        return layers.computeIfAbsent(name, ignored -> new Layer());
    }

    /** Speed of the base animation (1 = as authored; negative or not a number is taken as 0 or 1). */
    public void speed(float value) {
        speed = Float.isFinite(value) ? Math.max(0.0f, value) : 1.0f;
    }

    /**
     * Moves time on by one tick.
     *
     * @param seconds    the tick's length (0.05 in the game); not a number or negative moves nothing
     * @param parameters the current values for layers that follow them
     */
    public void tick(float seconds, AnimationParameters parameters) {
        if (!(seconds > 0.0f)) {
            return;
        }
        float step = Math.min(seconds, MAX_STEP);
        if (current != null) {
            current.elapsed += step * speed;
            if (current.animation.finished(current.elapsed)) {
                startFade(END_FADE);
                current = null;
            }
        }
        if (previous != null) {
            previous.elapsed += step * speed;
            fadeElapsed += step;
            if (fadeElapsed >= fadeLength) {
                previous = null;
            }
        }
        for (Layer layer : layers.values()) {
            if (layer.animation == null) {
                continue;
            }
            layer.elapsed += step * layer.speed(parameters);
            if (layer.animation.finished(layer.elapsed)) {
                layer.stop();
            }
        }
    }

    /**
     * Writes the pose for the moment being drawn into {@code out} (which it resets first).
     *
     * @param partialSeconds how far into the current tick the frame is, seconds (the tick's fraction times its
     *                       length); not a number is taken as 0
     * @param parameters     the current values for layers that follow them
     * @param out            a pose sized for this controller's model
     * @throws IllegalArgumentException if {@code out} is sized for another model
     */
    public void pose(float partialSeconds, AnimationParameters parameters, GeoPose out) {
        if (out.size() != model.boneCount()) {
            throw new IllegalArgumentException("the pose is sized for another model");
        }
        float partial = Float.isFinite(partialSeconds) ? Math.max(0.0f, partialSeconds) : 0.0f;
        to.reset();
        if (current != null) {
            apply(current.animation, current.elapsed + partial * speed, current.animation.blendWeight(), to);
        }
        if (previous != null && fadeLength > 0.0f) {
            from.reset();
            apply(previous.animation, previous.elapsed + partial * speed, previous.animation.blendWeight(), from);
            float progress = GeoPose.clamp01((fadeElapsed + partial) / fadeLength);
            out.blend(from, to, progress * progress * (3.0f - 2.0f * progress));
        } else {
            out.copy(to);
        }
        for (Layer layer : layers.values()) {
            if (layer.animation == null) {
                continue;
            }
            float weight = layer.weight(parameters) * layer.animation.blendWeight();
            if (weight > 0.0f) {
                apply(layer.animation, layer.elapsed + partial * layer.speed(parameters), weight, out);
            }
        }
    }

    /** Adds an animation at a moment of its playing, scaled by {@code weight}, onto {@code out}. */
    private void apply(GeoAnimation animation, float elapsed, float weight, GeoPose out) {
        int[] indices = binding(animation);
        float time = animation.localTime(elapsed);
        List<BoneAnimation> bones = animation.bones();
        for (int index = 0; index < indices.length; index++) {
            int bone = indices[index];
            if (bone < 0) {
                continue;
            }
            BoneAnimation tracks = bones.get(index);
            if (tracks.rotation() != null) {
                tracks.rotation().sample(time, sample);
                out.rotate(bone, sample[0] * weight, sample[1] * weight, sample[2] * weight);
            }
            if (tracks.position() != null) {
                tracks.position().sample(time, sample);
                out.move(bone, sample[0] * weight, sample[1] * weight, sample[2] * weight);
            }
            if (tracks.scale() != null) {
                tracks.scale().sample(time, sample);
                out.scale(bone, 1.0f + (sample[0] - 1.0f) * weight, 1.0f + (sample[1] - 1.0f) * weight,
                        1.0f + (sample[2] - 1.0f) * weight);
            }
        }
    }

    private int[] binding(GeoAnimation animation) {
        int[] indices = bindings.get(animation);
        if (indices == null) {
            if (bindings.size() >= MAX_BINDINGS) {
                bindings.clear();
            }
            List<BoneAnimation> bones = animation.bones();
            indices = new int[bones.size()];
            for (int index = 0; index < indices.length; index++) {
                indices[index] = model.boneIndex(bones.get(index).bone());
            }
            bindings.put(animation, indices);
        }
        return indices;
    }

    /** What was playing starts fading out (replacing anything still fading). */
    private void startFade(float fadeSeconds) {
        if (current != null && fadeSeconds > 0.0f && Float.isFinite(fadeSeconds)) {
            previous = current;
            fadeElapsed = 0.0f;
            fadeLength = fadeSeconds;
        } else {
            previous = null;
        }
    }

    /** The bones an animation moves that a model lacks (for warning the author). */
    public static List<String> missingBones(GeoModel model, GeoAnimation animation) {
        List<String> missing = new ArrayList<>();
        for (BoneAnimation bone : animation.bones()) {
            if (!model.hasBone(bone.bone())) {
                missing.add(bone.bone());
            }
        }
        return missing;
    }
}
