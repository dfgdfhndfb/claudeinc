package com.example.bubblegun.client.fx.game;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.fx.FxEffect;
import com.example.bubblegun.client.fx.FxEffectParser;
import com.example.bubblegun.client.fx.FxFormatException;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads effect files, {@code assets/<namespace>/fx/<name>.json} (effect id {@code <namespace>:<name>}), whenever the
 * client's resources load, including F3+T. A broken file is logged with its path and what is wrong, and skipped;
 * every other effect still loads, and nothing that plays it crashes (it simply does not show).
 */
@Environment(EnvType.CLIENT)
public final class FxResources implements SimpleSynchronousResourceReloadListener {

    private static final String FOLDER = "fx";
    private static final String EXTENSION = ".json";

    private FxResources() {
    }

    /** Registers the loader. Call once from the client entrypoint. */
    public static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new FxResources());
    }

    @Override
    public Identifier getFabricId() {
        return Identifier.of("bubblegun", "fx_effects");
    }

    @Override
    public void reload(ResourceManager manager) {
        Map<Identifier, FxEffect> loaded = new HashMap<>();
        int broken = 0;
        Map<Identifier, Resource> files = manager.findResources(FOLDER, path -> path.getPath().endsWith(EXTENSION));
        for (Map.Entry<Identifier, Resource> file : files.entrySet()) {
            Identifier path = file.getKey();
            String name = path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - EXTENSION.length());
            Identifier id = Identifier.of(path.getNamespace(), name);
            String source = "assets/" + path.getNamespace() + "/" + path.getPath();
            try (Reader reader = file.getValue().getReader()) {
                loaded.put(id, FxEffectParser.parse(source, id.toString(), reader));
            } catch (FxFormatException exception) {
                broken++;
                BubbleGunMod.LOGGER.error("Bubble Gun effects: skipped {}", exception.getMessage());
            } catch (IOException exception) {
                broken++;
                BubbleGunMod.LOGGER.error("Bubble Gun effects: could not read {}", source, exception);
            }
        }
        warnAboutMissingLinks(loaded);
        FxEngine.get().setEffects(loaded);
        BubbleGunMod.LOGGER.info("Bubble Gun effects: loaded {} effect(s), skipped {} broken", loaded.size(), broken);
    }

    /** Logs particles whose {@code on_death} names an effect that did not load. */
    private static void warnAboutMissingLinks(Map<Identifier, FxEffect> loaded) {
        for (FxEffect effect : loaded.values()) {
            for (FxEffect.Emitter emitter : effect.emitters()) {
                String next = emitter.particle().onDeath();
                Identifier id = next == null ? null : Identifier.tryParse(next);
                if (next != null && (id == null || !loaded.containsKey(id))) {
                    BubbleGunMod.LOGGER.warn("Bubble Gun effects: {} plays {} when its particles die, but there is "
                            + "no such effect", effect.id(), next);
                }
            }
        }
    }
}
