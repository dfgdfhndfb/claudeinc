package com.example.bubblegun.client.geo;

import java.util.Locale;
import java.util.Optional;

/**
 * How a bone's cubes are drawn. A bone takes its layer from a suffix of its name ({@code _glow} or
 * {@code _emissive}, {@code _translucent} or {@code _glass}), from the model's layer config, or else from its
 * parent; bones of the root are {@link #CUTOUT} by default.
 */
public enum GeoLayer {
    /** Opaque, with fully transparent pixels cut out. */
    CUTOUT,
    /** See-through, sorted back to front (bubbles, glass, liquid). */
    TRANSLUCENT,
    /** Glowing: drawn at full brightness whatever the light. */
    EMISSIVE;

    /** The layer a bone's name asks for by its suffix, if any. */
    public static Optional<GeoLayer> fromSuffix(String boneName) {
        String name = boneName.toLowerCase(Locale.ROOT);
        if (name.endsWith("_glow") || name.endsWith("_emissive")) {
            return Optional.of(EMISSIVE);
        }
        if (name.endsWith("_translucent") || name.endsWith("_glass")) {
            return Optional.of(TRANSLUCENT);
        }
        return Optional.empty();
    }

    /**
     * The layer named in a config file ({@code cutout}, {@code translucent} or {@code emissive}, any case).
     *
     * @throws IllegalArgumentException for any other name
     */
    public static GeoLayer byName(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "cutout", "opaque" -> CUTOUT;
            case "translucent" -> TRANSLUCENT;
            case "emissive", "glow" -> EMISSIVE;
            default -> throw new IllegalArgumentException("unknown layer \"" + name
                    + "\" (expected cutout, translucent or emissive)");
        };
    }
}
