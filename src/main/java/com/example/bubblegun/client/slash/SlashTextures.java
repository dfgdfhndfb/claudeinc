package com.example.bubblegun.client.slash;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Identifier;

/**
 * The textures of the swing and impact effects ({@code textures/effect/}, drawn by
 * {@code tools/generate_slash_textures.py}). On a trail, {@code u} runs along its age (0 at the blade) and
 * {@code v} along the blade line (0 at its inner end; {@link #TIP_V} at the tip of a pointed blade, 1 past it).
 */
@Environment(EnvType.CLIENT)
public final class SlashTextures {

    /** Where a pointed blade's tip lies across its trail textures; past it is the glow beyond the tip. */
    public static final float TIP_V = 0.8f;

    /** The crisp inner cut along a tip's path. */
    public static final Identifier CORE = texture("slash_core");
    /** The broad glow around a tip's path, dissolving into wisps. */
    public static final Identifier GLOW = texture("slash_glow");
    /** A heavy blade's dense, rippling band of light. */
    public static final Identifier WIDE = texture("slash_wide");
    /** Wavering streaks of magic with sparkles. */
    public static final Identifier MAGIC = texture("slash_magic");
    /** A dark, smoky shadow behind a cut (blended). */
    public static final Identifier DARK = texture("slash_dark");
    /** The bright band right behind a broad edge. */
    public static final Identifier EDGE_CORE = texture("edge_core");
    /** The soft glow over a broad edge's swept band. */
    public static final Identifier EDGE_GLOW = texture("edge_glow");
    /** Ripples of air pushed aside by a blade (blended). */
    public static final Identifier AIR = texture("air_wave");
    /** A shock ring: u around it, v from its inside to its bright front. */
    public static final Identifier RING = texture("wave_ring");
    /** The glow around a spinning chakram: three arcs chasing each other round. */
    public static final Identifier CHAKRAM_RING = texture("chakram_ring");
    /** A cut of light: u along it, v across. */
    public static final Identifier CUT = texture("energy_cut");
    /** Cracks of energy running out over the ground from the centre. */
    public static final Identifier CRACKS = texture("ground_crack");
    /** A starburst of steel striking steel. */
    public static final Identifier STAR = texture("impact_star");

    private SlashTextures() {
    }

    private static Identifier texture(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/effect/" + name + ".png");
    }
}
