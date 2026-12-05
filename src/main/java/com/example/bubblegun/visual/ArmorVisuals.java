package com.example.bubblegun.visual;

import com.example.bubblegun.armor.SummonerArmorItem;
import com.example.bubblegun.armor.SummonerArmorTier;
import com.example.bubblegun.armor.SummonerSetBonus;
import com.example.bubblegun.armor.WarriorArmorItem;
import com.example.bubblegun.armor.WarriorArmorTier;
import com.example.bubblegun.armor.WarriorSetBonus;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The look of the mod's armour sets in their effects (aura, putting on, being struck): the colours of each set's
 * glowing inserts and what drifts off it. Better sets glow more. Shared by the server (hits) and the client
 * (auras, equipping).
 */
public final class ArmorVisuals {

    /** What drifts off a set. */
    public enum Kind {
        /** Flakes of foam. */
        FOAM,
        /** Little bubbles. */
        BUBBLE,
        /** Glowing bubbles in the set's colour. */
        GLOW,
        /** Sparks in the set's colour. */
        SPARK
    }

    /**
     * One set's look.
     *
     * @param id        the set's id (as in {@code armor_set.bubblegun.<id>})
     * @param primary   the colour of its inserts (0xRRGGBB)
     * @param secondary its second colour
     * @param kind      what drifts off it
     * @param rank      0 (first set) to 4 (best set): more particles, rings and runes
     * @param rainbow   whether its colour runs through the rainbow
     * @param warrior   whether it is warrior plate (struck, it throws steel sparks)
     */
    public record Look(String id, int primary, int secondary, Kind kind, int rank, boolean rainbow, boolean warrior) {
    }

    private static final Map<SummonerArmorTier, Look> SUMMONER = Map.of(
            SummonerArmorTier.FOAM, new Look(SummonerArmorTier.FOAM.id(),
                    0xC8D6E2, VisualPalette.FOAM_WHITE, Kind.FOAM, 0, false, false),
            SummonerArmorTier.JELLY, new Look(SummonerArmorTier.JELLY.id(),
                    0x46D278, 0xC8FFD2, Kind.GLOW, 1, false, false),
            SummonerArmorTier.PEARL, new Look(SummonerArmorTier.PEARL.id(),
                    0x6EC8F0, 0xE1EBFF, Kind.SPARK, 2, false, false),
            SummonerArmorTier.RAINBOW, new Look(SummonerArmorTier.RAINBOW.id(),
                    0xDC78E6, 0xFFDCFA, Kind.SPARK, 3, true, false),
            SummonerArmorTier.BUBBLE_KING, new Look(SummonerArmorTier.BUBBLE_KING.id(),
                    0xFFB43C, 0x9696DC, Kind.GLOW, 4, false, false));

    private static final Map<WarriorArmorTier, Look> WARRIOR = Map.of(
            WarriorArmorTier.FOAM_SQUIRE, new Look(WarriorArmorTier.FOAM_SQUIRE.id(),
                    0xC4D6E0, VisualPalette.FOAM_WHITE, Kind.FOAM, 0, false, true),
            WarriorArmorTier.BRASS_FROTH, new Look(WarriorArmorTier.BRASS_FROTH.id(),
                    0x46D278, 0xF0CCA0, Kind.BUBBLE, 1, false, true),
            WarriorArmorTier.GEYSER_GUARD, new Look(WarriorArmorTier.GEYSER_GUARD.id(),
                    0x6ED2FA, 0xD6FAFF, Kind.BUBBLE, 2, false, true),
            WarriorArmorTier.DIAMOND_SURGE, new Look(WarriorArmorTier.DIAMOND_SURGE.id(),
                    0x82ECF0, 0xDECCFA, Kind.SPARK, 3, false, true),
            WarriorArmorTier.TSUNAMI_LORD, new Look(WarriorArmorTier.TSUNAMI_LORD.id(),
                    0xFFB43C, 0xFFF0B4, Kind.GLOW, 4, false, true));

    private ArmorVisuals() {
    }

    /** The look of an armour piece of the mod, or {@code null} for anything else. */
    @Nullable
    public static Look of(ItemStack stack) {
        if (stack.getItem() instanceof SummonerArmorItem piece) {
            return SUMMONER.get(piece.getTier());
        }
        if (stack.getItem() instanceof WarriorArmorItem piece) {
            return WARRIOR.get(piece.getTier());
        }
        return null;
    }

    /** The look of the set a player wears in full, or {@code null}. Works on the client too. */
    @Nullable
    public static Look fullSet(PlayerEntity player) {
        SummonerArmorTier summoner = SummonerSetBonus.fullSet(player);
        if (summoner != null) {
            return SUMMONER.get(summoner);
        }
        WarriorArmorTier warrior = WarriorSetBonus.fullSet(player);
        return warrior == null ? null : WARRIOR.get(warrior);
    }

    /** The colour of a set at a moment (the rainbow set runs through the rainbow). */
    public static int color(Look look, float time) {
        return look.rainbow() ? VisualPalette.rainbow(time * 0.01f) : look.primary();
    }

    /** A particle drifting off a set. */
    public static ParticleEffect particle(Look look, Random random, float time) {
        int color = random.nextFloat() < 0.3f ? look.secondary() : color(look, time);
        return switch (look.kind()) {
            case FOAM -> random.nextBoolean() ? BubbleParticles.FOAM_FLAKE : BubbleParticles.ENERGY_MOTE.of(color);
            case BUBBLE -> random.nextBoolean() ? BubbleParticles.TINY_BUBBLE : BubbleParticles.ENERGY_MOTE.of(color);
            case GLOW -> BubbleParticles.GLOWING_BUBBLE.of(color, 0.7f);
            case SPARK -> BubbleParticles.MAGIC_SPARK.of(color, 0.6f);
        };
    }
}
