package com.example.bubblegun.client.ranger;

import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.visual.VisualPalette;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Ranger weapons' rarity in inventories (docs/ranger/LOOK.md section 5): the name in the rarity's colour (Mythic
 * pulsing, Supreme a rainbow running along its letters), the tooltip frame in that colour ({@code TooltipFrames}),
 * sparkling from Legendary up, and the rarity's frame under the weapon in its slot
 * ({@code textures/gui/ranger/rarity_<rarity>.png}: 72x72 texels over the 18x18 slot; Supreme's has 16 frames of
 * a running rainbow stacked downwards, picked here by time, as plain GUI textures do not animate).
 */
@Environment(EnvType.CLIENT)
public final class RangerTooltips {

    /** How fast Supreme's rainbow runs, turns per second, and how far it shifts per letter. */
    private static final float RAINBOW_SPEED = 0.25f;
    private static final float RAINBOW_PER_LETTER = 0.06f;
    /** Mythic's pulse: rate in radians per second and the darkest it gets. */
    private static final float PULSE_RATE = 3.0f;
    private static final float PULSE_LOW = 0.72f;
    /** From this glow up the frame sparkles. */
    private static final float SPARKLING_GLOW = 0.6f;
    private static final int SLOT = 18;
    private static final int FRAME_TEXELS = 72;
    private static final int SUPREME_FRAMES = 16;
    /** Supreme's frame time: two ticks per frame, as its {@code .mcmeta} says. */
    private static final long SUPREME_FRAME_MS = 100L;

    private RangerTooltips() {
    }

    /** Colours the names of ranger weapons in tooltips. Call once from the client entrypoint. */
    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
            RangerHeld.Weapon weapon = RangerHeld.of(stack);
            if (weapon != null && !lines.isEmpty()) {
                lines.set(0, name(lines.get(0), weapon.entry().rarity()));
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
     * Draws a ranger weapon's rarity frame in its slot, under the item.
     *
     * @param x the slot's item position (the frame starts a pixel up and left)
     * @param y the slot's item position
     * @return whether a frame was drawn (false for other items, or if the texture is missing)
     */
    public static boolean drawSlotFrame(DrawContext context, ItemStack stack, int x, int y) {
        RangerHeld.Weapon weapon = RangerHeld.of(stack);
        if (weapon == null) {
            return false;
        }
        RangerRarity rarity = weapon.entry().rarity();
        Identifier frame = RangerTextures.gui("rarity_" + rarity.id());
        if (!RangerTextures.present(frame)) {
            return false;
        }
        int frames = rarity == RangerRarity.SUPREME ? SUPREME_FRAMES : 1;
        int current = (int) ((Util.getMeasuringTimeMs() / SUPREME_FRAME_MS) % frames);
        context.drawTexture(frame, x - 1, y - 1, SLOT, SLOT, 0.0f, current * FRAME_TEXELS, FRAME_TEXELS,
                FRAME_TEXELS, FRAME_TEXELS, FRAME_TEXELS * frames);
        return true;
    }

    /** A rarity's colour now (0xRRGGBB): Mythic pulses, Supreme runs through the rainbow. */
    public static int color(RangerRarity rarity) {
        float seconds = seconds();
        return switch (rarity) {
            case SUPREME -> VisualPalette.rainbow(seconds * RAINBOW_SPEED) & 0xFFFFFF;
            case MYTHIC -> scale(rarity.color(), pulse(seconds));
            default -> rarity.color() & 0xFFFFFF;
        };
    }

    /** A weapon's name in its rarity's colour; Supreme's letter by letter along the rainbow. */
    private static Text name(Text name, RangerRarity rarity) {
        if (rarity != RangerRarity.SUPREME) {
            int rgb = color(rarity);
            return name.copy().styled(style -> style.withColor(rgb));
        }
        String letters = name.getString();
        Style base = name.getStyle();
        float phase = seconds() * RAINBOW_SPEED;
        MutableText rainbow = Text.empty();
        int index = 0;
        for (int offset = 0; offset < letters.length(); ) {
            int codePoint = letters.codePointAt(offset);
            int rgb = VisualPalette.rainbow(phase + index * RAINBOW_PER_LETTER) & 0xFFFFFF;
            rainbow.append(Text.literal(new String(Character.toChars(codePoint))).setStyle(base.withColor(rgb)));
            offset += Character.charCount(codePoint);
            index++;
        }
        return rainbow;
    }

    private static float pulse(float seconds) {
        return PULSE_LOW + (1.0f - PULSE_LOW) * (0.5f + 0.5f * (float) Math.sin(seconds * PULSE_RATE));
    }

    private static int scale(int rgb, float factor) {
        int red = Math.round(((rgb >> 16) & 0xFF) * factor);
        int green = Math.round(((rgb >> 8) & 0xFF) * factor);
        int blue = Math.round((rgb & 0xFF) * factor);
        return (red << 16) | (green << 8) | blue;
    }

    private static float seconds() {
        return (Util.getMeasuringTimeMs() % 3_600_000L) / 1000.0f;
    }
}
