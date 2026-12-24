package com.example.bubblegun.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.RangerFireMode;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ranger's shipped data beyond {@link RangerResourcesTest}: the armour can be crafted and is drawn, every
 * recipe is well formed and asks only for items the mod has, and every text the server code shows is translated
 * with the arguments it is given.
 */
class RangerShippedDataTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/bubblegun");
    private static final Path ASSETS = RESOURCES.resolve("assets/bubblegun");
    private static final List<String> LANGUAGES = List.of("en_us", "ru_ru");
    /** The six armour sets (DESIGN.md, section 9). */
    private static final List<String> ARMOUR_SETS = List.of("bubble_ranger", "serpent_marksman", "frostfoam_ranger",
            "abyssal_sniper", "draconic_ranger", "chaotic_sovereign");
    private static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?s");

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> armourPieces() {
        List<String> pieces = new ArrayList<>();
        for (String set : ARMOUR_SETS) {
            for (String piece : PIECES) {
                pieces.add(set + "_" + piece);
            }
        }
        return pieces;
    }

    /** Ids of the mod's items, by their item models (every registered item has one). */
    private static Set<String> modItems() throws IOException {
        Set<String> items = new HashSet<>();
        try (Stream<Path> models = Files.list(ASSETS.resolve("models/item"))) {
            models.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .forEach(name -> items.add("bubblegun:" + name.substring(0, name.length() - ".json".length())));
        }
        return items;
    }

    private static List<Path> recipes() throws IOException {
        try (Stream<Path> files = Files.list(DATA.resolve("recipe"))) {
            return files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }

    /** How many arguments a translation uses: the highest explicit index, or the count of plain {@code %s}. */
    private static int arguments(String text) {
        Matcher matcher = PLACEHOLDER.matcher(text);
        int plain = 0;
        int highest = 0;
        while (matcher.find()) {
            if (matcher.group(1) != null) {
                highest = Math.max(highest, Integer.parseInt(matcher.group(1)));
            } else {
                plain++;
            }
        }
        return Math.max(plain, highest);
    }

    @Test
    void everyArmourPieceCanBeCraftedAndUnlocked() {
        for (String piece : armourPieces()) {
            assertTrue(Files.isRegularFile(DATA.resolve("recipe/" + piece + ".json")), "no recipe for " + piece);
            assertTrue(Files.isRegularFile(DATA.resolve("advancement/recipes/combat/" + piece + ".json")),
                    "no unlock for " + piece);
        }
    }

    @Test
    void everyArmourPieceHasItsIconAndWornTextures() {
        for (String piece : armourPieces()) {
            assertTrue(Files.isRegularFile(ASSETS.resolve("textures/item/ranger/armor/" + piece + ".png")),
                    "no inventory icon for " + piece);
        }
        for (String set : ARMOUR_SETS) {
            for (int layer = 1; layer <= 2; layer++) {
                assertTrue(Files.isRegularFile(ASSETS.resolve("textures/models/armor/" + set + "_layer_" + layer
                        + ".png")), "no worn texture layer " + layer + " for " + set);
            }
        }
    }

    @Test
    void everyRecipeIsWellFormedAndAsksOnlyForItemsTheModHas() throws IOException {
        Set<String> items = modItems();
        for (Path path : recipes()) {
            JsonObject recipe = read(path);
            String name = path.getFileName().toString();
            String result = recipe.getAsJsonObject("result").get("id").getAsString();
            assertTrue(!result.startsWith("bubblegun:") || items.contains(result), name + " makes unknown " + result);
            List<JsonElement> ingredients = new ArrayList<>();
            if ("minecraft:crafting_shaped".equals(recipe.get("type").getAsString())) {
                JsonArray rows = recipe.getAsJsonArray("pattern");
                assertTrue(rows.size() >= 1 && rows.size() <= 3, name + ": pattern height");
                Set<String> symbols = new HashSet<>();
                int width = rows.get(0).getAsString().length();
                for (JsonElement row : rows) {
                    String line = row.getAsString();
                    assertEquals(width, line.length(), name + ": ragged pattern");
                    assertTrue(width >= 1 && width <= 3, name + ": pattern width");
                    line.chars().filter(symbol -> symbol != ' ').forEach(symbol -> symbols.add(
                            String.valueOf((char) symbol)));
                }
                JsonObject key = recipe.getAsJsonObject("key");
                assertEquals(symbols, key.keySet(), name + ": pattern and key disagree");
                key.entrySet().forEach(entry -> ingredients.add(entry.getValue()));
            } else if (recipe.has("ingredients")) {
                recipe.getAsJsonArray("ingredients").forEach(ingredients::add);
            }
            for (JsonElement ingredient : ingredients) {
                for (JsonElement option : ingredient.isJsonArray() ? ingredient.getAsJsonArray()
                        : List.of(ingredient)) {
                    JsonObject choice = option.getAsJsonObject();
                    if (choice.has("item")) {
                        String item = choice.get("item").getAsString();
                        assertTrue(!item.startsWith("bubblegun:") || items.contains(item),
                                name + " asks for unknown " + item);
                    }
                }
            }
        }
    }

    @Test
    void everyTextTheServerShowsIsTranslated() throws IOException {
        List<String> keys = new ArrayList<>(List.of(
                "entity.bubblegun.ranger_projectile", "entity.bubblegun.ranger_field",
                "entity.bubblegun.ranger_critter", "tooltip.bubblegun.ranger_ammo_special",
                "tooltip.bubblegun.ranger_ammo_base", "tooltip.bubblegun.ranger_ammo_basic",
                "tooltip.bubblegun.ranger_quiver", "tooltip.bubblegun.ranger_armor",
                "tooltip.bubblegun.ranger_set_bonus"));
        for (String attribute : List.of("ranged_damage", "ranged_crit_chance", "projectile_velocity", "reload_speed",
                "draw_speed", "accuracy", "projectile_penetration", "ammo_efficiency", "special_ammo_damage",
                "charged_shot_damage")) {
            keys.add("attribute.name.bubblegun." + attribute);
        }
        for (String piece : armourPieces()) {
            keys.add("item.bubblegun." + piece);
        }
        for (String set : ARMOUR_SETS) {
            keys.add("armor_set.bubblegun." + set);
            keys.add("armor_set.bubblegun." + set + ".bonus");
        }
        for (WeaponCategory category : WeaponCategory.values()) {
            keys.add("ranger_category.bubblegun." + category.id());
            keys.add("tooltip.bubblegun.ranger_controls." + category.id());
        }
        for (RangerFireMode mode : RangerFireMode.values()) {
            keys.add("ranger_mode.bubblegun." + mode.id());
        }
        for (RangerRarity rarity : RangerRarity.values()) {
            keys.add("ranger_rarity.bubblegun." + rarity.id());
        }
        for (String language : LANGUAGES) {
            JsonObject lang = read(ASSETS.resolve("lang/" + language + ".json"));
            for (String key : keys) {
                assertTrue(lang.has(key), language + " lacks " + key);
            }
        }
    }

    @Test
    void translationsUseTheArgumentsTheCodePasses() throws IOException {
        // Key -> arguments given by RangerWeaponItem, RangerAmmoItem, RangerArmorItem and vanilla death messages.
        List<Object[]> uses = List.of(
                new Object[] {"tooltip.bubblegun.ranger_stage", 3},
                new Object[] {"tooltip.bubblegun.ranger_stats", 3},
                new Object[] {"tooltip.bubblegun.ranger_mode", 1},
                new Object[] {"tooltip.bubblegun.ranger_ammo", 1},
                new Object[] {"tooltip.bubblegun.ranger_special_cooldown", 1},
                new Object[] {"tooltip.bubblegun.ranger_ammo_fits", 1},
                new Object[] {"tooltip.bubblegun.armor_set", 1},
                new Object[] {"tooltip.bubblegun.ranger_piece_bonus", 2},
                // A ranger shot always has its shooter, so vanilla names the victim and the shooter.
                new Object[] {"death.attack.bubblegun.ranger_shot", 2},
                new Object[] {"death.attack.bubblegun.ranger_shot.item", 3});
        for (String language : LANGUAGES) {
            JsonObject lang = read(ASSETS.resolve("lang/" + language + ".json"));
            for (Object[] use : uses) {
                String key = (String) use[0];
                int given = (Integer) use[1];
                assertTrue(lang.has(key), language + " lacks " + key);
                assertEquals(given, arguments(lang.get(key).getAsString()),
                        language + " " + key + " should use all " + given + " arguments");
            }
        }
    }

    @Test
    void everyAmmunitionHasItsIcon() {
        for (AmmoKind kind : AmmoKind.values()) {
            assertTrue(Files.isRegularFile(ASSETS.resolve("textures/item/" + kind.id() + ".png")),
                    "no icon for " + kind.id());
        }
    }
}
