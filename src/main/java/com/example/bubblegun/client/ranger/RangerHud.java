package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.ui.HudRings;
import com.example.bubblegun.ranger.core.AmmoFamily;
import com.example.bubblegun.ranger.core.AmmoKind;
import com.example.bubblegun.ranger.core.FireController;
import com.example.bubblegun.ranger.core.RangerFireMode;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.ranger.net.RangerStatePayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The ranger's HUD while a ranger weapon is held, at the bottom right, on the HUD sheets of docs/ranger/LOOK.md
 * section 8 (4 texels per GUI pixel; anything missing is drawn in code): the ammunition panel with the selected
 * ammunition's icon, rounds loaded and in reserve, and the magazine as pips of the weapon's ammunition family
 * (a special charge's pips lit); above it the fire mode's icon and name with the mode key; below it the draw or
 * charge bar and the weapon's energy bar, cropped by their progress and changing look when full; the special
 * attack's cooldown ring with its key; a flashing warning while jammed or out of ammunition. At the crosshair: a
 * bow's draw arc (white once full), a crossbow's ready marks, the spread of pistols and rifles as four ticks that
 * open while firing, and the reload clock while reloading.
 *
 * <p>Numbers come from the local prediction ({@link RangerInput}), which follows the server's state.
 */
@Environment(EnvType.CLIENT)
public final class RangerHud {

    /** GUI pixels per texel of the HUD sheets. */
    private static final int TEXELS = 4;
    private static final int PANEL_WIDTH = 104;
    private static final int PANEL_HEIGHT = 22;
    /** The panel sheet's parts, GUI pixels: left edge, repeated middle, right edge. */
    private static final int PANEL_LEFT = 24;
    private static final int PANEL_MIDDLE = 48;
    private static final int PANEL_RIGHT = 8;
    private static final int PANEL_SHEET_WIDTH = 80;
    private static final int MARGIN = 6;
    private static final int BAR_WIDTH = 64;
    private static final int BAR_HEIGHT = 8;
    private static final int MODE_ICON = 16;
    /** Ammunition pips: a cell of the sheet, GUI pixels, and how they are drawn. */
    private static final int PIP_WIDTH = 8;
    private static final int PIP_HEIGHT = 12;
    private static final int PIP_SHOWN_WIDTH = 5;
    private static final int PIP_SHOWN_HEIGHT = 8;
    private static final int MAX_PIPS = 16;
    private static final int RELOAD_SIZE = 24;
    private static final int RELOAD_FRAMES = 16;
    private static final int RING_RADIUS = 7;
    private static final int DRAW_RADIUS = 10;
    private static final int READY_GAP = 9;
    /** Spread ticks: pixels from the crosshair at rest, and per degree of spread. */
    private static final int SPREAD_BASE = 4;
    private static final float SPREAD_PIXELS = 1.6f;
    private static final int MAX_SPREAD_PIXELS = 18;
    private static final int RELOAD_COLOR = 0xFFA8F3FF;
    private static final int ENERGY_LOW = 0xFF5ADCEB;
    private static final int ENERGY_HIGH = 0xFFFF6A3A;
    private static final int WARNING = 0xFFFF6060;
    private static final int TICK_COLOR = 0xC0FFFFFF;

    private static final Identifier PANEL = RangerTextures.gui("hud_ammo_panel");
    private static final Identifier PIPS = RangerTextures.gui("hud_ammo_pips");
    private static final Identifier CHARGE_BAR = RangerTextures.gui("hud_charge_bar");
    private static final Identifier ENERGY_BAR = RangerTextures.gui("hud_energy_bar");
    private static final Identifier RELOAD = RangerTextures.gui("hud_reload");

    private RangerHud() {
    }

    /** Draws the HUD; called from the HUD callback. */
    public static void render(DrawContext context, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        RangerHeld.Weapon weapon = player == null ? null : RangerHeld.held(player);
        FireController controller = RangerInput.controller();
        if (player == null || weapon == null || controller == null || client.options.hudHidden
                || player.isSpectator()) {
            return;
        }
        float tickDelta = counter.getTickDelta(true);
        TextRenderer font = client.textRenderer;
        RangerStatePayload state = RangerInput.state();
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        boolean scoped = RangerView.scope(tickDelta) > 0.5f;
        if (!scoped && client.options.getPerspective().isFirstPerson()) {
            crosshair(context, player, weapon, controller, width / 2, height / 2, tickDelta);
        }
        RenderSystem.enableBlend();
        int left = width - PANEL_WIDTH - MARGIN;
        int barsHeight = (BAR_HEIGHT + 1) * 2;
        int top = height - MARGIN - barsHeight - PANEL_HEIGHT;

        panel(context, left, top, weapon);
        ItemStack ammo = ammoIcon(state.ammo());
        if (!ammo.isEmpty()) {
            context.drawItem(ammo, left + 3, top + 3);
        }
        boolean bow = weapon.spec().directFeed();
        String loaded = bow ? Integer.toString(state.reserve()) : Integer.toString(controller.magazine());
        int ammoColor = controller.magazine() == 0 && !bow ? WARNING : BubbleGui.TEXT;
        context.getMatrices().push();
        context.getMatrices().translate(left + 25, top + 4, 0.0f);
        context.getMatrices().scale(1.5f, 1.5f, 1.0f);
        context.drawText(font, loaded, 0, 0, ammoColor, true);
        context.getMatrices().pop();
        if (!bow) {
            context.drawText(font, "/ " + state.reserve(), left + 27 + Math.round(font.getWidth(loaded) * 1.5f),
                    top + 8, BubbleGui.DIM_TEXT, false);
            pips(context, left + 4, top - PIP_SHOWN_HEIGHT - 2, weapon, controller, state.ammo());
        }

        // Fire mode: icon, name and the key that switches it, above the panel's right end.
        RangerFireMode mode = controller.mode();
        int modeY = top - MODE_ICON - (bow ? 2 : PIP_SHOWN_HEIGHT + 4);
        int iconX = left + PANEL_WIDTH - MODE_ICON;
        Identifier modeIcon = RangerTextures.gui("hud_mode_" + mode.id());
        Text modeName = Text.translatable("hud.bubblegun.ranger.mode." + mode.id());
        int nameX = iconX - 3 - font.getWidth(modeName);
        if (RangerTextures.present(modeIcon)) {
            context.drawTexture(modeIcon, iconX, modeY, MODE_ICON, MODE_ICON, 0.0f, 0.0f, MODE_ICON * TEXELS,
                    MODE_ICON * TEXELS, MODE_ICON * TEXELS, MODE_ICON * TEXELS);
        } else {
            nameX = left + PANEL_WIDTH - font.getWidth(modeName);
        }
        context.drawTextWithShadow(font, modeName, nameX, modeY + 4, BubbleGui.ICE_BLUE);
        if (weapon.spec().modes().size() > 1) {
            String key = RangerInput.modeKey().getBoundKeyLocalizedText().getString();
            BubbleGui.keyCap(context, font, key, nameX - font.getWidth(key) - 10, modeY + 3);
        }

        // Bars under the panel: draw or charge, then energy.
        int barX = left + PANEL_WIDTH - BAR_WIDTH;
        int barY = top + PANEL_HEIGHT + 1;
        if (controller.charging()) {
            float charge = RangerInput.charge(tickDelta);
            bar(context, CHARGE_BAR, barX, barY, charge, charge >= 1.0f ? 0xFFFFFFFF : weapon.accent());
        }
        if (state.energy() > 0.0f) {
            float energy = Math.min(1.0f, state.energy());
            bar(context, ENERGY_BAR, barX, barY + BAR_HEIGHT + 1, energy, energy >= 1.0f && (player.age / 3) % 2 == 0
                    ? 0xFFFFFFFF : lerpColor(ENERGY_LOW, ENERGY_HIGH, energy));
        }

        // The special attack's cooldown, with its key.
        if (weapon.spec().hasSpecial()) {
            int ringX = left - RING_RADIUS - 6;
            int ringY = top + PANEL_HEIGHT / 2;
            float ready = 1.0f - controller.specialLeft() / (float) Math.max(1, controller.specialTotal());
            HudRings.cooldown(context, "ranger.special", ringX, ringY, RING_RADIUS, ready, weapon.secondary());
            String key = RangerInput.specialKey().getBoundKeyLocalizedText().getString();
            context.drawCenteredTextWithShadow(font, key, ringX, ringY - 3, BubbleGui.TEXT);
        }

        // The reload clock beside the crosshair, and warnings under it.
        if (controller.reloading()) {
            float progress = 1.0f - controller.reloadLeft() / (float) Math.max(1, controller.reloadTotal());
            reload(context, font, width / 2 + 14, height / 2 - RELOAD_SIZE / 2, progress);
        }
        boolean flash = (player.age / 5) % 2 == 0;
        if (state.jammed() && flash) {
            Text warning = Text.translatable("hud.bubblegun.ranger.jammed",
                    MopInput.abilityKey().getBoundKeyLocalizedText());
            context.drawCenteredTextWithShadow(font, warning, width / 2, height / 2 + 22, WARNING);
        } else if (controller.magazine() == 0 && state.reserve() == 0 && flash) {
            context.drawCenteredTextWithShadow(font, Text.translatable("hud.bubblegun.ranger.no_ammo"), width / 2,
                    height / 2 + 22, WARNING);
        }
        RenderSystem.disableBlend();
    }

    /** The ammunition panel: the sheet's left edge, its middle stretched, its right edge; a strip of rarity. */
    private static void panel(DrawContext context, int left, int top, RangerHeld.Weapon weapon) {
        if (RangerTextures.present(PANEL)) {
            int middle = PANEL_WIDTH - PANEL_LEFT - PANEL_RIGHT;
            sheet(context, PANEL, left, top, PANEL_LEFT, PANEL_HEIGHT, 0, 0, PANEL_SHEET_WIDTH, PANEL_HEIGHT);
            context.drawTexture(PANEL, left + PANEL_LEFT, top, middle, PANEL_HEIGHT, PANEL_LEFT * TEXELS, 0.0f,
                    PANEL_MIDDLE * TEXELS, PANEL_HEIGHT * TEXELS, PANEL_SHEET_WIDTH * TEXELS, PANEL_HEIGHT * TEXELS);
            sheet(context, PANEL, left + PANEL_WIDTH - PANEL_RIGHT, top, PANEL_RIGHT, PANEL_HEIGHT,
                    PANEL_LEFT + PANEL_MIDDLE, 0, PANEL_SHEET_WIDTH, PANEL_HEIGHT);
        } else {
            BubbleGui.panel(context, left, top, PANEL_WIDTH, PANEL_HEIGHT, BubbleGui.GLASS_BLUE, BubbleGui.OUTLINE);
        }
        RangerRarity rarity = weapon.entry().rarity();
        int rarityColor = 0xFF000000 | RangerTooltips.color(rarity);
        context.fill(left + PANEL_LEFT, top + PANEL_HEIGHT - 2, left + PANEL_WIDTH - PANEL_RIGHT,
                top + PANEL_HEIGHT - 1, BubbleGui.fade(rarityColor, 0.8f));
    }

    /** The magazine as pips of the weapon's ammunition family: loaded, empty, or lit for a special charge. */
    private static void pips(DrawContext context, int x, int y, RangerHeld.Weapon weapon, FireController controller,
                             String ammoId) {
        int size = controller.magazineSize();
        if (size <= 1 || size > MAX_PIPS) {
            return;
        }
        // Rows of the pips sheet: arrow, bolt, bubble, pearl.
        int row = switch (AmmoFamily.of(weapon.entry().category())) {
            case ARROW -> 0;
            case BOLT -> 1;
            case BUBBLE -> 2;
            case PEARL -> 3;
        };
        boolean special = !ammoId.isEmpty() && AmmoKind.byId(ammoId.substring(ammoId.indexOf(':') + 1))
                .map(AmmoKind::isSpecial).orElse(false);
        boolean sheet = RangerTextures.present(PIPS);
        for (int pip = 0; pip < size; pip++) {
            boolean full = pip < controller.magazine();
            int column = full ? (special ? 2 : 0) : 1;
            int pipX = x + pip * (PIP_SHOWN_WIDTH + 1);
            if (sheet) {
                context.drawTexture(PIPS, pipX, y, PIP_SHOWN_WIDTH, PIP_SHOWN_HEIGHT, column * PIP_WIDTH * TEXELS,
                        row * PIP_HEIGHT * TEXELS, PIP_WIDTH * TEXELS, PIP_HEIGHT * TEXELS,
                        3 * PIP_WIDTH * TEXELS, 4 * PIP_HEIGHT * TEXELS);
            } else {
                context.fill(pipX, y, pipX + PIP_SHOWN_WIDTH - 1, y + PIP_SHOWN_HEIGHT,
                        full ? (special ? 0xFFFFD45A : 0xFFA8F3FF) : 0x60FFFFFF);
            }
        }
    }

    /** A bar sheet (empty track, fill, full) cropped from the left by its progress, or a drawn bar. */
    private static void bar(DrawContext context, Identifier texture, int x, int y, float fill, int color) {
        float filled = Math.max(0.0f, Math.min(1.0f, Float.isFinite(fill) ? fill : 0.0f));
        int shown = Math.round(BAR_WIDTH * filled);
        if (RangerTextures.present(texture)) {
            sheet(context, texture, x, y, BAR_WIDTH, BAR_HEIGHT, 0, 0, BAR_WIDTH, BAR_HEIGHT * 3);
            if (shown > 0) {
                int row = filled >= 1.0f ? 2 : 1;
                sheet(context, texture, x, y, shown, BAR_HEIGHT, 0, row * BAR_HEIGHT, BAR_WIDTH, BAR_HEIGHT * 3);
            }
        } else {
            context.fill(x, y + 3, x + BAR_WIDTH, y + 5, 0x88101020);
            context.fill(x, y + 3, x + shown, y + 5, color);
        }
    }

    /** The reload clock: the sheet's frame for the progress, or a drawn bar with the word. */
    private static void reload(DrawContext context, TextRenderer font, int x, int y, float progress) {
        float done = Math.max(0.0f, Math.min(1.0f, progress));
        if (RangerTextures.present(RELOAD)) {
            int frame = Math.min(RELOAD_FRAMES - 2, Math.round(done * (RELOAD_FRAMES - 2)));
            sheet(context, RELOAD, x, y, RELOAD_SIZE, RELOAD_SIZE, 0, frame * RELOAD_SIZE, RELOAD_SIZE,
                    RELOAD_SIZE * RELOAD_FRAMES);
        } else {
            context.drawText(font, Text.translatable("hud.bubblegun.ranger.reloading"), x, y + 6, RELOAD_COLOR,
                    true);
            context.fill(x, y + 16, x + 40, y + 18, 0x88101020);
            context.fill(x, y + 16, x + Math.round(40 * done), y + 18, RELOAD_COLOR);
        }
    }

    /**
     * Draws a part of a HUD sheet at its own size: {@code width} x {@code height} GUI pixels from GUI pixel
     * ({@code u}, {@code v}) of a sheet {@code sheetWidth} x {@code sheetHeight} GUI pixels.
     */
    private static void sheet(DrawContext context, Identifier texture, int x, int y, int width, int height, int u,
                              int v, int sheetWidth, int sheetHeight) {
        context.drawTexture(texture, x, y, width, height, u * TEXELS, v * TEXELS, width * TEXELS, height * TEXELS,
                sheetWidth * TEXELS, sheetHeight * TEXELS);
    }

    /** Marks at the crosshair: a bow's draw, a crossbow's readiness, a gun's spread. */
    private static void crosshair(DrawContext context, ClientPlayerEntity player, RangerHeld.Weapon weapon,
                                  FireController controller, int centerX, int centerY, float tickDelta) {
        WeaponCategory category = weapon.entry().category();
        int accent = weapon.accent();
        if (controller.charging()) {
            float charge = RangerInput.charge(tickDelta);
            boolean full = charge >= 1.0f;
            HudRings.charge(context, centerX, centerY, DRAW_RADIUS, charge,
                    full && (player.age / 2) % 2 == 0 ? 0xFFFFFFFF : accent);
        }
        if (category == WeaponCategory.CROSSBOW) {
            boolean ready = controller.magazine() > 0 && !controller.reloading() && controller.cooldownLeft() == 0;
            int color = ready ? 0xFF7CF08A : 0x80A0A0B0;
            context.fill(centerX - READY_GAP - 2, centerY + READY_GAP, centerX - READY_GAP + 1, centerY + READY_GAP
                    + 1, color);
            context.fill(centerX + READY_GAP - 1, centerY + READY_GAP, centerX + READY_GAP + 2, centerY + READY_GAP
                    + 1, color);
            context.fill(centerX - 1, centerY + READY_GAP + 2, centerX + 2, centerY + READY_GAP + 3, color);
        }
        if (category == WeaponCategory.PISTOL || category == WeaponCategory.RIFLE) {
            float aim = RangerView.aim(tickDelta);
            float spread = weapon.spec().spread() * (1.0f - aim * (1.0f - weapon.spec().aimSpreadFactor()))
                    + controller.bloom();
            int gap = Math.min(MAX_SPREAD_PIXELS, SPREAD_BASE + Math.round(spread * SPREAD_PIXELS));
            context.fill(centerX - gap - 3, centerY, centerX - gap, centerY + 1, TICK_COLOR);
            context.fill(centerX + gap + 1, centerY, centerX + gap + 4, centerY + 1, TICK_COLOR);
            context.fill(centerX, centerY - gap - 3, centerX + 1, centerY - gap, TICK_COLOR);
            context.fill(centerX, centerY + gap + 1, centerX + 1, centerY + gap + 4, TICK_COLOR);
        }
    }

    /** The icon of the selected ammunition, or an empty stack if none is selected or it is unknown. */
    private static ItemStack ammoIcon(String ammoId) {
        Identifier id = ammoId.isEmpty() ? null : Identifier.tryParse(ammoId);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = Registries.ITEM.get(id);
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static int lerpColor(int from, int to, float amount) {
        int color = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            color |= Math.round(a + (b - a) * amount) << shift;
        }
        return color;
    }
}
