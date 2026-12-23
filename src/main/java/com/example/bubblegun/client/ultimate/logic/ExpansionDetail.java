package com.example.bubblegun.client.ultimate.logic;

import com.example.bubblegun.client.fx.FxQuality;

/**
 * How much of one of the expansion's ultimates is drawn this frame: the effects quality, the player's effect
 * intensity ({@code UltimateClientConfig.effectIntensity}) and the distance from the camera folded into one share of
 * the designed pieces, a brightness for the layers and a budget of pieces per pass. Every stage keeps its outline at
 * the lowest share (counts never drop below their minimum), so a Low, far, quarter-intensity cast still reads.
 *
 * @param quality   the effects quality
 * @param intensity the player's effect intensity, {@link #MIN_INTENSITY} to 1
 * @param share     the share of designed pieces drawn, {@link #MIN_SHARE} to 1
 * @param alpha     how bright the layers are, 0.55 to 1
 * @param budget    the most pieces one cast writes in one pass
 */
public record ExpansionDetail(FxQuality quality, float intensity, float share, float alpha, int budget) {

    /** The lowest intensity a player can choose. */
    public static final float MIN_INTENSITY = 0.25f;
    /** The lowest share of designed pieces anything is drawn with. */
    public static final float MIN_SHARE = 0.08f;
    /** Up to this share of an ability's reach the cast is drawn in full. */
    public static final double FULL_DETAIL_SHARE = 0.35;
    /** At the edge of its reach a cast keeps this share of its detail. */
    public static final float EDGE_SHARE = 0.4f;
    /** Pieces one cast may write in one pass at Ultra and full intensity (the others scale it down). */
    public static final int ULTRA_BUDGET = 9000;
    /** The smallest budget per pass, whatever the settings. */
    public static final int MIN_BUDGET = 900;

    /** Everything drawn: Ultra quality, full intensity, close by. */
    public static final ExpansionDetail FULL = of(FxQuality.ULTRA, 1.0f, 0.0, 1.0);

    /** A detail with its numbers kept in range. */
    public ExpansionDetail {
        quality = quality == null ? FxQuality.MEDIUM : quality;
        intensity = clampIntensity(intensity);
        share = Float.isFinite(share) ? Math.max(MIN_SHARE, Math.min(1.0f, share)) : 1.0f;
        alpha = Float.isFinite(alpha) ? Math.max(0.0f, Math.min(1.0f, alpha)) : 1.0f;
        budget = Math.max(MIN_BUDGET, budget);
    }

    /**
     * The detail of a cast {@code distance} blocks from the camera.
     *
     * @param reach how far the ability is seen, blocks; at or beyond it {@link #visible} is false
     */
    public static ExpansionDetail of(FxQuality quality, float intensity, double distance, double reach) {
        FxQuality safe = quality == null ? FxQuality.MEDIUM : quality;
        float chosen = clampIntensity(intensity);
        float near = distanceShare(distance, reach);
        float share = qualityShare(safe) * chosen * near;
        float alpha = 0.55f + 0.45f * chosen;
        int budget = Math.round(ULTRA_BUDGET * qualityShare(safe) * (0.4f + 0.6f * chosen) * Math.max(0.2f, near));
        return new ExpansionDetail(safe, chosen, share, alpha, budget);
    }

    /**
     * The share of detail kept at a distance: all of it up to {@link #FULL_DETAIL_SHARE} of the reach, falling
     * linearly to {@link #EDGE_SHARE} at the reach, nothing beyond it.
     */
    public static float distanceShare(double distance, double reach) {
        if (!(reach > 0.0) || !Double.isFinite(distance)) {
            return 0.0f;
        }
        double safe = Math.max(0.0, distance);
        if (safe >= reach) {
            return 0.0f;
        }
        double full = reach * FULL_DETAIL_SHARE;
        if (safe <= full) {
            return 1.0f;
        }
        double past = (safe - full) / (reach - full);
        return (float) (1.0 - past * (1.0 - EDGE_SHARE));
    }

    /** Whether a cast this far away is drawn at all. */
    public static boolean visible(double distance, double reach) {
        return distanceShare(distance, reach) > 0.0f;
    }

    /** The share of designed pieces each quality draws at full intensity. */
    public static float qualityShare(FxQuality quality) {
        return switch (quality == null ? FxQuality.MEDIUM : quality) {
            case LOW -> 0.35f;
            case MEDIUM -> 0.6f;
            case HIGH -> 0.85f;
            case ULTRA -> 1.0f;
        };
    }

    /** How many of {@code designed} pieces are drawn, at least one (none if none were designed). */
    public int count(int designed) {
        return count(designed, 1);
    }

    /** How many of {@code designed} pieces are drawn, at least {@code min} (and never more than designed). */
    public int count(int designed, int min) {
        if (designed <= 0) {
            return 0;
        }
        int kept = Math.round(designed * share);
        return Math.min(designed, Math.max(Math.min(designed, Math.max(0, min)), kept));
    }

    /** Whether layers meant for {@code min} quality and above are drawn. */
    public boolean has(FxQuality min) {
        return min == null || quality.ordinal() >= min.ordinal();
    }

    /** A layer's alpha {@code designed} (0..1) at this detail's brightness. */
    public float alpha(float designed) {
        return Float.isFinite(designed) ? Math.max(0.0f, Math.min(1.0f, designed * alpha)) : 0.0f;
    }

    /**
     * The density spawned particle effects play at: the intensity, thinned with distance like the geometry (the
     * effects engine already thins particles for the quality, so the quality is left out here).
     */
    public float density() {
        return Math.max(MIN_SHARE, Math.min(1.0f, share / qualityShare(quality)));
    }

    private static float clampIntensity(float intensity) {
        return Float.isFinite(intensity) ? Math.max(MIN_INTENSITY, Math.min(1.0f, intensity)) : 1.0f;
    }
}
