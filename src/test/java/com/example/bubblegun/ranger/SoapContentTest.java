package com.example.bubblegun.ranger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The resources of the soapy blocks and the soap solution: every model, texture, loot table, tag and name. */
class SoapContentTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/bubblegun");
    private static final Path DATA = RESOURCES.resolve("data");
    private static final List<String> MATERIALS = List.of("dirt", "sand", "red_sand", "gravel", "clay", "stone",
            "cobblestone", "deepslate", "sandstone");
    private static final Set<String> ROCK = Set.of("stone", "cobblestone", "deepslate", "sandstone");

    @Test
    void everySoapyBlockHasItsModelsLootAndFilm() throws IOException {
        for (String material : MATERIALS) {
            String id = "soapy_" + material;
            JsonObject state = json(ASSETS.resolve("blockstates/" + id + ".json"));
            assertEquals("bubblegun:block/" + id,
                    state.getAsJsonObject("variants").getAsJsonObject("").get("model").getAsString());
            JsonObject textures = json(ASSETS.resolve("models/block/" + id + ".json")).getAsJsonObject("textures");
            assertEquals("bubblegun:block/soapy_overlay_" + material, textures.get("film").getAsString());
            assertTrue(textures.get("side").getAsString().startsWith("minecraft:block/"), id + " sits on vanilla");
            image(ASSETS.resolve("textures/block/soapy_overlay_" + material + ".png"), 16, 16);
            BufferedImage top = image(ASSETS.resolve("textures/block/soapy_overlay_" + material + "_top.png"), 16, -1);
            assertEquals(0, top.getHeight() % 16, id + "'s top film is a strip of square frames");
            if (top.getHeight() > 16) {
                assertTrue(Files.exists(ASSETS.resolve("textures/block/soapy_overlay_" + material + "_top.png.mcmeta")),
                        id + "'s animated top film needs its .mcmeta");
            }
            assertEquals("bubblegun:block/" + id,
                    json(ASSETS.resolve("models/item/" + id + ".json")).get("parent").getAsString());
            JsonObject loot = json(DATA.resolve("bubblegun/loot_table/blocks/" + id + ".json"));
            assertEquals("bubblegun:" + id, loot.getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
            String tool = ROCK.contains(material) ? "pickaxe" : "shovel";
            assertTrue(values(DATA.resolve("minecraft/tags/block/mineable/" + tool + ".json"))
                    .contains("bubblegun:" + id), id + " is mined with a " + tool);
            assertTrue(values(DATA.resolve("bubblegun/tags/block/ultimate_terrain.json")).contains("bubblegun:" + id),
                    id + " counts as terrain");
            named("block.bubblegun." + id);
        }
        JsonObject template = json(ASSETS.resolve("models/block/soapy_block.json"));
        assertEquals(2, template.getAsJsonArray("elements").size(), "the vanilla block and the film");
    }

    @Test
    void theSoapSolutionHasItsTexturesBucketAndCountsAsWater() throws IOException {
        BufferedImage still = image(ASSETS.resolve("textures/block/soap_solution_still.png"), 16, -1);
        assertEquals(0, still.getHeight() % 16, "still frames are square");
        BufferedImage flow = image(ASSETS.resolve("textures/block/soap_solution_flow.png"), 32, -1);
        assertEquals(0, flow.getHeight() % 32, "flow frames are square");
        assertTrue(Files.exists(ASSETS.resolve("textures/block/soap_solution_still.png.mcmeta")));
        assertTrue(Files.exists(ASSETS.resolve("textures/block/soap_solution_flow.png.mcmeta")));
        image(ASSETS.resolve("textures/block/soap_solution_overlay.png"), 16, 16);
        assertTranslucent(still, "the still solution");
        image(ASSETS.resolve("textures/item/soap_solution_bucket.png"), 16, 16);
        JsonObject bucket = json(ASSETS.resolve("models/item/soap_solution_bucket.json"));
        assertEquals("bubblegun:item/soap_solution_bucket",
                bucket.getAsJsonObject("textures").get("layer0").getAsString());
        assertTrue(Files.exists(ASSETS.resolve("blockstates/soap_solution.json")));
        Set<String> water = values(DATA.resolve("minecraft/tags/fluid/water.json"));
        assertTrue(water.contains("bubblegun:soap_solution") && water.contains("bubblegun:flowing_soap_solution"));
        named("block.bubblegun.soap_solution");
        named("item.bubblegun.soap_solution_bucket");
        named("tooltip.bubblegun.soap_blob.dissolve");
    }

    private static void assertTranslucent(BufferedImage image, String what) {
        long alpha = 0;
        int pixels = image.getWidth() * image.getHeight();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                alpha += image.getRGB(x, y) >>> 24;
            }
        }
        double mean = alpha / (double) pixels;
        assertTrue(mean > 100 && mean < 230, what + " is see-through but visible, mean alpha " + mean);
    }

    private static void named(String key) throws IOException {
        for (String language : List.of("en_us", "ru_ru")) {
            JsonObject lang = json(ASSETS.resolve("lang/" + language + ".json"));
            assertTrue(lang.has(key), key + " is named in " + language);
        }
    }

    private static BufferedImage image(Path path, int width, int height) throws IOException {
        assertTrue(Files.exists(path), path + " exists");
        BufferedImage image = ImageIO.read(path.toFile());
        assertEquals(width, image.getWidth(), path + " width");
        if (height > 0) {
            assertEquals(height, image.getHeight(), path + " height");
        }
        return image;
    }

    private static Set<String> values(Path tag) throws IOException {
        JsonArray array = json(tag).getAsJsonArray("values");
        Set<String> out = new HashSet<>();
        for (JsonElement value : array) {
            out.add(value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString());
        }
        return out;
    }

    private static JsonObject json(Path path) throws IOException {
        assertTrue(Files.exists(path), path + " exists");
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
