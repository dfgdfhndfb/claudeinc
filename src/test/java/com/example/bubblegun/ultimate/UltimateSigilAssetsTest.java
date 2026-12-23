package com.example.bubblegun.ultimate;

import com.example.bubblegun.ultimate.core.UltimateKind;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Every expansion ultimate's sigil has its item model and its icon: 64 pixels wide like the mod's other special
 * materials, its frames stacked (a slow shimmer) with the animation file that plays them, and not see-through
 * where its seal is.
 */
class UltimateSigilAssetsTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final int SIZE = 64;

    @Test
    void everySigilHasItsModelAndAnimatedIcon() throws IOException {
        int sigils = 0;
        for (UltimateKind kind : UltimateKind.values()) {
            if (!kind.expansion()) {
                continue;
            }
            sigils++;
            String id = kind.id() + "_sigil";
            Path model = ASSETS.resolve("models/item/" + id + ".json");
            assertTrue(Files.isRegularFile(model), id + " has an item model");
            JsonObject json = JsonParser.parseString(Files.readString(model, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals("minecraft:item/generated", json.get("parent").getAsString(), id);
            assertEquals("bubblegun:item/" + id, json.getAsJsonObject("textures").get("layer0").getAsString(), id);
            Path texture = ASSETS.resolve("textures/item/" + id + ".png");
            BufferedImage image = ImageIO.read(texture.toFile());
            assertTrue(image != null, id + " has an icon");
            assertEquals(SIZE, image.getWidth(), id + " icon width");
            assertTrue(image.getHeight() % SIZE == 0 && image.getHeight() > SIZE, id + " has stacked frames");
            assertTrue(Files.isRegularFile(texture.resolveSibling(id + ".png.mcmeta")), id + " is animated");
            int middle = image.getRGB(SIZE / 2, SIZE / 2) >>> 24;
            int corner = image.getRGB(0, 0) >>> 24;
            assertEquals(255, middle, id + " seal is solid in the middle");
            assertEquals(0, corner, id + " is round, clear in its corners");
        }
        assertEquals(4, sigils, "four expansion ultimates, four sigils");
    }
}
