package com.example.bubblegun.client.ranger;

import com.example.bubblegun.client.accessory.BubbleGui;
import com.example.bubblegun.client.mop.MopInput;
import com.example.bubblegun.client.ranger.logic.RangerLooks;
import com.example.bubblegun.client.ui.HudRings;
import com.example.bubblegun.ranger.core.FireController;
import com.example.bubblegun.ranger.core.RangerFireMode;
import com.example.bubblegun.ranger.core.RangerRarity;
import com.example.bubblegun.ranger.core.WeaponCategory;
import com.example.bubblegun.ranger.net.RangerStatePayload;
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
 * The ranger's HUD while a ranger weapon is held, in the mod's panel style at the bottom right: rounds in the
 * magazine and in reserve with the selected ammunition's icon, the fire mode (its icon and name, the mode key), a
 * reload bar, the draw or charge, the weapon's energy gauge, the special attack's cooldown ring with its key, a
 * flashing warning while jammed or out of ammunition, and a strip in the weapon's rarity colour (a moving rainbow for
 * Supreme). At the crosshair: a bow's draw arc (white once full), a crossbow's ready marks, and the spread of
 * pistols and rifles as four ticks that open while firing.
 *
 * <p>Numbers come from the local prediction ({@link RangerInput}), which follows the server's state.
 */
@Environment(EnvType.CLIENT)
public final class RangerHud {

    private static final int PANEL_WIDTH = 104;
    private static final int PANEL_HEIGHT = 46;
    private static final int MARGIN = 6;
    private static final int BAR_HEIGHT = 2;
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

        int left = width - PANEL_WIDTH - MARGIN;
        int top = height - PANEL_HEIGHT - MARGIN - 24;
        float time = BubbleGui.seconds();
        BubbleGui.panel(context, left, top, PANEL_WIDTH, PANEL_HEIGHT, BubbleGui.GLASS_BLUE, BubbleGui.OUTLINE);
        RangerRarity rarity = weapon.entry().rarity();
        int rarityColor = rarity == RangerRarity.SUPREME ? BubbleGui.rainbow(time * 0.2f) : rarity.color();
        context.fill(left + 3, top + 1, left + PANEL_WIDTH - 3, top + 2, rarityColor);

        // Rounds: loaded / in reserve, and the ammunition's icon.
        ItemStack ammo = ammoIcon(state.ammo());
        if (!ammo.isEmpty()) {
            context.drawItem(ammo, left + 4, top + 5);
        }
        boolean bow = weapon.spec().directFeed();
        String loaded = bow ? Integer.toString(state.reserve()) : Integer.toString(controller.magazine());
        int ammoColor = controller.magazine() == 0 && !bow ? WARNING : BubbleGui.TEXT;
        context.getMatrices().push();
        context.getMatrices().translate(left + 24, top + 6, 0.0f);
        context.getMatrices().scale(1.5f, 1.5f, 1.0f);
        context.drawText(font, loaded, 0, 0, ammoColor, true);
        context.getMatrices().pop();
        if (!bow) {
            context.drawText(font, "/ " + state.reserve(), left + 26 + Math.round(font.getWidth(loaded) * 1.5f),
                    top + 10, BubbleGui.DIM_TEXT, false);
        }

        // Fire mode: icon, name and the key that switches it.
        RangerFireMode mode = controller.mode();
        int modeY = top + 24;
        Identifier modeIcon = RangerTextures.gui("hud_mode_" + mode.id());
        int textX = left + 5;
        if (RangerTextures.present(modeIcon)) {
            context.drawTexture(modeIcon, left + 4, modeY - 2, 0.0f, 0.0f, 12, 12, 12, 12);
            textX = left + 19;
        }
        context.drawText(font, Text.translatable("hud.bubblegun.ranger.mode." + mode.id()), textX, modeY,
                BubbleGui.ICE_BLUE, false);
        if (weapon.spec().modes().size() > 1) {
            String key = RangerInput.modeKey().getBoundKeyLocalizedText().getString();
            BubbleGui.keyCap(context, font, key, left + PANEL_WIDTH - 8 - font.getWidth(key) - 6, modeY - 1);
        }

        // Bars: reload, draw or charge, energy.
        int barY = top + PANEL_HEIGHT - 8;
        int barLeft = left + 4;
        int barWidth = PANEL_WIDTH - 8;
        if (controller.reloading()) {
            float progress = 1.0f - controller.reloadLeft() / (float) Math.max(1, controller.reloadTotal());
            bar(context, barLeft, barY, barWidth, progress, RELOAD_COLOR);
            context.drawText(font, Text.translatable("hud.bubblegun.ranger.reloading"), left + 5, barY - 10,
                    RELOAD_COLOR, false);
        } else if (controller.charging()) {
            float charge = RangerInput.charge(tickDelta);
            int accent = RangerLooks.opaque(RangerLooks.colors(weapon.id()).accent());
            bar(context, barLeft, barY, barWidth, charge, charge >= 1.0f ? 0xFFFFFFFF : accent);
        }
        if (state.energy() > 0.0f) {
            float energy = Math.min(1.0f, state.energy());
            bar(context, barLeft, barY + 3, barWidth, energy, energy >= 1.0f && (player.age / 3) % 2 == 0
                    ? 0xFFFFFFFF : lerpColor(ENERGY_LOW, ENERGY_HIGH, energy));
        }

        // The special attack's cooldown, with its key.
        if (weapon.spec().hasSpecial()) {
            int ringX = left - RING_RADIUS - 6;
            int ringY = top + PANEL_HEIGHT - RING_RADIUS - 2;
            float ready = 1.0f - controller.specialLeft() / (float) Math.max(1, controller.specialTotal());
            HudRings.cooldown(context, "ranger.special", ringX, ringY, RING_RADIUS, ready,
                    RangerLooks.opaque(RangerLooks.colors(weapon.id()).secondary()));
            String key = RangerInput.specialKey().getBoundKeyLocalizedText().getString();
            context.drawCenteredTextWithShadow(font, key, ringX, ringY - 3, BubbleGui.TEXT);
        }

        // Warnings.
        boolean flash = (player.age / 5) % 2 == 0;
        if (state.jammed() && flash) {
            Text warning = Text.translatable("hud.bubblegun.ranger.jammed",
                    MopInput.abilityKey().getBoundKeyLocalizedText());
            context.drawCenteredTextWithShadow(font, warning, width / 2, height / 2 + 22, WARNING);
        } else if (controller.magazine() == 0 && state.reserve() == 0 && flash) {
            context.drawCenteredTextWithShadow(font, Text.translatable("hud.bubblegun.ranger.no_ammo"), width / 2,
                    height / 2 + 22, WARNING);
        }
    }

    /** Marks at the crosshair: a bow's draw, a crossbow's readiness, a gun's spread. */
    private static void crosshair(DrawContext context, ClientPlayerEntity player, RangerHeld.Weapon weapon,
                                  FireController controller, int centerX, int centerY, float tickDelta) {
        WeaponCategory category = weapon.entry().category();
        int accent = RangerLooks.opaque(RangerLooks.colors(weapon.id()).accent());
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

    private static void bar(DrawContext context, int x, int y, int width, float fill, int color) {
        float filled = Math.max(0.0f, Math.min(1.0f, Float.isFinite(fill) ? fill : 0.0f));
        context.fill(x, y, x + width, y + BAR_HEIGHT, 0x88101020);
        context.fill(x, y, x + Math.round(width * filled), y + BAR_HEIGHT, color);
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
