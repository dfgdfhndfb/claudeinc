package com.example.bubblegun.client.slash;

import com.example.bubblegun.BubbleGunMod;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.Identifier;

import java.util.Map;

/**
 * The textures of the swing and impact effects ({@code textures/effect/}, drawn by
 * {@code tools/generate_slash_textures.py}): pixel art drawn unfiltered, like the game's own textures. On a trail,
 * {@code u} runs along its age (0 at the blade) and {@code v} along the blade line (0 at its inner end;
 * {@link #TIP_V} at the tip of a pointed blade, 1 past it). Some are animated: their frames are stacked one under
 * another and played in a loop ({@link #animate}).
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

    /** How long one frame of an animated texture shows, in ticks. */
    private static final double TICKS_PER_FRAME = 1.5;

    /** The frame counts of the animated textures (as drawn by the generator); the others have one. */
    private static final Map<Identifier, Integer> FRAMES = Map.of(
            CORE, 4,
            MAGIC, 4,
            EDGE_CORE, 4,
            RING, 4,
            CUT, 4);

    private SlashTextures() {
    }

    /** How many animation frames a texture holds (1 for a still one). */
    public static int frames(Identifier texture) {
        return FRAMES.getOrDefault(texture, 1);
    }

    /**
     * The buffer to draw a texture's shapes into: the buffer itself for a still texture, or one that shows the
     * animation frame of the moment (see {@link FlipbookConsumer}).
     */
    public static VertexConsumer animate(VertexConsumer buffer, Identifier texture) {
        int frames = frames(texture);
        if (frames <= 1) {
            return buffer;
        }
        int frame = (int) Math.floor(SlashClock.now() / TICKS_PER_FRAME);
        return new FlipbookConsumer(buffer, frame, frames);
    }

    private static Identifier texture(String name) {
        return Identifier.of(BubbleGunMod.MOD_ID, "textures/effect/" + name + ".png");
    }
}
