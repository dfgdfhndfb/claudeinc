package com.example.bubblegun.visual;

import com.example.bubblegun.BubbleGunMod;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The look of every creature of the mod in its effects: what it is made of (how it appears, flinches and dies)
 * and its two colours, taken from its texture. Shared by the server (spawn, hurt and death bursts) and the client
 * (ambient touches).
 */
public final class CreatureVisuals {

    /** What a creature is made of, as far as its effects go. */
    public enum Style {
        /** Soap bubbles: pops into bubbles. */
        BUBBLE,
        /** Foam and soap: melts into puffs, flakes and droplets. */
        FOAM,
        /** Jellyfish: glows, pulses, fades into light. */
        JELLY,
        /** Crystal, amber, pearl and shell: shatters into shards. */
        CRYSTAL,
        /** Winged things: scatters into sparks and bubbles. */
        FLUTTER,
        /** Spirits of light: disperses into energy and a rainbow. */
        ASTRAL
    }

    /**
     * One creature's look.
     *
     * @param style     what it is made of
     * @param primary   its main colour (0xRRGGBB)
     * @param secondary its second colour
     * @param elite     whether it is an elite (a mini-boss): bigger effects, a reward burst on death
     */
    public record Look(Style style, int primary, int secondary, boolean elite) {

        /** The look of an ordinary creature. */
        public Look(Style style, int primary, int secondary) {
            this(style, primary, secondary, false);
        }
    }

    /** The look of a creature of the mod that is not in the table (never expected; kept safe). */
    public static final Look DEFAULT = new Look(Style.BUBBLE, VisualPalette.BUBBLE_ENERGY, VisualPalette.PASTEL_SKY);

    private static final Map<String, Look> BY_ID = Map.ofEntries(
            // The first minions.
            Map.entry("bubble_jellyfish", new Look(Style.JELLY, 0x8FE8FF, 0xFF9FE0)),
            Map.entry("kamikaze_jellyfish", new Look(Style.JELLY, 0xFF9A5A, VisualPalette.DIVINE_GOLD)),
            Map.entry("soap_slug", new Look(Style.FOAM, VisualPalette.PASTEL_MINT, VisualPalette.FOAM_WHITE)),
            // Battle minions.
            Map.entry("bubbleling", new Look(Style.BUBBLE, VisualPalette.BUBBLE_ENERGY, VisualPalette.PASTEL_SKY)),
            Map.entry("foam_ram", new Look(Style.FOAM, VisualPalette.FOAM_WHITE, VisualPalette.PASTEL_CREAM)),
            Map.entry("glow_jellyfish", new Look(Style.JELLY, 0x8FF0FF, 0xFFB0E8)),
            Map.entry("soap_bee", new Look(Style.FLUTTER, 0xFFC84A, VisualPalette.PASTEL_CREAM)),
            Map.entry("crystal_guardian", new Look(Style.CRYSTAL, 0xB48CFF, 0x9FE8FF)),
            Map.entry("foam_slime_bomber", new Look(Style.FOAM, VisualPalette.PASTEL_MINT, 0x9CE07A)),
            Map.entry("soap_dancer", new Look(Style.FLUTTER, VisualPalette.PASTEL_PINK, VisualPalette.PASTEL_SKY)),
            Map.entry("storm_jellyfish", new Look(Style.JELLY, 0x7FA8FF, 0xE8F4FF)),
            Map.entry("bubble_kraken", new Look(Style.JELLY, 0x5A46C8, VisualPalette.TURQUOISE)),
            Map.entry("astral_guardian", new Look(Style.ASTRAL, VisualPalette.DIVINE_GOLD, 0xFFF4D0)),
            // Wild creatures.
            Map.entry("bubble_crab", new Look(Style.CRYSTAL, 0xFFB0A0, VisualPalette.PASTEL_PINK)),
            Map.entry("foam_golem", new Look(Style.FOAM, VisualPalette.FOAM_WHITE, VisualPalette.SILVER)),
            Map.entry("amber_hopper", new Look(Style.CRYSTAL, 0xFFB347, VisualPalette.DIVINE_GOLD)),
            Map.entry("soap_moth", new Look(Style.FLUTTER, VisualPalette.PASTEL_SKY, VisualPalette.PASTEL_PINK)),
            Map.entry("pearl_turtle", new Look(Style.CRYSTAL, 0xF2E6FA, 0x9FE8FF)),
            Map.entry("bubble_mimic", new Look(Style.BUBBLE, VisualPalette.UNSTABLE_VIOLET, VisualPalette.TURQUOISE,
                    true)));

    private CreatureVisuals() {
    }

    /** The look of a creature of the mod, or {@code null} for anything else. */
    @Nullable
    public static Look of(Entity entity) {
        Identifier id = Registries.ENTITY_TYPE.getId(entity.getType());
        if (!BubbleGunMod.MOD_ID.equals(id.getNamespace())) {
            return null;
        }
        return BY_ID.getOrDefault(id.getPath(), DEFAULT);
    }

    /** The look of a creature known to be one of the mod's own (never {@code null}). */
    public static Look own(Entity entity) {
        Look look = of(entity);
        return look == null ? DEFAULT : look;
    }
}
