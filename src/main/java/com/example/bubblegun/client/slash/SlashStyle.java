package com.example.bubblegun.client.slash;

import com.example.bubblegun.warrior.WarriorMove;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * How one warrior weapon's swings look: the colours, textures and sizes of its trails, how long they last, when
 * the air around them ripples and when the blade leaves afterimages. Each weapon has its own
 * ({@link SlashStyles}); the move being played scales it (a charged blow or a special shows more than a combo
 * step).
 *
 * @param core        colour of the crisp inner cut (0xRRGGBB)
 * @param glow        colour of the outer glow
 * @param offGlow     colour of the outer glow of a pair's second half
 * @param glowTexture texture of the outer glow (a heavy blade's is wider)
 * @param extra       a third layer: wavering magic or a dark shadow, or {@code null}
 * @param life        ticks an arc slash lasts
 * @param bladeLife   ticks the plain trail of a fast blade lasts (outside the strike itself)
 * @param halo        glow past the blade's tip, in blocks
 * @param taper       how much the trail narrows towards its end, 0 (not at all) to 1 (to a line)
 * @param minSpeed    speed of the blade's tip at which its trail starts showing, blocks per tick
 * @param fullSpeed   speed at which it shows fully
 * @param air         strength 0..1 of the rippling air behind ordinary blows
 * @param heavyAir    strength 0..1 of the rippling air behind charged blows and specials
 * @param ghosts      afterimages the blade leaves on the moves in {@code ghostMoves}
 * @param ghostMoves  the moves fast enough to leave afterimages
 * @param rainbow     whether the glow shimmers through the rainbow (the legendary weapon)
 * @param sparks      the pixel fragments and sparks thrown off along the blade's path while it strikes
 */
@Environment(EnvType.CLIENT)
public record SlashStyle(int core, int glow, int offGlow, Identifier glowTexture, @Nullable Extra extra, float life,
                         float bladeLife, float halo, float taper, float minSpeed, float fullSpeed, float air,
                         float heavyAir, int ghosts, Set<WarriorMove> ghostMoves, boolean rainbow, Sparks sparks) {

    /** What the third layer is. */
    public enum ExtraKind {
        /** Wavering streaks and sparkles of magic, added as light. */
        MAGIC,
        /** A smoky shadow, blended over the world. */
        DARK
    }

    /**
     * A third layer of a trail.
     *
     * @param kind     what it is
     * @param color    its colour (0xRRGGBB)
     * @param strength its strength 0..1
     */
    public record Extra(ExtraKind kind, int color, float strength) {

        /** The texture it is drawn with. */
        public Identifier texture() {
            return kind == ExtraKind.MAGIC ? SlashTextures.MAGIC : SlashTextures.DARK;
        }
    }

    /** What a striking blade throws off along its path (see {@code SwingSparks}). */
    public enum SparkKind {
        /** Bright streaks and glints of steel. */
        STEEL,
        /** Sparkles and motes of magic in the trail's colours. */
        MAGIC,
        /** Wisps of shadow with sparkles of light in them. */
        SHADOW,
        /** Hot streaks and embers falling away. */
        EMBER,
        /** Little bubbles bursting off the fists. */
        BUBBLE,
        /** Shards of crystal shimmering through the rainbow. */
        PRISM,
        /** Shards and motes of raw energy. */
        SHARD
    }

    /**
     * The fragments a striking blade throws off.
     *
     * @param kind what they are
     * @param rate how many per tick at a full-speed strike, at the standard effect level
     */
    public record Sparks(SparkKind kind, float rate) {

        public Sparks {
            if (!(rate >= 0.0f)) {
                throw new IllegalArgumentException("spark rate must not be negative, got " + rate);
            }
        }
    }

    public SlashStyle {
        if (!(life > 0.0f) || !(bladeLife > 0.0f) || !(fullSpeed > minSpeed) || ghosts < 0) {
            throw new IllegalArgumentException("bad slash style: life " + life + ", blade life " + bladeLife
                    + ", speeds " + minSpeed + ".." + fullSpeed + ", ghosts " + ghosts);
        }
        ghostMoves = Set.copyOf(ghostMoves);
    }

    /** Starts a style from its two main colours, with the defaults of a one-handed blade. */
    public static Builder builder(int core, int glow) {
        return new Builder(core, glow);
    }

    /** Builds a {@link SlashStyle}. */
    public static final class Builder {

        private final int core;
        private final int glow;
        private int offGlow;
        private Identifier glowTexture = SlashTextures.GLOW;
        @Nullable
        private Extra extra;
        private float life = 5.0f;
        private float bladeLife = 2.5f;
        private float halo = 0.18f;
        private float taper = 0.6f;
        private float minSpeed = 0.45f;
        private float fullSpeed = 1.4f;
        private float air;
        private float heavyAir;
        private int ghosts;
        private Set<WarriorMove> ghostMoves = Set.of();
        private boolean rainbow;
        private Sparks sparks = new Sparks(SparkKind.STEEL, 1.5f);

        private Builder(int core, int glow) {
            this.core = core;
            this.glow = glow;
            this.offGlow = glow;
        }

        /** The glow colour of a pair's second half. */
        public Builder offGlow(int color) {
            this.offGlow = color;
            return this;
        }

        /** A wider, denser glow, for heavy blades. */
        public Builder wide() {
            this.glowTexture = SlashTextures.WIDE;
            return this;
        }

        /** The glow of a broad edge (an axe's bit, a fist): even along the edge. */
        public Builder edgeGlow() {
            this.glowTexture = SlashTextures.EDGE_GLOW;
            return this;
        }

        /** A third layer of wavering magic in a colour. */
        public Builder magic(int color, float strength) {
            this.extra = new Extra(ExtraKind.MAGIC, color, strength);
            return this;
        }

        /** A third layer of dark shadow in a colour. */
        public Builder dark(int color, float strength) {
            this.extra = new Extra(ExtraKind.DARK, color, strength);
            return this;
        }

        /** How long an arc slash and the plain trail last, in ticks. */
        public Builder life(float arc, float blade) {
            this.life = arc;
            this.bladeLife = blade;
            return this;
        }

        /** Glow past the tip, in blocks. */
        public Builder halo(float blocks) {
            this.halo = blocks;
            return this;
        }

        /** How much the trail narrows towards its end, 0..1. */
        public Builder taper(float amount) {
            this.taper = amount;
            return this;
        }

        /** Tip speeds (blocks per tick) at which the trail starts showing and shows fully. */
        public Builder speeds(float min, float full) {
            this.minSpeed = min;
            this.fullSpeed = full;
            return this;
        }

        /** Strength of the rippling air behind ordinary and heavy blows, 0..1. */
        public Builder air(float ordinary, float heavy) {
            this.air = ordinary;
            this.heavyAir = heavy;
            return this;
        }

        /** Afterimages left on some moves. */
        public Builder ghosts(int count, WarriorMove... moves) {
            this.ghosts = count;
            this.ghostMoves = Set.of(moves);
            return this;
        }

        /** Makes the glow shimmer through the rainbow. */
        public Builder rainbow() {
            this.rainbow = true;
            return this;
        }

        /** What the blade throws off along its path while it strikes, and how many per tick at full speed. */
        public Builder sparks(SparkKind kind, float rate) {
            this.sparks = new Sparks(kind, rate);
            return this;
        }

        public SlashStyle build() {
            return new SlashStyle(core, glow, offGlow, glowTexture, extra, life, bladeLife, halo, taper, minSpeed,
                    fullSpeed, air, heavyAir, ghosts, ghostMoves, rainbow, sparks);
        }
    }
}
