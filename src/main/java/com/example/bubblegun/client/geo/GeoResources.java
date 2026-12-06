package com.example.bubblegun.client.geo;

import com.example.bubblegun.BubbleGunMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The models and animations of the Bedrock model system, loaded from every resource pack's
 * {@code assets/<namespace>/geo/<name>.geo.json} and {@code assets/<namespace>/animations/<name>.animation.json}
 * and loaded again whenever resources reload (F3+T), with no restart.
 *
 * <p>A model {@code geo/<name>.geo.json} is known as {@code <namespace>:<name>}; an optional
 * {@code geo/<name>.layers.json} ({@code {"bones": {"<bone>": "translucent"}}}) sets bones' layers. Animations are
 * known by their names in their files ({@code animation.bubble_hat.idle}). A broken file is reported in the log
 * with its path and what is wrong; a model that failed to load is drawn as {@link #fallback()} instead, and a
 * missing animation simply does not play, so the game never stops over a bad file.
 */
@Environment(EnvType.CLIENT)
public final class GeoResources {

    private static final String MODEL_FOLDER = "geo";
    private static final String MODEL_SUFFIX = ".geo.json";
    private static final String LAYERS_SUFFIX = ".layers.json";
    private static final String ANIMATION_FOLDER = "animations";
    private static final String ANIMATION_SUFFIX = ".animation.json";
    /** The model drawn in place of one that is missing or broken: a plain 8-pixel cube. */
    private static final String FALLBACK_JSON = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{"
            + "\"description\":{\"identifier\":\"geometry.fallback\",\"texture_width\":16,\"texture_height\":16},"
            + "\"bones\":[{\"name\":\"fallback\",\"pivot\":[0,0,0],\"cubes\":[{\"origin\":[-4,0,-4],"
            + "\"size\":[8,8,8],\"uv\":{\"north\":{\"uv\":[0,0],\"uv_size\":[16,16]},\"south\":{\"uv\":[0,0],"
            + "\"uv_size\":[16,16]},\"east\":{\"uv\":[0,0],\"uv_size\":[16,16]},\"west\":{\"uv\":[0,0],"
            + "\"uv_size\":[16,16]},\"up\":{\"uv\":[0,0],\"uv_size\":[16,16]},\"down\":{\"uv\":[0,0],"
            + "\"uv_size\":[16,16]}}}]}]}]}";
    private static final GeoModel FALLBACK = GeoModelParser.parse("<fallback>", new StringReader(FALLBACK_JSON),
            Map.of(), warning -> { });

    private static volatile Map<Identifier, GeoModel> models = Map.of();
    private static volatile Map<String, GeoAnimation> animations = Map.of();
    private static volatile int generation;

    private GeoResources() {
    }

    /** Starts loading with every resource reload. Call once from the client entrypoint. */
    public static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public Identifier getFabricId() {
                        return Identifier.of(BubbleGunMod.MOD_ID, "geo_models");
                    }

                    @Override
                    public void reload(ResourceManager manager) {
                        load(manager);
                    }
                });
    }

    /** The model {@code id} ({@code bubblegun:bubble_hat}), or {@link #fallback()} if it is missing or broken. */
    public static GeoModel model(Identifier id) {
        GeoModel model = models.get(id);
        return model != null ? model : FALLBACK;
    }

    /** Whether the model {@code id} loaded (so the real texture can be used rather than the missing one). */
    public static boolean loaded(Identifier id) {
        return models.containsKey(id);
    }

    /** The animation of that name, or null if no file has it. */
    @Nullable
    public static GeoAnimation animation(String name) {
        return animations.get(name);
    }

    /** The model drawn for a missing or broken one. */
    public static GeoModel fallback() {
        return FALLBACK;
    }

    /** Goes up by one with every reload: holders of controllers made for older models make new ones. */
    public static int generation() {
        return generation;
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, GeoModel> loadedModels = new HashMap<>();
        Map<String, GeoAnimation> loadedAnimations = new HashMap<>();
        int failures = 0;
        for (Map.Entry<Identifier, Resource> entry : manager.findResources(MODEL_FOLDER,
                path -> path.getPath().endsWith(MODEL_SUFFIX)).entrySet()) {
            Identifier file = entry.getKey();
            String path = file.getPath();
            String name = path.substring(MODEL_FOLDER.length() + 1, path.length() - MODEL_SUFFIX.length());
            Identifier id = Identifier.of(file.getNamespace(), name);
            Map<String, GeoLayer> layers = layers(manager, Identifier.of(file.getNamespace(),
                    MODEL_FOLDER + "/" + name + LAYERS_SUFFIX));
            try (Reader reader = entry.getValue().getReader()) {
                loadedModels.put(id, GeoModelParser.parse(file.toString(), reader, layers,
                        warning -> BubbleGunMod.LOGGER.warn("Geo model: {}", warning)));
            } catch (GeoFormatException exception) {
                failures++;
                BubbleGunMod.LOGGER.error("Geo model {} could not be loaded and is drawn as a plain cube: {}", id,
                        exception.getMessage());
            } catch (IOException exception) {
                failures++;
                BubbleGunMod.LOGGER.error("Geo model {} could not be read from {}", id, file, exception);
            }
        }
        for (Map.Entry<Identifier, Resource> entry : manager.findResources(ANIMATION_FOLDER,
                path -> path.getPath().endsWith(ANIMATION_SUFFIX)).entrySet()) {
            Identifier file = entry.getKey();
            try (Reader reader = entry.getValue().getReader()) {
                Map<String, GeoAnimation> read = GeoAnimationParser.parse(file.toString(), reader,
                        warning -> BubbleGunMod.LOGGER.warn("Geo animation: {}", warning));
                for (Map.Entry<String, GeoAnimation> animation : read.entrySet()) {
                    if (loadedAnimations.put(animation.getKey(), animation.getValue()) != null) {
                        BubbleGunMod.LOGGER.warn("Geo animation {} is defined twice; the one in {} is used",
                                animation.getKey(), file);
                    }
                }
            } catch (GeoFormatException exception) {
                failures++;
                BubbleGunMod.LOGGER.error("Geo animations of {} could not be loaded: {}", file,
                        exception.getMessage());
            } catch (IOException exception) {
                failures++;
                BubbleGunMod.LOGGER.error("Geo animations could not be read from {}", file, exception);
            }
        }
        models = Map.copyOf(loadedModels);
        animations = Map.copyOf(loadedAnimations);
        generation++;
        BubbleGunMod.LOGGER.info("Geo models: {} models, {} animations loaded{}", loadedModels.size(),
                loadedAnimations.size(), failures == 0 ? "" : ", " + failures + " files failed (see above)");
    }

    /** A model's layer config, or none; a broken one is reported and ignored. */
    private static Map<String, GeoLayer> layers(ResourceManager manager, Identifier file) {
        Optional<Resource> resource = manager.getResource(file);
        if (resource.isEmpty()) {
            return Map.of();
        }
        try (Reader reader = resource.get().getReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject() || !root.getAsJsonObject().has("bones")
                    || !root.getAsJsonObject().get("bones").isJsonObject()) {
                BubbleGunMod.LOGGER.error("Geo layer config {} must have a \"bones\" object; it is ignored", file);
                return Map.of();
            }
            JsonObject bones = root.getAsJsonObject().getAsJsonObject("bones");
            Map<String, GeoLayer> layers = new HashMap<>();
            for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
                try {
                    layers.put(bone.getKey(), GeoLayer.byName(bone.getValue().getAsString()));
                } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException exception) {
                    BubbleGunMod.LOGGER.error("Geo layer config {}: bone {}: {}", file, bone.getKey(),
                            exception.getMessage());
                }
            }
            return layers;
        } catch (IOException | JsonParseException exception) {
            BubbleGunMod.LOGGER.error("Geo layer config {} could not be read; it is ignored", file, exception);
            return Map.of();
        }
    }
}
