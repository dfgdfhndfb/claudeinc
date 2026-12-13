package com.example.bubblegun.client.ranger;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.client.geo.GeoResources;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * The ranger's GUI textures ({@code textures/gui/ranger/}, drawn by the model designer: scope reticles
 * {@code scope_<type>.png}, HUD pieces {@code hud_*.png}, rarity frames {@code rarity_<rarity>.png}) and whether each
 * one is there, asked once per resource load, so anything missing is drawn in code instead of as the missing-texture
 * checkerboard.
 */
@Environment(EnvType.CLIENT)
public final class RangerTextures {

    private static final Map<Identifier, Boolean> PRESENT = new HashMap<>();
    private static int generation = -1;

    private RangerTextures() {
    }

    /** A GUI texture of the ranger by name ({@code scope_simple}). */
    public static Identifier gui(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/ranger/" + name + ".png");
    }

    /** Whether a texture is in the loaded resources. */
    public static boolean present(Identifier texture) {
        if (generation != GeoResources.generation()) {
            // Resources were loaded again (F3+T, a resource pack): ask afresh.
            generation = GeoResources.generation();
            PRESENT.clear();
        }
        return PRESENT.computeIfAbsent(texture, id -> MinecraftClient.getInstance().getResourceManager()
                .getResource(id).isPresent());
    }
}
