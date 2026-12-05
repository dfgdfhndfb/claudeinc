package com.example.bubblegun.visual;

import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;

/**
 * The colours of Bubble Mod by meaning (0xRRGGBB), shared by every effect so new content fits in. Mirrors
 * {@code tools/visual_style.py}; {@code docs/visual_style.md} explains when to use which.
 */
public final class VisualPalette {

    /** Blue-turquoise: bubble energy, the mod's signature. */
    public static final int BUBBLE_ENERGY = 0x5ADCEB;
    public static final int TURQUOISE = 0x40E8D8;
    /** White and silver: purity, foam and light. */
    public static final int FOAM_WHITE = 0xF4F8FC;
    public static final int SILVER = 0xC4CEDE;
    /** Deep blue: magic and rare effects. */
    public static final int DEEP_MAGIC = 0x3A5AE8;
    /** Violet: dark and unstable energy. */
    public static final int UNSTABLE_VIOLET = 0x9A4BE0;
    /** Gold: divine power and the highest rarities. */
    public static final int DIVINE_GOLD = 0xFFD45A;
    /** Hot metal: sparks of struck steel. */
    public static final int EMBER = 0xFF9632;
    /** Soft pastels: ordinary creatures and decoration. */
    public static final int PASTEL_PINK = 0xFFC4D6;
    public static final int PASTEL_MINT = 0xBEECD6;
    public static final int PASTEL_SKY = 0xC8D6FF;
    public static final int PASTEL_CREAM = 0xFFE8BA;

    /** Rarity accents, from common to mythic (the accessory rarities use the same). */
    public static final int RARITY_COMMON = 0xA7A39A;
    public static final int RARITY_UNCOMMON = 0x5FCB6A;
    public static final int RARITY_RARE = 0x3E8EF0;
    public static final int RARITY_EPIC = 0xA060E8;
    public static final int RARITY_LEGENDARY = 0xF0B040;
    public static final int RARITY_MYTHIC = 0xF2E6FA;

    private VisualPalette() {
    }

    /** The accent of a vanilla rarity. */
    public static int rarity(Rarity rarity) {
        return switch (rarity) {
            case COMMON -> RARITY_COMMON;
            case UNCOMMON -> RARITY_UNCOMMON;
            case RARE -> RARITY_RARE;
            case EPIC -> RARITY_EPIC;
        };
    }

    /** A bright colour of the soap-film rainbow at {@code hue} (any number; wraps round). */
    public static int rainbow(float hue) {
        return MathHelper.hsvToRgb(MathHelper.fractionalPart(hue), 0.55f, 1.0f);
    }
}
