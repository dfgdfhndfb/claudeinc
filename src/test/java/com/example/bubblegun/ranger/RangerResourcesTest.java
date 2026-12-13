package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shipped data of the ranger class matches its registries: recipes, unlocks, models and translations. */
class RangerResourcesTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/bubblegun");
    private static final Path ASSETS = RESOURCES.resolve("assets/bubblegun");
    private static final List<String> MATERIALS = List.of("frost_core", "serpent_fang", "phantom_essence",
            "bubble_singularity_core");

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static void requireRecipe(String id) {
        assertTrue(Files.isRegularFile(DATA.resolve("recipe/" + id + ".json")), "no recipe for " + id);
        assertTrue(Files.isRegularFile(DATA.resolve("advancement/recipes/combat/" + id + ".json")),
                "no unlock for " + id);
    }

    @Test
    void everyWeaponAmmoAndMaterialCanBeCrafted() {
        RangerRoster.ALL.forEach(entry -> requireRecipe(entry.id()));
        for (AmmoKind kind : AmmoKind.values()) {
            requireRecipe(kind.id());
        }
        MATERIALS.forEach(RangerResourcesTest::requireRecipe);
    }

    @Test
    void everyItemIsTranslatedInBothLanguages() throws IOException {
        for (String language : List.of("en_us", "ru_ru")) {
            JsonObject lang = read(ASSETS.resolve("lang/" + language + ".json"));
            for (RangerRoster.Entry entry : RangerRoster.ALL) {
                for (String suffix : List.of("", ".role", ".special")) {
                    String key = "item.bubblegun." + entry.id() + suffix;
                    assertTrue(lang.has(key), language + " lacks " + key);
                }
            }
            for (AmmoKind kind : AmmoKind.values()) {
                assertTrue(lang.has("item.bubblegun." + kind.id()), language + " lacks " + kind.id());
                assertTrue(lang.has("item.bubblegun." + kind.id() + ".desc"), language + " lacks its description");
            }
            assertTrue(lang.has("death.attack.bubblegun.ranger_shot"), language + " lacks the death message");
            assertTrue(lang.has("effect.bubblegun.ranger_mark"), language + " lacks the mark");
        }
    }

    @Test
    void ammoHasItemModelsAndTheDamageTypeExists() throws IOException {
        for (AmmoKind kind : AmmoKind.values()) {
            assertTrue(Files.isRegularFile(ASSETS.resolve("models/item/" + kind.id() + ".json")), kind.id());
        }
        JsonObject damageType = read(DATA.resolve("damage_type/ranger_shot.json"));
        assertTrue(damageType.has("message_id") && damageType.has("scaling") && damageType.has("exhaustion"));
        JsonObject projectiles = read(RESOURCES.resolve("data/minecraft/tags/damage_type/is_projectile.json"));
        assertTrue(projectiles.toString().contains("bubblegun:ranger_shot"));
    }
}
