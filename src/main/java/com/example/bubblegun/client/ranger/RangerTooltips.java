package com.example.bubblegun.client.ranger;

import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.visual.VisualPalette;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Ranger weapons' rarity in tooltips: the name in the rarity's colour (a running rainbow for Supreme), the
 * tooltip frame in that colour ({@code TooltipFrames}), sparkling from Legendary up, and the rarity's frame corners
 * ({@code textures/gui/ranger/rarity_<rarity>.png}: a 32x32 frame whose 8x8 corners are drawn at the tooltip's
 * corners) when the texture is there.
 */
@Environment(EnvType.CLIENT)
public final class RangerTooltips {

    /** How fast Supreme runs through the rainbow, turns per second. */
    private static final float RAINBOW_SPEED = 0.25f;
    /** From this glow up the frame sparkles. */
    private static final float SPARKLING_GLOW = 0.6f;
    private static final int CORNER = 8;
    private static final int FRAME_TEXTURE = 32;

    private RangerTooltips() {
    }

    /** Colours the names of ranger weapons in tooltips. Call once from the client entrypoint. */
    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
            RangerHeld.Weapon weapon = RangerHeld.of(stack);
            if (weapon != null && !lines.isEmpty()) {
                Text name = lines.get(0);
                int rgb = color(weapon.entry().rarity());
                lines.set(0, name.copy().styled(style -> style.withColor(rgb)));
            }
        });
    }

    /** The frame colour of a ranger weapon's tooltip (0xRRGGBB), or -1 if the stack is not a ranger weapon. */
    public static int frameColor(ItemStack stack) {
        RangerHeld.Weapon weapon = RangerHeld.of(stack);
        return weapon == null ? -1 : color(weapon.entry().rarity());
    }

    /** Whether a ranger weapon's frame sparkles (Legendary and up); false for anything else. */
    public static boolean sparkles(ItemStack stack) {
        RangerHeld.Weapon weapon = RangerHeld.of(stack);
        return weapon != null && weapon.entry().rarity().glow() >= SPARKLING_GLOW;
    }

    /**
     * Draws the rarity frame's corners round a ranger weapon's tooltip, if its texture is there.
     *
     * @param z the tooltip's depth (the corners go just above it)
     */
    public static void drawCorners(DrawContext context, ItemStack stack, int left, int top, int right, int bottom,
                                   int z) {
        RangerHeld.Weapon weapon = RangerHeld.of(stack);
        if (weapon == null) {
            return;
        }
        Identifier frame = RangerTextures.gui("rarity_" + weapon.entry().rarity().id());
        if (!RangerTextures.present(frame)) {
            return;
        }
        int far = FRAME_TEXTURE - CORNER;
        context.getMatrices().push();
        context.getMatrices().translate(0.0f, 0.0f, z + 1.0f);
        context.drawTexture(frame, left - 2, top - 2, 0.0f, 0.0f, CORNER, CORNER, FRAME_TEXTURE, FRAME_TEXTURE);
        context.drawTexture(frame, right - CORNER + 2, top - 2, far, 0.0f, CORNER, CORNER, FRAME_TEXTURE,
                FRAME_TEXTURE);
        context.drawTexture(frame, left - 2, bottom - CORNER + 2, 0.0f, far, CORNER, CORNER, FRAME_TEXTURE,
                FRAME_TEXTURE);
        context.drawTexture(frame, right - CORNER + 2, bottom - CORNER + 2, far, far, CORNER, CORNER,
                FRAME_TEXTURE, FRAME_TEXTURE);
        context.getMatrices().pop();
    }

    /** A rarity's colour now (0xRRGGBB); Supreme runs through the rainbow. */
    public static int color(RangerRarity rarity) {
        if (rarity == RangerRarity.SUPREME) {
            float seconds = (Util.getMeasuringTimeMs() % 3_600_000L) / 1000.0f;
            return VisualPalette.rainbow(seconds * RAINBOW_SPEED) & 0xFFFFFF;
        }
        return rarity.color() & 0xFFFFFF;
    }
}
