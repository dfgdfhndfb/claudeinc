package com.example.bubblegun.client.ranger;

import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.CritterKind;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Every ranger sound event (the ids {@code RangerSounds} registers, DESIGN.md section 7) is in {@code sounds.json},
 * with a subtitle that is translated in both languages and an Ogg file for each of its sounds.
 */
class RangerSoundsShippedTest {

    private static final Path ASSETS = Path.of("src/main/resources/assets/bubblegun");
    private static final List<String> COMMON = List.of("fire", "fire_charged", "reload", "equip", "empty", "mode",
            "inspect");
    private static final Map<WeaponCategory, List<String>> CATEGORY = Map.of(
            WeaponCategory.BOW, List.of("draw", "full", "release", "whistle"),
            WeaponCategory.CROSSBOW, List.of("cock", "load", "close"),
            WeaponCategory.PISTOL, List.of("slide", "mag_out", "mag_in"),
            WeaponCategory.RIFLE, List.of("slide", "mag_out", "mag_in"),
            WeaponCategory.SNIPER, List.of("bolt", "flyby"));

    private static JsonObject read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** Every ranger sound id, without the namespace. */
    private static List<String> expected() {
        List<String> ids = new ArrayList<>();
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            for (String kind : COMMON) {
                ids.add("ranger." + entry.id() + "." + kind);
            }
            for (String kind : CATEGORY.get(entry.category())) {
                ids.add("ranger." + entry.id() + "." + kind);
            }
        }
        for (AmmoKind kind : AmmoKind.values()) {
            if (kind.isSpecial()) {
                ids.add("ranger.ammo." + kind.id() + ".hit");
                ids.add("ranger.ammo." + kind.id() + ".fly");
            }
        }
        for (FieldKind kind : FieldKind.values()) {
            ids.add("ranger.field." + kind.id());
        }
        for (CritterKind kind : CritterKind.values()) {
            ids.add("ranger.critter." + kind.id());
        }
        ids.addAll(List.of("ranger.hit", "ranger.crit", "ranger.explosion"));
        return ids;
    }

    @Test
    void everyRangerSoundHasItsEntryFileAndSubtitle() throws IOException {
        JsonObject sounds = read(ASSETS.resolve("sounds.json"));
        JsonObject english = read(ASSETS.resolve("lang/en_us.json"));
        JsonObject russian = read(ASSETS.resolve("lang/ru_ru.json"));
        for (String id : expected()) {
            assertTrue(sounds.has(id), "sounds.json lacks " + id);
            JsonObject entry = sounds.getAsJsonObject(id);
            String subtitle = entry.get("subtitle").getAsString();
            assertTrue(english.has(subtitle) && russian.has(subtitle), id + ": subtitle " + subtitle + " translated");
            JsonArray files = entry.getAsJsonArray("sounds");
            assertTrue(!files.isEmpty(), id + " has sounds");
            for (JsonElement file : files) {
                String name = file.isJsonObject() ? file.getAsJsonObject().get("name").getAsString()
                        : file.getAsString();
                String path = name.substring(name.indexOf(':') + 1);
                assertTrue(Files.isRegularFile(ASSETS.resolve("sounds/" + path + ".ogg")), id + ": " + path + ".ogg");
            }
        }
    }
}
