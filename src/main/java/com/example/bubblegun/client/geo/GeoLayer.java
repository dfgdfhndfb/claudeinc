package com.example.bubblegun.client.geo;

import java.util.Locale;
import java.util.Optional;

/**
 * How a bone's cubes are drawn. A bone takes its layer from the model's layer config ({@link GeoLayerConfig}),
 * else from a suffix of its name ({@code _glow} or {@code _emissive}, {@code _translucent} or {@code _glass},
 * {@code _crystal} or {@code _iridescent}, {@code _pearl}, {@code _channel}), else from its parent; bones of the
 * root are {@link #CUTOUT} by default.
 *
 * <p>The last three are BubbleFX surface materials. Under an Iris shader pack, or if the effect shaders did not
 * load, they fall back to the plain layers: iridescent to translucent, pearl to cut-out, channel to emissive.
 */
public enum GeoLayer {
    /** Opaque, with fully transparent pixels cut out. */
    CUTOUT,
    /** See-through, sorted back to front (bubbles, glass, liquid). */
    TRANSLUCENT,
    /** Glowing: drawn at full brightness whatever the light, and into the bloom. */
    EMISSIVE,
    /**
     * Crystal or soap film: see-through, with colours that run with the angle of view and with time, deeper and
     * darker towards the middle (the texture's alpha and shade set the depth).
     */
    IRIDESCENT,
    /** Mother of pearl: cut-out like {@link #CUTOUT}, with a faint shifting sheen over the texture. */
    PEARL,
    /** Energy channel: glowing like {@link #EMISSIVE}, with waves of brighter light running up it, and blooming. */
    CHANNEL;

    /** The layer a bone's name asks for by its suffix, if any. */
    public static Optional<GeoLayer> fromSuffix(String boneName) {
        String name = boneName.toLowerCase(Locale.ROOT);
        if (name.endsWith("_glow") || name.endsWith("_emissive")) {
            return Optional.of(EMISSIVE);
        }
        if (name.endsWith("_translucent") || name.endsWith("_glass")) {
            return Optional.of(TRANSLUCENT);
        }
        if (name.endsWith("_crystal") || name.endsWith("_iridescent")) {
            return Optional.of(IRIDESCENT);
        }
        if (name.endsWith("_pearl")) {
            return Optional.of(PEARL);
        }
        if (name.endsWith("_channel")) {
            return Optional.of(CHANNEL);
        }
        return Optional.empty();
    }

    /**
     * The layer named in a config file ({@code cutout}, {@code translucent}, {@code emissive}, {@code iridescent},
     * {@code pearl} or {@code channel}; any case).
     *
     * @throws IllegalArgumentException for any other name
     */
    public static GeoLayer byName(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "cutout", "opaque" -> CUTOUT;
            case "translucent" -> TRANSLUCENT;
            case "emissive", "glow" -> EMISSIVE;
            case "iridescent", "crystal" -> IRIDESCENT;
            case "pearl" -> PEARL;
            case "channel" -> CHANNEL;
            default -> throw new IllegalArgumentException("unknown layer \"" + name
                    + "\" (expected cutout, translucent, emissive, iridescent, pearl or channel)");
        };
    }
}
