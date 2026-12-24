package com.example.bubblegun.client.vfx.game;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.vfx.VfxProfile;
import com.example.bubblegun.client.vfx.VfxProfileParser;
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

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads projectile profiles, {@code assets/<namespace>/vfx/projectile/<name>.json}, whenever the client's resources
 * load (F3+T too). A profile's id is its path below {@code vfx/projectile} ({@code ember_bubble_bow},
 * {@code base/bubble}); profiles of other namespaces get theirs as a prefix ({@code othermod:arrow}). Files are
 * read first and parsed after, so {@code extends} may name any of them. A file that is not JSON is logged and
 * skipped; mistakes inside a profile are logged as warnings and made safe by the parser.
 */
@Environment(EnvType.CLIENT)
public final class VfxResources implements SimpleSynchronousResourceReloadListener {

    private static final String FOLDER = "vfx/projectile";
    private static final String EXTENSION = ".json";

    private VfxResources() {
    }

    /** Registers the loader. Call once from the client entrypoint. */
    public static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new VfxResources());
    }

    @Override
    public Identifier getFabricId() {
        return Identifier.of(BubbleGunMod.MOD_ID, "vfx_profiles");
    }

    @Override
    public void reload(ResourceManager manager) {
        Map<String, JsonObject> files = new HashMap<>();
        int broken = 0;
        Map<Identifier, Resource> found = manager.findResources(FOLDER, path -> path.getPath().endsWith(EXTENSION));
        for (Map.Entry<Identifier, Resource> file : found.entrySet()) {
            Identifier path = file.getKey();
            String name = path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - EXTENSION.length());
            String id = path.getNamespace().equals(BubbleGunMod.MOD_ID) ? name : path.getNamespace() + ":" + name;
            try (Reader reader = file.getValue().getReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                if (!json.isJsonObject()) {
                    broken++;
                    BubbleGunMod.LOGGER.error("Bubble Gun VFX: skipped {}: not a JSON object", path);
                    continue;
                }
                files.put(id, json.getAsJsonObject());
            } catch (IOException | JsonParseException exception) {
                broken++;
                BubbleGunMod.LOGGER.error("Bubble Gun VFX: could not read {}: {}", path, exception.getMessage());
            }
        }
        Map<String, VfxProfile> profiles = new HashMap<>();
        int[] warnings = new int[1];
        files.forEach((id, json) -> profiles.put(id, VfxProfileParser.parse(id, json, files::get, warning -> {
            warnings[0]++;
            BubbleGunMod.LOGGER.warn("Bubble Gun VFX: {}", warning);
        })));
        VfxDirector.get().setProfiles(profiles);
        BubbleGunMod.LOGGER.info("Bubble Gun VFX: loaded {} profile(s), {} warning(s), skipped {} broken",
                profiles.size(), warnings[0], broken);
    }
}
