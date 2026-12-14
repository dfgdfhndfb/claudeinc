package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.ranger.logic.RangerStyles;
import com.example.bubblegun.ranger.core.Element;
import com.example.bubblegun.ranger.core.FieldKind;
import com.example.bubblegun.ranger.core.ProjectileVisual;
import com.example.bubblegun.ranger.core.ScopeType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

/** Every effect style the client asks for has its effect files. */
class RangerStylesTest {

    private static final Path FX = Path.of("src/main/resources/assets/bubblegun/fx/ranger");

    private static boolean effect(String name) {
        return Files.isRegularFile(FX.resolve(name + ".json"));
    }

    @Test
    void everyStyleFieldAndMuzzleHasItsEffect() {
        for (ProjectileVisual visual : ProjectileVisual.values()) {
            for (Element element : Element.values()) {
                String style = RangerStyles.style(visual, element, null);
                assertTrue(effect("trail_" + style) && effect("hit_" + style), visual + "/" + element + " -> " + style);
            }
        }
        for (String ammo : new String[] {"frost_bubble_ammo", "homing_bubble_ammo", "rainbow_ammo", "phantom_ammo",
            "chain_lightning_ammo", "bubble_arsenal_ammo", "piercing_bubble_ammo"}) {
            String style = RangerStyles.style(ProjectileVisual.BUBBLE, Element.NONE, ammo);
            assertTrue(effect("trail_" + style) && effect("hit_" + style), ammo + " -> " + style);
        }
        for (FieldKind kind : FieldKind.values()) {
            assertTrue(effect(RangerStyles.fieldEffect(kind)), kind + " has its field effect");
        }
        assertEquals("ember", RangerStyles.style(ProjectileVisual.ARROW, Element.EMBER, null));
        assertEquals("draconic", RangerStyles.style(ProjectileVisual.DRAGON_BOLT, Element.EMBER, null));
        assertEquals("frost", RangerStyles.style(ProjectileVisual.PEARL, Element.NONE, "frost_bubble_ammo"));
    }

    @Test
    void theElementOrAmmunitionIsASecondLayerOnlyWhenThereIsOne() {
        assertNull(RangerStyles.layer(Element.NONE, null), "a plain round shows only its weapon");
        assertNull(RangerStyles.layer(Element.NONE, "piercing_bubble_ammo"), "ammunition without a look of its own");
        assertEquals("frost", RangerStyles.layer(Element.FROST, null));
        assertEquals("homing", RangerStyles.layer(Element.FROST, "homing_bubble_ammo"), "the ammunition's look wins");
        for (Element element : Element.values()) {
            String layer = RangerStyles.layer(element, null);
            assertTrue(layer == null || effect("trail_" + layer) && effect("hit_" + layer), element + " -> " + layer);
        }
    }

    @Test
    void chargeStagesGrowWithTheCharge() {
        assertEquals(0, RangerStyles.chargeStage(0.0f));
        assertEquals(0, RangerStyles.chargeStage(Float.NaN));
        assertEquals(1, RangerStyles.chargeStage(0.2f));
        assertEquals(2, RangerStyles.chargeStage(0.5f));
        assertEquals(3, RangerStyles.chargeStage(1.0f));
        assertEquals(0xFF123456, RangerStyles.opaque(0x00123456));
    }

    @Test
    void everyScopeHasItsReticleTextureAndTheVignetteIsThere() {
        Path gui = Path.of("src/main/resources/assets/bubblegun/textures/gui/ranger");
        for (ScopeType scope : ScopeType.values()) {
            String texture = RangerStyles.scopeTexture(scope);
            assertEquals(scope.scoped(), texture != null, scope + " has a reticle only if it is a scope");
            if (texture != null) {
                assertTrue(Files.isRegularFile(gui.resolve(texture + ".png")), scope + " -> " + texture);
            }
        }
        assertTrue(Files.isRegularFile(gui.resolve("scope_vignette.png")));
    }
}
