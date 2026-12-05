package com.example.bubblegun.client.summon;

import com.example.bubblegun.BubbleGunMod;
import com.example.bubblegun.summon.MinionEntity;
import com.example.bubblegun.summon.MinionSummonItem;
import com.example.bubblegun.summon.MinionSummoning;
import com.example.bubblegun.visual.VisualConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * The summoner HUD above the hotbar: a soap-bubble panel with a jellyfish icon, "Minions 1/1" and a row of
 * slot bubbles (coloured for a taken slot, faint for a free one).
 *
 * <p>It shows while the player holds a summoner weapon or has minions out. The number of minions is counted
 * on the client from the synced owner of each minion; the number of slots comes from the synced attribute.
 * The texture sheet is drawn by {@code tools/generate_textures.py}; the layout constants mirror it.
 */
@Environment(EnvType.CLIENT)
public final class MinionHud {

    private static final Identifier SHEET = Identifier.of(BubbleGunMod.MOD_ID, "textures/gui/minion_hud.png");
    private static final int SHEET_WIDTH = 128;
    private static final int SHEET_HEIGHT = 64;
    private static final int PANEL_WIDTH = 64;
    private static final int PANEL_HEIGHT = 20;
    private static final int CAP_WIDTH = 8;
    private static final int ICON_U = 0;
    private static final int ICON_V = 24;
    private static final int ICON_SIZE = 16;
    private static final int SLOT_FULL_U = 16;
    private static final int SLOT_EMPTY_U = 25;
    private static final int SLOT_V = 24;
    private static final int SLOT_SIZE = 9;
    private static final int SLOT_STEP = 10;
    /** With more slots than this the bubbles are left out and only the numbers are shown. */
    private static final int MAX_SLOT_BUBBLES = 10;

    private static final int PADDING = 4;
    private static final int GAP = 4;
    private static final int TEXT_COLOR = 0xFFEDE6F7;
    /** Top of the panel, counted up from the bottom of the screen: just above the action bar line. */
    private static final int OFFSET_FROM_BOTTOM = 92;

    /** How long the panel takes to rise into place when it appears, and from how far below. */
    private static final long RISE_MS = 220L;
    private static final int RISE_PIXELS = 8;

    private static int minionCount;
    private static boolean visible;
    /** When the panel last appeared (ms). */
    private static long shownAt;

    private MinionHud() {
    }

    /** Starts counting minions and drawing the panel. Call once from the client entrypoint. */
    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(MinionHud::onClientTick);
        HudRenderCallback.EVENT.register(MinionHud::render);
    }

    private static void onClientTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            minionCount = 0;
            visible = false;
            return;
        }
        int count = 0;
        for (Entity entity : client.world.getEntities()) {
            if (entity instanceof MinionEntity minion && minion.isAlive() && minion.isOwnedBy(player)) {
                count += minion.slotCost();
            }
        }
        minionCount = count;
        boolean show = count > 0 || holdsSummonerWeapon(player);
        if (show && !visible) {
            shownAt = Util.getMeasuringTimeMs();
        }
        visible = show;
    }

    private static boolean holdsSummonerWeapon(ClientPlayerEntity player) {
        for (Hand hand : Hand.values()) {
            if (player.getStackInHand(hand).getItem() instanceof MinionSummonItem) {
                return true;
            }
        }
        return false;
    }

    private static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (!visible || player == null || client.options.hudHidden) {
            return;
        }
        int slots = MinionSummoning.slots(player);
        TextRenderer font = client.textRenderer;
        Text label = Text.translatable("hud.bubblegun.minions", minionCount, slots);
        int bubbles = slots <= MAX_SLOT_BUBBLES ? slots : 0;
        int bubblesWidth = bubbles > 0 ? GAP + bubbles * SLOT_STEP - (SLOT_STEP - SLOT_SIZE) : 0;
        int width = PADDING + ICON_SIZE + GAP + font.getWidth(label) + bubblesWidth + PADDING;
        int x = (context.getScaledWindowWidth() - width) / 2;
        int y = context.getScaledWindowHeight() - OFFSET_FROM_BOTTOM + rise();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        drawPanel(context, x, y, width);
        context.drawTexture(SHEET, x + PADDING, y + (PANEL_HEIGHT - ICON_SIZE) / 2, ICON_U, ICON_V,
                ICON_SIZE, ICON_SIZE, SHEET_WIDTH, SHEET_HEIGHT);
        int textX = x + PADDING + ICON_SIZE + GAP;
        context.drawText(font, label, textX, y + (PANEL_HEIGHT - font.fontHeight) / 2 + 1, TEXT_COLOR, false);
        int slotX = textX + font.getWidth(label) + GAP;
        int slotY = y + (PANEL_HEIGHT - SLOT_SIZE) / 2;
        for (int i = 0; i < bubbles; i++) {
            int u = i < minionCount ? SLOT_FULL_U : SLOT_EMPTY_U;
            context.drawTexture(SHEET, slotX + i * SLOT_STEP, slotY, u, SLOT_V, SLOT_SIZE, SLOT_SIZE,
                    SHEET_WIDTH, SHEET_HEIGHT);
        }
        RenderSystem.disableBlend();
    }

    /** How far below its place the panel still is while it rises in (0 once in place or without animations). */
    private static int rise() {
        if (!VisualConfig.get().uiAnimations()) {
            return 0;
        }
        float progress = MathHelper.clamp((Util.getMeasuringTimeMs() - shownAt) / (float) RISE_MS, 0.0f, 1.0f);
        return Math.round(RISE_PIXELS * (1.0f - progress) * (1.0f - progress));
    }

    /** Draws the panel at any width: both caps as they are, the middle slice stretched in between. */
    private static void drawPanel(DrawContext context, int x, int y, int width) {
        int middleWidth = Math.max(0, width - 2 * CAP_WIDTH);
        context.drawTexture(SHEET, x, y, 0, 0, CAP_WIDTH, PANEL_HEIGHT, SHEET_WIDTH, SHEET_HEIGHT);
        context.drawTexture(SHEET, x + CAP_WIDTH, y, middleWidth, PANEL_HEIGHT, CAP_WIDTH, 0,
                PANEL_WIDTH - 2 * CAP_WIDTH, PANEL_HEIGHT, SHEET_WIDTH, SHEET_HEIGHT);
        context.drawTexture(SHEET, x + CAP_WIDTH + middleWidth, y, PANEL_WIDTH - CAP_WIDTH, 0, CAP_WIDTH,
                PANEL_HEIGHT, SHEET_WIDTH, SHEET_HEIGHT);
    }
}
