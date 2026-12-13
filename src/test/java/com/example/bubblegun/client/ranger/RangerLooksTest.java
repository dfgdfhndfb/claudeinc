package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.RangerLooks;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.RangerRoster;
import com.example.bubblegun.ranger.core.WeaponCategory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** Every weapon has its colours, and every style the client asks for has its effect files. */
class RangerLooksTest {

    private static final Path FX = Path.of("src/main/resources/assets/bubblegun/fx/ranger");

    private static boolean effect(String name) {
        return Files.isRegularFile(FX.resolve(name + ".json"));
    }

    @Test
    void everyWeaponOfTheRosterHasItsOwnColours() {
        Set<RangerLooks.Colors> seen = new HashSet<>();
        for (RangerRoster.Entry entry : RangerRoster.ALL) {
            assertTrue(RangerLooks.known(entry.id()), entry.id() + " has colours");
            seen.add(RangerLooks.colors(entry.id()));
        }
        assertTrue(seen.size() >= 40, "colours are varied, not one for all");
        assertEquals(RangerLooks.DEFAULT, RangerLooks.colors("no_such_weapon"));
    }

    @Test
    void everyStyleFieldAndMuzzleHasItsEffect() {
        for (ProjectileVisual visual : ProjectileVisual.values()) {
            for (Element element : Element.values()) {
                String style = RangerLooks.style(visual, element, null);
                assertTrue(effect("trail_" + style) && effect("hit_" + style), visual + "/" + element + " -> " + style);
            }
        }
        for (String ammo : new String[] {"frost_bubble_ammo", "homing_bubble_ammo", "rainbow_ammo", "phantom_ammo",
            "chain_lightning_ammo", "bubble_arsenal_ammo", "piercing_bubble_ammo"}) {
            String style = RangerLooks.style(ProjectileVisual.BUBBLE, Element.NONE, ammo);
            assertTrue(effect("trail_" + style) && effect("hit_" + style), ammo + " -> " + style);
        }
        for (FieldKind kind : FieldKind.values()) {
            assertTrue(effect(RangerLooks.fieldEffect(kind)), kind + " has its field effect");
        }
        for (WeaponCategory category : WeaponCategory.values()) {
            assertTrue(effect(RangerLooks.muzzleEffect(category)), category + " has its muzzle effect");
        }
        assertEquals("ember", RangerLooks.style(ProjectileVisual.ARROW, Element.EMBER, null));
        assertEquals("draconic", RangerLooks.style(ProjectileVisual.DRAGON_BOLT, Element.EMBER, null));
        assertEquals("frost", RangerLooks.style(ProjectileVisual.PEARL, Element.NONE, "frost_bubble_ammo"));
    }

    @Test
    void chargeStagesGrowWithTheCharge() {
        assertEquals(0, RangerLooks.chargeStage(0.0f));
        assertEquals(0, RangerLooks.chargeStage(Float.NaN));
        assertEquals(1, RangerLooks.chargeStage(0.2f));
        assertEquals(2, RangerLooks.chargeStage(0.5f));
        assertEquals(3, RangerLooks.chargeStage(1.0f));
        assertEquals(0xFF123456, RangerLooks.opaque(0x00123456));
    }
}
